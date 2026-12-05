package com.jupjup.app

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.jupjup.app.databinding.ActivityPlaceDetailBinding
import android.Manifest
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.naver.maps.geometry.LatLng
import android.widget.Toast
import com.google.android.gms.location.CurrentLocationRequest
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import com.google.firebase.firestore.Source
import com.jupjup.app.postcard.PostcardContent
import com.jupjup.app.postcard.PostcardDesign
import com.jupjup.app.postcard.PostcardRenderer
class PlaceDetailActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPlaceDetailBinding
    private var collecting = false
    private var collectedToday = false
    private var collectionStatusLoaded = false
    private var latestDistance: Double? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityPlaceDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        val placeName = intent.getStringExtra("placeName").orEmpty()
        val category = intent.getStringExtra("category").orEmpty()
        val distanceMeters = intent.getDoubleExtra("distanceMeters",-1.0)

        binding.backButton.setOnClickListener { finish() }
        binding.detailPlaceName.text = placeName
        val placeId = intent.getStringExtra("placeId").orEmpty()
        val designId = intent.getStringExtra("designId")

        val selectedDesign = if(!designId.isNullOrBlank()){
            PostcardDesign.entries.firstOrNull{
                it.name.equals(designId, ignoreCase = true) || it.id.equals(designId, ignoreCase = true)
            } ?: PostcardDesign.DEFAULT
        }else{
            PostcardDesign.DEFAULT
        }
        // 기본 디자인(클래식) 엽서. 메시지 칸은 비워 두고 소인에는 오늘 날짜
        PostcardRenderer.show(
            binding.detailPostcardContainer,
            selectedDesign,
            PostcardContent(placeId = placeId, placeName = placeName, message = ""),
        )
        binding.detailCategory.text = category
        binding.collectButton.setOnClickListener { collectPostCard() }
    }
    private fun updateDistanceUi(meters: Double?){//거리, 획득 진행 여부, 당일 획득 여부에 따라 버튼과 안내 문구 갱신
        latestDistance = meters
        val isNearby = meters != null && meters in 0.0..COLLECT_RADIUS_METERS
        // 멀리 있어도 버튼은 누를 수 있게 둔다. 누르면 위치를 다시 확인하고 왜 못 줍는지 알려 준다
        val buttonEnabled = collectionStatusLoaded && !collecting && !collectedToday

        binding.detailDistance.text = if(meters == null){
            "거리 확인 중"
        }else{
            "${Math.round(meters)}m"
        }

        binding.collectGuide.text = when{
            collectedToday -> "오늘은 이미 주웠어요. 내일 또 주울 수 있어요."
            meters == null  -> "현재 위치를 확인하면 획득 가능 여부를 볼 수 있어요."
            isNearby -> "엽서를 주울 수 있어요."
            else -> "엽서와 너무 멀리 떨어져 있어요. 조금 더 가까이 가 주세요."
        }

        binding.collectButton.text = when{
            !collectionStatusLoaded -> "획득 기록 확인 중"
            collectedToday -> "오늘 획득 완료"
            collecting -> "획득 중..."
            else -> "엽서 줍기"
        }
        binding.collectButton.isEnabled = buttonEnabled

        val buttonColor = ContextCompat.getColor(this, if(buttonEnabled) R.color.brand_primary else R.color.disabled_fill)
        val textColor = ContextCompat.getColor(this, if(buttonEnabled) R.color.white else R.color.ink_secondary)
        binding.collectButton.backgroundTintList = android.content.res.ColorStateList.valueOf(buttonColor)
        binding.collectButton.setTextColor(textColor)
    }

    private val locationClient by lazy{ //새 위치를 받을 때마다 선택한 장소까지의 거리 계산
        LocationServices.getFusedLocationProviderClient(this)
    }

    private val locationCallBack = object : LocationCallback(){
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            val placeLatitude = intent.getDoubleExtra("placeLatitude",Double.NaN)
            val placeLongitude = intent.getDoubleExtra("placeLongitude", Double.NaN)
            if(placeLatitude.isNaN() || placeLongitude.isNaN()) return

            val myPosition = LatLng(location.latitude,location.longitude)
            val placePosition = LatLng(placeLatitude,placeLongitude)
            updateDistanceUi(myPosition.distanceTo(placePosition))
        }
    }

    override fun onStart() {//상세 화면이 보이면 위치 권한을 확인하고 위치 갱신 시작
        super.onStart()
        collectionStatusLoaded = false
        collectedToday = false
        // 지도에서 이미 잰 거리로 먼저 그린다. null로 시작하면 "위치 확인 중" 문구가 잠깐 보였다가 바뀌어 깜빡여 보인다
        val distanceFromMap = intent.getDoubleExtra("distanceMeters", -1.0).takeIf { it >= 0 }
        updateDistanceUi(latestDistance ?: distanceFromMap)
        loadCollectionStatus()

        val permission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        if(permission != PackageManager.PERMISSION_GRANTED){
            binding.collectGuide.text = "엽서를 주우려면 정확한 위치 권한이 필요해요."
            return
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 3000L)
            .setMaxUpdateAgeMillis(0L)
            .build()

        locationClient.requestLocationUpdates(request,locationCallBack, Looper.getMainLooper())
            .addOnFailureListener { updateDistanceUi(null)
                binding.collectGuide.text = "위치를 가져오지 못했어요. 위치 설정을 확인해 주세요."
            }
    }

    private fun collectPostCard(){//엽서 줍기를 누른 시점의 위치를 다시 확인하고 100m 이내면 저장
        if(collecting) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if(uid==null){
            JupToast.makeText(this,"로그인 후 엽서를 주울 수 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        val placeId = intent.getStringExtra("placeId").orEmpty()
        val latitude = intent.getDoubleExtra("placeLatitude", Double.NaN)
        val longitude = intent.getDoubleExtra("placeLongitude", Double.NaN)
        if(placeId.isBlank() || latitude.isNaN() || longitude.isNaN()){
            JupToast.makeText(this,"장소 정보를 확인할 수 없습니다.",Toast.LENGTH_SHORT).show()
            return
        }

        val permission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        if(permission != PackageManager.PERMISSION_GRANTED){
            updateDistanceUi(null)
            binding.collectGuide.text = "엽서를 주우려면 정확한 위치 권한이 필요합니다."
            return
        }
        collecting = true
        updateDistanceUi(latestDistance)

        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
            .setMaxUpdateAgeMillis(0L)
            .setDurationMillis(10_000L)
            .build()

        locationClient.getCurrentLocation(request,null)
            .addOnSuccessListener { location ->
                if(location == null){
                    finishCollection("현재 위치를 확인하지 못했습니다. 다시 눌러 주세요.",null)
                    return@addOnSuccessListener
                }
                val meters = LatLng(location.latitude, location.longitude)
                    .distanceTo(LatLng(latitude,longitude))
                updateDistanceUi(meters)

                if(meters <= COLLECT_RADIUS_METERS){
                    savePostcard(uid,placeId)
                }else{
                    finishCollection(tooFarMessage(meters),meters)
                }
            }
            .addOnFailureListener { finishCollection("현재 위치를 확인하지 못했어요.",null) }
    }
    /** 멀리서 눌렀을 때: 몇 m 더 가야 하는지 같이 알려 준다 */
    private fun tooFarMessage(meters: Double): String {
        val remaining = kotlin.math.ceil(meters - COLLECT_RADIUS_METERS).toInt().coerceAtLeast(1)
        return "엽서와 너무 멀리 떨어져 있어요. ${remaining}m 더 가까이 가 주세요."
    }

    private fun finishCollection(message: String, meters: Double?){//획득 처리가 끝나면 버튼 상태 갱신, 결과 메시지 표시
        collecting = false;
        updateDistanceUi(meters)
        JupToast.makeText(this,message,Toast.LENGTH_SHORT).show()
    }

    private fun koreanDay(date: Date): Pair<Int, Int>{
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"))
        calendar.time = date
        return calendar.get(Calendar.YEAR) to calendar.get(Calendar.DAY_OF_YEAR)
    }

    private fun loadCollectionStatus(){//상세 화면을 열면 이장소에서 마지막으로 엽서를 주운 날짜 확인
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        val placeId = intent.getStringExtra("placeId").orEmpty()

        if(uid==null || placeId.isBlank()){
            JupToast.makeText(this,"로그인 또는 장소 정보를 확인해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        FirebaseFirestore.getInstance()
            .collection("users").document(uid)
            .collection("inventory").document(placeId)
            .get(Source.SERVER)
            .addOnSuccessListener(this) { document ->
                val lastDate = document.getTimestamp("lastCollectedAt")?.toDate()
                collectedToday = lastDate != null && koreanDay(lastDate) == koreanDay(Date())
                collectionStatusLoaded = true
                updateDistanceUi(latestDistance)
            }
            .addOnFailureListener(this){
                JupToast.makeText(this,"획득 기록을 확인하지 못했어요. 상세 화면을 다시 열어 주세요.",Toast.LENGTH_SHORT).show()
            }
    }
    private fun savePostcard(uid: String, placeId: String){//같은 장소에서 오늘 첫 획득이면 보유 수량 1장 증가 및 획득 시간 저장
        val db = FirebaseFirestore.getInstance()
        val document = db.collection("users").document(uid)
            .collection("inventory").document(placeId)
        db.runTransaction { transaction ->
            val snapshot = transaction.get(document)
            val lastDate = snapshot.getTimestamp("lastCollectedAt")?.toDate()

            if(lastDate != null && koreanDay(lastDate) == koreanDay(Date())){
                false
            }else{
                val quantity = snapshot.getLong("quantity") ?: 0L
                transaction.set(document,mapOf("quantity" to quantity + 1L, "lastCollectedAt" to FieldValue.serverTimestamp()),
                    SetOptions.merge())
                true
            }
        }.addOnSuccessListener { collected ->
            collectedToday = true
            val message = if(collected) "엽서를 주웠어요!" else "오늘은 이미 주운 엽서예요."
            finishCollection(message,latestDistance)
        }.addOnFailureListener { finishCollection("엽서를 저장하지 못했어요. 잠시 후 다시 시도해 주세요.",latestDistance) }
    }

    override fun onStop() {//상세 화면을 벗어나면 위치 갱신 중지
        locationClient.removeLocationUpdates(locationCallBack)
        super.onStop()
    }

    companion object {
        /** 엽서를 주울 수 있는 거리 */
        private const val COLLECT_RADIUS_METERS = 100.0
    }
}
