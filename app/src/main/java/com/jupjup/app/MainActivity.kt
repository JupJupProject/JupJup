package com.jupjup.app

import android.content.Intent
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import com.naver.maps.map.LocationTrackingMode
import com.naver.maps.map.MapFragment
import com.naver.maps.map.NaverMap
import com.naver.maps.map.util.FusedLocationSource
import com.jupjup.app.databinding.ActivityMainBinding
import com.jupjup.app.postcard.OwnedPostcard
import com.jupjup.app.postcard.OwnedPostcardRepository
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
    private var collectedPlaceIds: Set<String> = emptySet()
    private var ownedByPlace: Map<String, OwnedPostcard> = emptyMap()
    private var selectedPlaceId: String? = null
    private var statusBarTop = 0
    private val markerPhotos = mutableMapOf<String, Bitmap>()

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
        mapFragment.getMapAsync{ map->
            var currentPosition : LatLng? = null
            var selectedPlace: PostcardPlace? = null
            binding.viewPostcardButton.setOnClickListener {//선택한 장소 정보를 전달하고 엽서 상세 화면 열기
                val place = selectedPlace ?: return@setOnClickListener
                val distanceMeters = currentPosition?.distanceTo(place.position)

                val detailIntent = Intent(this, PlaceDetailActivity::class.java).apply{
                    putExtra("placeId",place.id)
                    putExtra("placeLatitude",place.position.latitude)
                    putExtra("placeLongitude",place.position.longitude)
                    putExtra("placeName",place.name)
                    putExtra("category",place.category)
                    if(distanceMeters != null){
                        putExtra("distanceMeters",distanceMeters)
                    }
                }
                startActivity(detailIntent)
            }

            fun updatePlaceTitle(){//선택한 장소의 이름과 현재 위치에서의 거리 표시
                val place = selectedPlace ?: return
                val position = currentPosition
                binding.placeTitleText.text = place.name
                binding.placeDescriptionText.text = if(position == null){
                    "${place.category} · 위치 확인 중"
                }else{
                    val meters = Math.round(position.distanceTo(place.position))
                    "${place.category} · ${meters}m"
                }
            }
            //사용자 위치가 바뀌면 선택한 장소까지의 거리 갱신
            map.addOnLocationChangeListener { location ->
                currentPosition = LatLng(location.latitude,location.longitude)
                updatePlaceTitle()
            }
            naverMap = map
            map.locationSource = locationSource
            map.uiSettings.isLocationButtonEnabled = false
            map.locationTrackingMode = LocationTrackingMode.None
            binding.myLocationButton.setOnClickListener {
                map.locationTrackingMode = LocationTrackingMode.Follow
            }

            // 지도 로고·축척이 상태 표시줄과 장소 시트에 가리지 않도록 여백을 준다
            binding.placeCard.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                map.setContentPadding(0, statusBarTop, 0, binding.placeCard.height)
            }


            // 핀이 없는 곳을 누르면 선택 취소 (핀을 누르면 마커가 먼저 받아서 여기로 오지 않는다)
            map.setOnMapClickListener { _, _ ->
                if (selectedPlace == null) return@setOnMapClickListener
                selectedPlace = null
                clearPlaceSelection()
            }

            loadLocationConsent(map)
            for(place in Places.all){
                val marker = Marker()
                marker.position = place.position
                marker.captionText = place.name
                marker.isHideCollidedCaptions = true
                marker.icon = markerIcon(place.id)
                marker.map = map
                markers[place.id] = marker

                marker.setOnClickListener{
                    selectedPlace = place
                    selectPlaceMarker(place.id)
                    updatePlaceTitle()
                    val photo = PostcardImages.forPlace(place.id)
                    binding.placeThumbnail.isVisible = photo != null
                    photo?.let { binding.placeThumbnail.setImageResource(it) }
                    binding.viewPostcardButton.visibility = View.VISIBLE
                    updatePlaceLimitText(place.id)
                    binding.placeLimitText.visibility = View.VISIBLE
                    true
                }
            }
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

    private fun loadCollectedPlaces() {
        if (FirebaseAuth.getInstance().currentUser == null) return
        OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener(this) { owned ->
                collectedPlaceIds = owned.map { it.placeId }.toSet()
                ownedByPlace = owned.associateBy { it.placeId }
                selectedPlaceId?.let { updatePlaceLimitText(it) }
                markers.forEach { (id, marker) -> marker.icon = markerIcon(id) }
            }
    }

    /**
     * 시트 아래 안내 문구. 주운 기록(inventory의 lastCollectedAt)에 따라 바뀐다.
     * 하루 기준은 PlaceDetailActivity와 같은 한국 시간 날짜.
     */
    private fun updatePlaceLimitText(placeId: String) {
        val owned = ownedByPlace[placeId]
        val last = owned?.lastCollectedAt
        binding.placeLimitText.text = when {
            owned == null -> "같은 장소의 엽서는 하루에 한 장"
            last != null && koreanDay(last) == koreanDay(Date()) ->
                "오늘 이미 주운 엽서예요. 내일 또 주울 수 있어요."
            // 하루 한 장 = 같은 장소에서 날마다 한 장. 마지막으로 주운 날을 보여줘서 "오늘 또"가 규칙 안이라는 걸 읽히게 한다
            last != null -> "${lastDayFormat.format(last)}에 주웠어요 · 오늘도 주울 수 있어요"
            else -> "오늘도 주울 수 있어요"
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
        val collected = placeId in collectedPlaceIds
        val density = resources.displayMetrics.density
        val view = LayoutInflater.from(this).inflate(R.layout.view_map_marker, null, false)
        val frame = view.findViewById<View>(R.id.markerFrame)
        val tip = view.findViewById<View>(R.id.markerTip)

        val photo = RoundedBitmapDrawableFactory.create(resources, markerPhoto(placeId)).apply {
            cornerRadius = 8 * density
            if (!collected && !selected) {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                alpha = 153 // 60%
            }
        }
        view.findViewById<ImageView>(R.id.markerPhoto).setImageDrawable(photo)

        if (selected) {
            val size = (72 * density).toInt()
            frame.layoutParams = frame.layoutParams.apply { width = size; height = size }
            frame.setBackgroundResource(R.drawable.bg_marker_frame_selected)
            frame.rotation = -4f
            tip.setBackgroundColor(ContextCompat.getColor(this, R.color.ink))
        }
        view.findViewById<View>(R.id.markerCheck).isVisible = collected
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
