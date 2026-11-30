package com.jupjup.app.postcard

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

object OwnedPostcardRepository {

    // 로그인한 사용자가 보유한 엽서를 장소별로 조회
    fun loadOwnedPostcards(): Task<List<OwnedPostcard>> {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: return Tasks.forException(IllegalStateException("로그인이 필요해요."))

        return FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .collection("inventory")
            .get()
            .continueWith { task ->
                task.result.documents.mapNotNull { document ->
                    val quantity = document.getLong("quantity") ?: return@mapNotNull null
                    if (quantity !in 1L..Int.MAX_VALUE.toLong()) return@mapNotNull null

                    val (name, category) = when (document.id) {
                        "mjc" -> "명지전문대학" to "학교"
                        "hongje_falls" -> "홍제폭포" to "관광 명소"
                        "baengnyeon_market" -> "백련시장" to "전통시장"
                        "saerom_library" -> "남가좌새롬어린이도서관" to "도서관"
                        "seodaemun_sports_center" -> "서대문문화체육회관" to "체육시설"
                        "baengnyeonsa" -> "백련사" to "사찰"
                        "natural_history_museum" -> "서대문자연사박물관" to "박물관"
                        "gungdong_park" -> "궁동근린공원" to "공원"
                        "pobangteo_market" -> "포방터시장" to "전통시장"
                        "mju_campus" -> "명지대학교 인문캠퍼스" to "학교"
                        else -> document.id to ""
                    }

                    OwnedPostcard(
                        placeId = document.id,
                        placeName = name,
                        category = category,
                        count = quantity.toInt(),
                        lastCollectedAt = document.getTimestamp("lastCollectedAt")?.toDate()
                    )
                }
            }
    }
}