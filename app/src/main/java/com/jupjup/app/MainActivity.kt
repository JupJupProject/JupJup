package com.jupjup.app

import android.content.Intent
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.imageview.ShapeableImageView
import com.naver.maps.map.LocationTrackingMode
import com.naver.maps.map.MapFragment
import com.naver.maps.map.NaverMap
import com.naver.maps.map.util.FusedLocationSource
import com.jupjup.app.databinding.ActivityMainBinding
import com.jupjup.app.postcard.OwnedPostcardRepository
import com.jupjup.app.postcard.PostcardImages
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.overlay.Marker
import com.naver.maps.map.overlay.OverlayImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

data class PostcardPlace(//지도 마커와 엽서 상세 화면에서 공통으로 사용할 장소 정보
    val id: String,
    val name: String,
    val position: LatLng,
    val category: String
)
class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var locationSource: FusedLocationSource
    private var naverMap: NaverMap? = null

    // 마커 모양: 모은 곳(컬러+체크) / 아직(흑백) / 선택(크게+잉크 테두리)
    private val markers = mutableMapOf<String, Marker>()
    private var collectedPlaceIds: Set<String> = emptySet()
    private var selectedPlaceId: String? = null

    private companion object {
        const val LOCATION_PERMISSION_REQUEST_CODE = 1000
        const val TOTAL_PLACES = 10
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 지도는 화면 끝까지. 상단 바는 상태 표시줄 아래로, 하단 내비는 제스처 영역 위로
        val topBarMargin = (binding.homeTopBar.layoutParams as ViewGroup.MarginLayoutParams).topMargin
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.homeTopBar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = topBarMargin + systemBars.top
            }
            insets
        }
        BottomNav.applyBottomInset(binding.bottomNav.root)
        BottomNav.select(binding.bottomNav.root, BottomNav.Tab.MAP)

        //앨범 누르면 앨범 화면 열기
        binding.bottomNav.navAlbumButton.setOnClickListener {
            val intent = Intent(this, AlbumActivity::class.java)
            startActivity(intent)
        }

        binding.bottomNav.navGroupButton.setOnClickListener {
            startActivity(Intent(this, GroupActivity::class.java))
        }

        binding.profileButton.setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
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

            // 지도 로고·축척이 상단 바와 장소 시트에 가리지 않도록 여백을 준다
            binding.placeCard.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                map.setContentPadding(0, binding.homeTopBar.bottom, 0, binding.placeCard.height)
            }

            val places = listOf(
            PostcardPlace("mjc", "명지전문대학", LatLng(37.584650, 126.925401), "학교"),
            PostcardPlace("hongje_falls", "홍제폭포", LatLng(37.580479, 126.937320), "관광 명소"),
            PostcardPlace("baengnyeon_market", "백련시장", LatLng(37.577105, 126.923121), "전통시장"),
            PostcardPlace("saerom_library", "남가좌새롬어린이도서관", LatLng(37.578350, 126.923994), "도서관"),
            PostcardPlace("seodaemun_sports_center", "서대문문화체육회관", LatLng(37.580782, 126.931576), "체육시설"),
            PostcardPlace("baengnyeonsa", "백련사", LatLng(37.586422, 126.927207), "사찰"),
            PostcardPlace("natural_history_museum", "서대문자연사박물관", LatLng(37.576566, 126.937613), "박물관"),
            PostcardPlace("gungdong_park", "궁동근린공원", LatLng(37.570864, 126.924924), "공원"),
            PostcardPlace("pobangteo_market", "포방터시장", LatLng(37.598775, 126.949739), "전통시장"),
            PostcardPlace("mju_campus", "명지대학교 인문캠퍼스", LatLng(37.580597, 126.923025), "학교")
            )

            loadLocationConsent(map)
            for(place in places){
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
                    binding.placeLimitText.visibility = View.VISIBLE
                    true
                }
            }
            loadCollectedPlaces()
        }
    }

    override fun onResume() {
        super.onResume()
        naverMap?.let {
            loadLocationConsent(it)
            loadCollectedPlaces() // 엽서를 줍고 돌아오면 마커·진행도 갱신
        }
    }

    // ---------- 모은 곳 / 마커 ----------

    private fun loadCollectedPlaces() {
        if (FirebaseAuth.getInstance().currentUser == null) return
        OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener(this) { owned ->
                collectedPlaceIds = owned.map { it.placeId }.toSet()
                binding.homeProgressChip.text = "${collectedPlaceIds.size} / ${TOTAL_PLACES}곳"
                binding.homeProgressChip.contentDescription =
                    "${TOTAL_PLACES}곳 중 ${collectedPlaceIds.size}곳 모음"
                binding.homeProgressChip.isVisible = true
                markers.forEach { (id, marker) -> marker.icon = markerIcon(id) }
            }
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

    private fun markerIcon(placeId: String): OverlayImage {
        val selected = placeId == selectedPlaceId
        val collected = placeId in collectedPlaceIds
        val view = LayoutInflater.from(this).inflate(R.layout.view_map_marker, null, false)
        val photo = view.findViewById<ShapeableImageView>(R.id.markerPhoto)
        val tip = view.findViewById<View>(R.id.markerTip)
        photo.setImageResource(PostcardImages.forPlace(placeId) ?: R.drawable.postcard_placeholder)

        if (selected) {
            val size = (72 * resources.displayMetrics.density).toInt()
            photo.layoutParams = photo.layoutParams.apply { width = size; height = size }
            photo.strokeColor = ContextCompat.getColorStateList(this, R.color.ink)
            photo.strokeWidth = 3 * resources.displayMetrics.density
            photo.shapeAppearanceModel = photo.shapeAppearanceModel.withCornerSize(
                resources.getDimension(R.dimen.radius_medium)
            )
            photo.rotation = -4f
            tip.setBackgroundColor(ContextCompat.getColor(this, R.color.ink))
        }
        if (!collected && !selected) {
            photo.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            photo.imageAlpha = 153 // 60%
        }
        view.findViewById<View>(R.id.markerCheck).isVisible = collected
        return OverlayImage.fromView(view)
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
