package com.jupjup.app

import android.content.Intent
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.ImageView
import android.graphics.Outline
import android.view.Gravity
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.jupjup.app.postcard.PostcardArt
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import com.naver.maps.map.LocationTrackingMode
import com.naver.maps.map.MapFragment
import com.naver.maps.map.NaverMap
import com.naver.maps.map.util.FusedLocationSource
import com.jupjup.app.databinding.ActivityMainBinding
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import com.jupjup.app.postcard.PostcardImages
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.overlay.Marker
import com.naver.maps.map.overlay.OverlayImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var locationSource: FusedLocationSource
    private var naverMap: NaverMap? = null

    // 마커 모양: 모은 곳(컬러+체크) / 아직(흑백) / 선택(크게+잉크 테두리)
    private val markers = mutableMapOf<String, Marker>()
    /** 장소별 마지막으로 주운 시각(users/{uid}/inventory의 lastCollectedAt). 보내서 0장이 된 곳도 들어 있다 */
    private var lastCollectedByPlace: Map<String, Date> = emptyMap()
    private var selectedPlaceId: String? = null
    private var statusBarTop = 0
    private val markerPhotos = mutableMapOf<String, Bitmap>()

    private var joinedGroups: List<Pair<String, String>> = emptyList()
    private var selectedPlace: PostcardPlace? = null
    private var currentPosition: LatLng? = null
    private val groupPlacesListeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
    private var inventoryListener: com.google.firebase.firestore.ListenerRegistration? = null
    private companion object {
        const val LOCATION_PERMISSION_REQUEST_CODE = 1000
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 지도는 화면 끝까지(상태 표시줄 뒤까지). 지도 로고·버튼이 상태 표시줄에 가리지 않게 높이만 기억한다.
        // 하단 내비는 제스처 영역 위로
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            statusBarTop = insets.getInsets(WindowInsetsCompat.Type.systemBars()).top
            insets
        }
        BottomNav.applyBottomInset(binding.bottomNav.root)
        BottomNav.select(binding.bottomNav.root, BottomNav.Tab.MAP)
        // 홈은 장소 시트가 내비 바로 위에 항상 붙어 있다. 같은 흰 면이라 위쪽 구분선 없이 이어지게 한다.
        binding.bottomNav.root.setBackgroundResource(R.color.surface)

        //앨범 누르면 앨범 화면 열기
        binding.bottomNav.navAlbumButton.setOnClickListener {
            val intent = Intent(this, AlbumActivity::class.java)
            startActivity(intent)
        }

        binding.bottomNav.navGroupButton.setOnClickListener {
            startActivity(Intent(this, GroupActivity::class.java))
        }

        //현재 위치를 지도에 연결
        locationSource = FusedLocationSource(this, LOCATION_PERMISSION_REQUEST_CODE)

        val mapFragment = supportFragmentManager.findFragmentById(R.id.map_fragment) as MapFragment
        mapFragment.getMapAsync { map ->
            naverMap = map

            binding.viewPostcardButton.setOnClickListener {
                val place = selectedPlace ?: return@setOnClickListener
                val distanceMeters = currentPosition?.distanceTo(place.position)

                val detailIntent = Intent(this, PlaceDetailActivity::class.java).apply {
                    putExtra("placeId", place.id)
                    putExtra("placeLatitude", place.position.latitude)
                    putExtra("placeLongitude", place.position.longitude)
                    putExtra("placeName", place.name)
                    putExtra("category", place.category)
                    place.designId?.let { putExtra("designId", it) }
                    if (distanceMeters != null) {
                        putExtra("distanceMeters", distanceMeters)
                    }
                }
                startActivity(detailIntent)
            }

            map.addOnLocationChangeListener { location ->
                currentPosition = LatLng(location.latitude, location.longitude)
                updatePlaceTitle()
            }

            map.locationSource = locationSource
            map.uiSettings.isLocationButtonEnabled = false
            map.locationTrackingMode = LocationTrackingMode.None
            binding.myLocationButton.setOnClickListener {
                map.locationTrackingMode = LocationTrackingMode.Follow
            }

            binding.placeCard.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                map.setContentPadding(0, statusBarTop, 0, binding.placeCard.height)
            }

            map.setOnMapClickListener { _, _ ->
                if (selectedPlace == null) return@setOnMapClickListener
                selectedPlace = null
                clearPlaceSelection()
            }

            // 지도 길게 누르기 -> 누른 위치에 그룹 장소 등록
            map.setOnMapLongClickListener { _, coord ->
                showAddGroupPlaceDialog(coord)
            }

            // '+' 버튼 누르기 -> 현재 지도 정중앙 위치에 그룹 장소 등록
            binding.addPlaceButton.setOnClickListener {
                showAddGroupPlaceDialog(map.cameraPosition.target)
            }

            loadLocationConsent(map)

            // 1) 기존 공용 장소 10곳 마커 표시
            for (place in Places.all) {
                bindPlaceMarker(map, place)
            }

            // 2) 내 그룹(inviteCode)의 전용 장소 불러오기
            loadCurrentGroupAndPlaces(map)
            loadCollectedPlaces()
        }
    }
    override fun onStart() {
        super.onStart()
        com.jupjup.app.postcard.IncomingPostcardNotifier.start(this)
    }

    override fun onResume() {
        super.onResume()
        naverMap?.let {
            loadLocationConsent(it)
            loadCollectedPlaces() // 엽서를 줍고 돌아오면 마커·시트 문구 갱신
        }
    }

    // ---------- 모은 곳 / 마커 ----------

    /**
     * 12/06: 보유 수량(1장 이상) 대신 주운 기록으로 판단한다.
     * 보유 수량 기준이면 주운 엽서를 보내서 0장이 되는 순간 "안 주운 곳"처럼 흑백이 되고 체크도 사라졌다.
     */
    private fun loadCollectedPlaces() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (inventoryListener != null) return

        inventoryListener = FirebaseFirestore.getInstance()
            .collection("users").document(uid)
            .collection("inventory")
            .addSnapshotListener { snaps, error ->
                if (error != null || snaps == null) return@addSnapshotListener
                lastCollectedByPlace = snaps.documents.mapNotNull { doc ->
                    // 방금 주워서 serverTimestamp 확정 전(null)인 경우 현재 시각(Date())으로 즉시 처리
                    val collectedDate = doc.getTimestamp("lastCollectedAt")?.toDate()
                        ?: if (doc.metadata.hasPendingWrites()) Date() else null
                    collectedDate?.let { doc.id to it }
                }.toMap()
                selectedPlaceId?.let { updatePlaceLimitText(it) }
                markers.forEach { (id, marker) -> marker.icon = markerIcon(id) }
            }
    }

    /**
     * 시트 아래 안내 문구. 주운 기록(inventory의 lastCollectedAt)에 따라 바뀐다.
     * 하루 기준은 PlaceDetailActivity와 같은 한국 시간 날짜.
     */
    private fun updatePlaceLimitText(placeId: String) {
        val last = lastCollectedByPlace[placeId]
        binding.placeLimitText.text = when {
            last == null -> "지금 주울 수 있는 엽서예요!"
            koreanDay(last) == koreanDay(Date()) ->
                "오늘 이미 주운 엽서예요. 내일 또 주울 수 있어요."
            else -> "${lastDayFormat.format(last)}에 주웠어요 · 오늘도 주울 수 있어요"
        }
    }

    private val lastDayFormat = java.text.SimpleDateFormat("M.d", java.util.Locale.KOREA).apply {
        timeZone = TimeZone.getTimeZone("Asia/Seoul")
    }

    private fun koreanDay(date: Date): Pair<Int, Int> {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"))
        calendar.time = date
        return calendar.get(Calendar.YEAR) to calendar.get(Calendar.DAY_OF_YEAR)
    }

    private fun selectPlaceMarker(placeId: String) {
        val previous = selectedPlaceId
        selectedPlaceId = placeId
        previous?.let { markers[it]?.icon = markerIcon(it) }
        markers[placeId]?.apply {
            icon = markerIcon(placeId)
            zIndex = 1
        }
        previous?.let { if (it != placeId) markers[it]?.zIndex = 0 }
    }

    /** 선택한 핀을 원래 모양으로 돌리고 시트를 처음 안내 상태로 되돌린다 */
    private fun clearPlaceSelection() {
        val previous = selectedPlaceId ?: return
        selectedPlaceId = null
        markers[previous]?.apply {
            icon = markerIcon(previous)
            zIndex = 0
        }
        binding.placeTitleText.setText(R.string.home_sheet_empty_title)
        binding.placeDescriptionText.setText(R.string.home_sheet_empty_body)
        binding.placeThumbnail.isVisible = false
        binding.viewPostcardButton.visibility = View.GONE
        binding.placeLimitText.visibility = View.GONE
    }

    private fun markerIcon(placeId: String): OverlayImage {
        val selected = placeId == selectedPlaceId
        // 12/06: 컬러 = 오늘 주울 수 있는 곳, 흑백 = 오늘 이미 주운 곳(내일 다시 컬러).
        // 지도는 "어디 가서 주울까"를 찾는 화면이라 지금 주울 수 있는 곳이 눈에 띄게 한다. 초록 체크는 뺐다
        val collectedToday = lastCollectedByPlace[placeId]?.let { koreanDay(it) == koreanDay(Date()) } == true
        val density = resources.displayMetrics.density
        val view = LayoutInflater.from(this).inflate(R.layout.view_map_marker, null, false)
        val frame = view.findViewById<View>(R.id.markerFrame)
        val tip = view.findViewById<View>(R.id.markerTip)

        val photo = RoundedBitmapDrawableFactory.create(resources, markerPhoto(placeId)).apply {
            cornerRadius = 8 * density
            if (collectedToday && !selected) {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                alpha = 153 // 60%
            }
        }
        view.findViewById<ImageView>(R.id.markerPhoto).setImageDrawable(photo)

        if (selected) {
            val size = (72 * density).toInt()
            frame.layoutParams = frame.layoutParams.apply { width = size; height = size }
            frame.rotation = -4f
        }
        // 그룹 장소: 그룹 색 테두리 + 꼭지(그룹 목록 아바타와 같은 색). 선택해도 그룹 색은 유지하고 크기·굵기만 키운다
        val groupId = Places.find(placeId)?.groupId
        when {
            groupId != null -> {
                val groupColor = ContextCompat.getColor(this, GroupColors.of(groupId).strong)
                frame.background = GradientDrawable().apply {
                    setColor(ContextCompat.getColor(this@MainActivity, R.color.surface))
                    setStroke(((if (selected) 4 else 3) * density).toInt(), groupColor)
                    cornerRadius = resources.getDimension(
                        if (selected) R.dimen.radius_medium else R.dimen.radius_marker
                    )
                }
                tip.setBackgroundColor(groupColor)
            }
            selected -> {
                frame.setBackgroundResource(R.drawable.bg_marker_frame_selected)
                tip.setBackgroundColor(ContextCompat.getColor(this, R.color.ink))
            }
        }
        return OverlayImage.fromView(view)
    }

    /** 마커용 정사각형 사진(가운데 자르기). 장소마다 한 번만 만든다. */
    private fun markerPhoto(placeId: String): Bitmap = markerPhotos.getOrPut(placeId) {
        val size = (64 * resources.displayMetrics.density).toInt()
        val drawable = ContextCompat.getDrawable(
            this, PostcardImages.forPlace(placeId) ?: R.drawable.postcard_placeholder
        )!!
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: size
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: size
        val scale = maxOf(size / w.toFloat(), size / h.toFloat())
        val dw = (w * scale).toInt()
        val dh = (h * scale).toInt()
        val left = (size - dw) / 2
        val top = (size - dh) / 2
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            drawable.mutate().setBounds(left, top, left + dw, top + dh)
            drawable.draw(Canvas(bitmap))
        }
    }

    private fun loadLocationConsent(map: NaverMap) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance().collection("users").document(uid).get()
            .addOnSuccessListener { profile ->
                val consented = profile.getBoolean("locationConsent") == true
                binding.myLocationButton.isVisible = consented
                map.locationTrackingMode = if (consented) {
                    LocationTrackingMode.Follow
                } else {
                    LocationTrackingMode.None
                }
            }
            .addOnFailureListener {
                binding.myLocationButton.isVisible = false
                map.locationTrackingMode = LocationTrackingMode.None
            }
    }

    private fun updatePlaceTitle() {
        val place = selectedPlace ?: return
        val position = currentPosition
        binding.placeTitleText.text = place.name
        binding.placeDescriptionText.text = if (position == null) {
            "${place.category} · 위치 확인 중"
        } else {
            val meters = Math.round(position.distanceTo(place.position))
            "${place.category} · ${meters}m"
        }
    }

    private fun bindPlaceMarker(map: NaverMap, place: PostcardPlace) {
        markers[place.id]?.map = null

        val marker = Marker().apply {
            position = place.position
            captionText = place.name
            isHideCollidedCaptions = true
            icon = markerIcon(place.id)
            this.map = map
            setOnClickListener {
                selectedPlace = place
                selectPlaceMarker(place.id)
                updatePlaceTitle()
                val photo = PostcardImages.forPlace(place.id) ?: R.drawable.postcard_placeholder
                binding.placeThumbnail.isVisible = true
                binding.placeThumbnail.setImageResource(photo)
                binding.viewPostcardButton.visibility = View.VISIBLE
                updatePlaceLimitText(place.id)
                binding.placeLimitText.visibility = View.VISIBLE
                true
            }
        }
        markers[place.id] = marker
    }

    private fun loadCurrentGroupAndPlaces(map: NaverMap) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance().collection("groups")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snaps, error ->
                if (error != null || snaps == null) return@addSnapshotListener
                val groups = snaps.documents.map { doc ->
                    doc.id to (doc.getString("name") ?: "이름 없는 그룹")
                }
                joinedGroups = groups

                groupPlacesListeners.forEach { it.remove() }
                groupPlacesListeners.clear()

                for ((inviteCode, groupName) in groups) {
                    observeGroupPlaces(map, inviteCode, groupName)
                }
            }
    }

    private fun observeGroupPlaces(map: NaverMap, inviteCode: String, groupName: String) {
        val listener = FirebaseFirestore.getInstance()
            .collection("groups").document(inviteCode)
            .collection("places")
            .addSnapshotListener { snapshots, error ->
                if (error != null || snapshots == null) return@addSnapshotListener

                for (doc in snapshots.documents) {
                    val lat = doc.getDouble("latitude") ?: continue
                    val lng = doc.getDouble("longitude") ?: continue
                    val place = PostcardPlace(
                        id = doc.id,
                        name = doc.getString("name") ?: "그룹 장소",
                        position = LatLng(lat, lng),
                        category = "그룹 장소 · $groupName",
                        designId = doc.getString("designId") ?: "classic",
                        groupId = inviteCode,
                        artId = doc.getString("art")
                    )
                    Places.putGroupPlace(place)
                    bindPlaceMarker(map, place)
                }
            }
        groupPlacesListeners.add(listener)
    }

    private fun showAddGroupPlaceDialog(coord: LatLng) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (joinedGroups.isEmpty()) {
            JupToast.makeText(
                this,
                "그룹에 먼저 참여해야 우리 그룹 장소를 등록할 수 있어요.",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }

        val density = resources.displayMetrics.density
        val pad = (20 * density).toInt()
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }

        // 가입한 그룹이 2개 이상이면 그룹 선택 드롭다운을 먼저 표시
        var groupSpinner: android.widget.Spinner? = null
        if (joinedGroups.size >= 2) {
            val tvGroupLabel = android.widget.TextView(this).apply {
                text = "등록할 그룹 선택"
                setPadding(0, 0, 0, (6 * density).toInt())
            }
            groupSpinner = android.widget.Spinner(this).apply {
                adapter = android.widget.ArrayAdapter(
                    this@MainActivity,
                    android.R.layout.simple_spinner_dropdown_item,
                    joinedGroups.map { it.second }
                )
            }
            container.addView(tvGroupLabel)
            container.addView(groupSpinner)
        }

        val etName = android.widget.EditText(this).apply {
            hint = "장소명을 입력하세요 (최대 20자)"
            filters = arrayOf(android.text.InputFilter.LengthFilter(20))
            setSingleLine()
            if (joinedGroups.size >= 2) {
                val params = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (12 * density).toInt() }
                layoutParams = params
            }
        }
        container.addView(etName)

        // 그룹 장소는 사진이 없어서 엽서·지도 핀에 보일 그림을 고른다
        var selectedArt = PostcardArt.DEFAULT
        buildArtPicker { selectedArt = it }.forEach(container::addView)

        val singleGroupNotice = if (joinedGroups.size == 1) {
            "'${joinedGroups[0].second}' 그룹원만 볼 수 있는 엽서 장소를 등록합니다."
        } else {
            "선택한 그룹의 멤버끼리만 공유되는 엽서 장소를 등록합니다."
        }

        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("우리 그룹 장소 등록")
            .setMessage(singleGroupNotice)
            .setView(container)
            .setPositiveButton("등록") { _, _ ->
                val placeName = etName.text.toString().trim()
                if (placeName.isEmpty()) {
                    JupToast.makeText(this, "장소명을 입력해주세요.", android.widget.Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val selectedIndex = groupSpinner?.selectedItemPosition ?: 0
                val (targetInviteCode, targetGroupName) = joinedGroups[selectedIndex]

                val isDuplicateInGroup = Places.all.any { place ->
                    place.groupId == targetInviteCode && place.name.equals(placeName, ignoreCase = true)
                }
                if (isDuplicateInGroup) {
                    JupToast.makeText(
                        this,
                        "'$targetGroupName'에 이미 같은 이름의 장소가 등록되어 있어요.",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return@setPositiveButton
                }

                val placeData = hashMapOf(
                    "name" to placeName,
                    "latitude" to coord.latitude,
                    "longitude" to coord.longitude,
                    "designId" to "classic",
                    "art" to selectedArt.id,
                    "createdBy" to uid,
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )

                val newPlaceRef = FirebaseFirestore.getInstance()
                    .collection("groups").document(targetInviteCode)
                    .collection("places")
                    .document()

                JupToast.makeText(
                    this,
                    "'$targetGroupName'에 '$placeName' 장소가 등록되었어요!",
                    android.widget.Toast.LENGTH_SHORT
                ).show()

                newPlaceRef.set(placeData)
                    .addOnFailureListener { e ->
                        JupToast.makeText(this, "등록 실패: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton("취소", null)
            .show()
    }

    /**
     * 등록 다이얼로그의 그림 고르기: 안내 한 줄 + 꽃·고양이·강아지 썸네일 3칸.
     * 고른 칸만 선택 마커와 같은 잉크 테두리. 처음엔 PostcardArt.DEFAULT가 골라져 있다.
     */
    private fun buildArtPicker(onSelect: (PostcardArt) -> Unit): List<View> {
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val label = TextView(this).apply {
            text = "엽서와 지도 핀에 보일 그림"
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.ink_secondary))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(16) }
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        val arts = PostcardArt.entries
        val frames = mutableListOf<FrameLayout>()
        val names = mutableListOf<TextView>()
        fun select(art: PostcardArt) {
            arts.forEachIndexed { i, each ->
                val selected = each == art
                frames[i].setBackgroundResource(
                    if (selected) R.drawable.bg_marker_frame_selected else R.drawable.bg_marker_frame
                )
                names[i].setTextColor(
                    ContextCompat.getColor(this, if (selected) R.color.ink else R.color.ink_muted)
                )
                (frames[i].parent as View).isSelected = selected
            }
            onSelect(art)
        }

        for (art in arts) {
            val frame = FrameLayout(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
                setPadding(dp(4), dp(4), dp(4), dp(4))
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(art.drawable)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            outline.setRoundRect(0, 0, view.width, view.height, 8 * density)
                        }
                    }
                    clipToOutline = true
                })
            }
            val name = TextView(this).apply {
                text = art.label
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            }
            frames += frame
            names += name
            row.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                contentDescription = "${art.label} 그림"
                setOnClickListener { select(art) }
                addView(frame)
                addView(name)
            })
        }
        select(PostcardArt.DEFAULT)
        return listOf(label, row)
    }

    override fun onDestroy() {
        inventoryListener?.remove()
        inventoryListener = null
        groupPlacesListeners.forEach { it.remove() }
        groupPlacesListeners.clear()
        super.onDestroy()
    }
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (locationSource.onRequestPermissionsResult(requestCode, permissions, grantResults)) {
            if (!locationSource.isActivated) {
                naverMap?.locationTrackingMode = LocationTrackingMode.None
            }
        }
    }
}
