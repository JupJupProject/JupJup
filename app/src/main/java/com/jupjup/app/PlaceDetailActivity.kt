package com.jupjup.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.os.Looper
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.jupjup.app.databinding.ActivityPlaceDetailBinding
import com.jupjup.app.postcard.PostcardContent
import com.jupjup.app.postcard.PostcardDesign
import com.jupjup.app.postcard.PostcardRenderer
import com.naver.maps.geometry.LatLng
import java.util.Calendar
import java.util.Date
import java.util.TimeZone

class PlaceDetailActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPlaceDetailBinding
    private var collecting = false
    private var collectedToday = false
    private var collectionStatusLoaded = false
    private var latestDistance: Double? = null
    private var latestLocation: Location? = null
    private var locationCancelToken: CancellationTokenSource? = null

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

        binding.backButton.setOnClickListener { finish() }
        binding.detailPlaceName.text = placeName
        val placeId = intent.getStringExtra("placeId").orEmpty()
        val designId = intent.getStringExtra("designId")

        val selectedDesign = if (!designId.isNullOrBlank()) {
            PostcardDesign.entries.firstOrNull {
                it.name.equals(designId, ignoreCase = true) || it.id.equals(designId, ignoreCase = true)
            } ?: PostcardDesign.DEFAULT
        } else {
            PostcardDesign.DEFAULT
        }

        PostcardRenderer.show(
            binding.detailPostcardContainer,
            selectedDesign,
            PostcardContent(placeId = placeId, placeName = placeName, message = ""),
        )
        binding.detailCategory.text = category
        binding.collectButton.setOnClickListener { collectPostCard() }
    }

    private fun updateDistanceUi(meters: Double?) {
        latestDistance = meters
        val isNearby = meters != null && meters in 0.0..COLLECT_RADIUS_METERS
        val buttonEnabled = collectionStatusLoaded && !collecting && !collectedToday

        binding.detailDistance.text = if (meters == null) {
            "거리 확인 중"
        } else {
            "${Math.round(meters)}m"
        }

        binding.collectGuide.text = when {
            collectedToday -> "오늘은 이미 주웠어요. 내일 또 주울 수 있어요."
            meters == null -> "현재 위치를 확인하면 획득 가능 여부를 볼 수 있어요."
            isNearby -> "엽서를 주울 수 있어요."
            else -> "엽서와 너무 멀리 떨어져 있어요. 조금 더 가까이 가 주세요."
        }

        binding.collectButton.text = when {
            !collectionStatusLoaded -> "획득 기록 확인 중"
            collectedToday -> "오늘 획득 완료"
            collecting -> "위치 확인 중..."
            else -> "엽서 줍기"
        }
        binding.collectButton.isEnabled = buttonEnabled

        val buttonColor = ContextCompat.getColor(
            this,
            if (buttonEnabled) R.color.brand_primary else R.color.disabled_fill
        )
        val textColor = ContextCompat.getColor(
            this,
            if (buttonEnabled) R.color.white else R.color.ink_secondary
        )
        binding.collectButton.backgroundTintList = android.content.res.ColorStateList.valueOf(buttonColor)
        binding.collectButton.setTextColor(textColor)
    }

    private val locationClient by lazy {
        LocationServices.getFusedLocationProviderClient(this)
    }

    private val locationCallBack = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            latestLocation = location
            val placeLatitude = intent.getDoubleExtra("placeLatitude", Double.NaN)
            val placeLongitude = intent.getDoubleExtra("placeLongitude", Double.NaN)
            if (placeLatitude.isNaN() || placeLongitude.isNaN()) return

            val myPosition = LatLng(location.latitude, location.longitude)
            val placePosition = LatLng(placeLatitude, placeLongitude)
            updateDistanceUi(myPosition.distanceTo(placePosition))
        }
    }

    override fun onStart() {
        super.onStart()
        collecting = false
        collectionStatusLoaded = false
        collectedToday = false
        val distanceFromMap = intent.getDoubleExtra("distanceMeters", -1.0).takeIf { it >= 0 }
        if (latestDistance == null && distanceFromMap != null) {
            latestDistance = distanceFromMap
        }
        updateDistanceUi(latestDistance)
        loadCollectionStatus()

        val permission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        if (permission != PackageManager.PERMISSION_GRANTED) {
            binding.collectGuide.text = "엽서를 주우려면 정확한 위치 권한이 필요해요."
            return
        }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2500L)
            .setMinUpdateIntervalMillis(1500L)
            .build()

        locationClient.requestLocationUpdates(request, locationCallBack, Looper.getMainLooper())
            .addOnFailureListener {
                updateDistanceUi(null)
                binding.collectGuide.text = "위치를 가져오지 못했어요. 위치 설정을 확인해 주세요."
            }
    }

    @SuppressLint("MissingPermission")
    private fun collectPostCard() {
        if (collecting) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            JupToast.makeText(this, "로그인 후 엽서를 주울 수 있습니다.", Toast.LENGTH_SHORT).show()
            return
        }
        val placeId = intent.getStringExtra("placeId").orEmpty()
        val latitude = intent.getDoubleExtra("placeLatitude", Double.NaN)
        val longitude = intent.getDoubleExtra("placeLongitude", Double.NaN)
        if (placeId.isBlank() || latitude.isNaN() || longitude.isNaN()) {
            JupToast.makeText(this, "장소 정보를 확인할 수 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        val permission = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        if (permission != PackageManager.PERMISSION_GRANTED) {
            updateDistanceUi(null)
            binding.collectGuide.text = "엽서를 주우려면 정확한 위치 권한이 필요합니다."
            return
        }

        collecting = true
        updateDistanceUi(latestDistance)

        // 1) 이미 실시간 수신된 위치가 있으면 0초 만에 즉시 판정
        val knownLocation = latestLocation
        if (knownLocation != null) {
            evaluateLocationAndSave(uid, placeId, latitude, longitude, knownLocation)
            return
        }

        // 2) 지도 화면에서 방금 계산해서 넘겨준 거리가 있으면 대기 없이 즉시 판정
        val knownMeters = latestDistance
        if (knownMeters != null) {
            if (knownMeters <= COLLECT_RADIUS_METERS) {
                savePostcard(uid, placeId)
            } else {
                finishCollection(tooFarMessage(knownMeters), knownMeters)
            }
            return
        }

        // 3) 둘 다 없을 때만 새로 위치 요청
        fallbackToLastLocation(uid, placeId, latitude, longitude)
    }

    @SuppressLint("MissingPermission")
    private fun fallbackToLastLocation(
        uid: String,
        placeId: String,
        placeLat: Double,
        placeLng: Double
    ) {
        val cached = latestLocation
        if (cached != null) {
            evaluateLocationAndSave(uid, placeId, placeLat, placeLng, cached)
            return
        }
        locationClient.lastLocation
            .addOnSuccessListener { lastLoc ->
                if (lastLoc != null) {
                    evaluateLocationAndSave(uid, placeId, placeLat, placeLng, lastLoc)
                } else {
                    finishCollection("현재 위치를 확인하지 못했습니다. GPS를 켜고 다시 눌러 주세요.", null)
                }
            }
            .addOnFailureListener {
                finishCollection("현재 위치를 확인하지 못했어요.", null)
            }
    }

    private fun evaluateLocationAndSave(
        uid: String,
        placeId: String,
        placeLat: Double,
        placeLng: Double,
        location: Location
    ) {
        latestLocation = location
        val meters = LatLng(location.latitude, location.longitude)
            .distanceTo(LatLng(placeLat, placeLng))
        updateDistanceUi(meters)

        if (meters <= COLLECT_RADIUS_METERS) {
            savePostcard(uid, placeId)
        } else {
            finishCollection(tooFarMessage(meters), meters)
        }
    }

    private fun tooFarMessage(meters: Double): String {
        val remaining = kotlin.math.ceil(meters - COLLECT_RADIUS_METERS).toInt().coerceAtLeast(1)
        return "엽서와 너무 멀리 떨어져 있어요. ${remaining}m 더 가까이 가 주세요."
    }

    private fun finishCollection(message: String, meters: Double?) {
        collecting = false
        updateDistanceUi(meters)
        JupToast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun koreanDay(date: Date): Pair<Int, Int> {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"))
        calendar.time = date
        return calendar.get(Calendar.YEAR) to calendar.get(Calendar.DAY_OF_YEAR)
    }

    private fun loadCollectionStatus() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        val placeId = intent.getStringExtra("placeId").orEmpty()

        if (uid == null || placeId.isBlank()) {
            JupToast.makeText(this, "로그인 또는 장소 정보를 확인해 주세요.", Toast.LENGTH_SHORT).show()
            return
        }

        val docRef = FirebaseFirestore.getInstance()
            .collection("users").document(uid)
            .collection("inventory").document(placeId)

        // 1) 로컬 캐시만 즉시 조회 (캐시에 없으면 미획득 상태로 바로 버튼 활성화)
        docRef.get(Source.CACHE)
            .addOnSuccessListener(this) { document ->
                val lastDate = document.getTimestamp("lastCollectedAt")?.toDate()
                collectedToday = lastDate != null && koreanDay(lastDate) == koreanDay(Date())
                collectionStatusLoaded = true
                updateDistanceUi(latestDistance)
            }
            .addOnFailureListener(this) {
                // 캐시에 문서가 없으면 아직 한 번도 안 주운 장소 -> 즉시 버튼 활성화
                collectedToday = false
                collectionStatusLoaded = true
                updateDistanceUi(latestDistance)
            }

        // 2) 백그라운드에서 서버 최신 상태 보정 (실제 저장 시 트랜잭션이 중복을 한 번 더 막아줌)
        docRef.get(Source.SERVER).addOnSuccessListener(this) { document ->
            val lastDate = document.getTimestamp("lastCollectedAt")?.toDate()
            collectedToday = lastDate != null && koreanDay(lastDate) == koreanDay(Date())
            collectionStatusLoaded = true
            updateDistanceUi(latestDistance)
        }
    }

    private fun savePostcard(uid: String, placeId: String) {
        val db = FirebaseFirestore.getInstance()
        val document = db.collection("users").document(uid)
            .collection("inventory").document(placeId)
        db.runTransaction { transaction ->
            val snapshot = transaction.get(document)
            val lastDate = snapshot.getTimestamp("lastCollectedAt")?.toDate()

            if (lastDate != null && koreanDay(lastDate) == koreanDay(Date())) {
                false
            } else {
                val quantity = snapshot.getLong("quantity") ?: 0L
                transaction.set(
                    document,
                    mapOf("quantity" to quantity + 1L, "lastCollectedAt" to FieldValue.serverTimestamp()),
                    SetOptions.merge()
                )
                true
            }
        }.addOnSuccessListener { collected ->
            collectedToday = true
            val message = if (collected) "엽서를 주웠어요!" else "오늘은 이미 주운 엽서예요."
            finishCollection(message, latestDistance)
        }.addOnFailureListener {
            finishCollection("엽서를 저장하지 못했어요. 네트워크 상태를 확인해 주세요.", latestDistance)
        }
    }

    override fun onStop() {
        locationCancelToken?.cancel()
        locationCancelToken = null
        collecting = false
        locationClient.removeLocationUpdates(locationCallBack)
        super.onStop()
    }

    companion object {
        private const val COLLECT_RADIUS_METERS = 100.0
    }
}