package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.naver.maps.map.LocationTrackingMode
import com.naver.maps.map.MapFragment
import com.naver.maps.map.NaverMap
import com.naver.maps.map.util.FusedLocationSource
import com.jupjup.app.databinding.ActivityMainBinding
import com.naver.maps.geometry.LatLng
import com.naver.maps.map.overlay.Marker
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

data class PostcardPlace(//지도 마커와 엽서 상세 화면에서 공통으로 사용할 장소 정보
    val id: String,
    val name: String,
    val position: LatLng,
    val category: String
)
class MainActivity : AppCompatActivity() {
    private lateinit var locationSource: FusedLocationSource
    private var naverMap: NaverMap? = null

    private companion object {
        const val LOCATION_PERMISSION_REQUEST_CODE = 1000
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        //앨범 누르면 앨범 화면 열기
        binding.navAlbumButton.setOnClickListener {
            val intent = Intent(this, AlbumActivity::class.java)
            startActivity(intent)
        }

        binding.navGroupButton.setOnClickListener {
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
                binding.placeTitleText.text = if(position == null){
                    "${place.name} · 위치 확인 중"
                }else{
                    val meters = Math.round(position.distanceTo(place.position))
                    "${place.name} · ${meters}m"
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

            val places = listOf(
            PostcardPlace("mjc", "명지전문대학", LatLng(37.5846, 126.9252), "학교"),
            PostcardPlace("hongje_falls", "홍제폭포", LatLng(37.5805, 126.9365), "관광 명소"),
            PostcardPlace("baengnyeon_market", "백련시장", LatLng(37.577009, 126.923111), "전통시장"),
            PostcardPlace("saerom_library", "남가좌새롬어린이도서관", LatLng(37.578340, 126.924047), "도서관"),
            PostcardPlace("seodaemun_sports_center", "서대문문화체육회관", LatLng(37.581063, 126.931759), "체육시설"),
            PostcardPlace("baengnyeonsa", "백련사", LatLng(37.5864, 126.9274), "사찰"),
            PostcardPlace("natural_history_museum", "서대문자연사박물관", LatLng(37.576752, 126.937836), "박물관"),
            PostcardPlace("gungdong_park", "궁동근린공원", LatLng(37.571302, 126.925281), "공원"),
            PostcardPlace("pobangteo_market", "포방터시장", LatLng(37.598674, 126.948895), "전통시장"),
            PostcardPlace("mju_campus", "명지대학교 인문캠퍼스", LatLng(37.580102, 126.924222), "학교")
            )

            loadLocationConsent(map)
            for(place in places){
                val marker = Marker()
                marker.position = place.position
                marker.map = map

                marker.setOnClickListener{
                    selectedPlace = place
                    updatePlaceTitle()
                    binding.placeDescriptionText.text = "가까운 곳에서 엽서를 주워보세요."
                    binding.viewPostcardButton.visibility = android.view.View.VISIBLE
                    true
                }
            }

        }
    }

    override fun onResume() {
        super.onResume()
        naverMap?.let { loadLocationConsent(it) }
    }

    private fun loadLocationConsent(map: NaverMap) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        FirebaseFirestore.getInstance().collection("users").document(uid).get()
            .addOnSuccessListener { profile ->
                val consented = profile.getBoolean("locationConsent") == true
                map.uiSettings.isLocationButtonEnabled = consented
                map.locationTrackingMode = if (consented) {
                    LocationTrackingMode.Follow
                } else {
                    LocationTrackingMode.None
                }
            }
            .addOnFailureListener {
                map.uiSettings.isLocationButtonEnabled = false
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