package com.jupjup.app.postcard

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

object OwnedPostcardRepository {

    /** 장소 ID → (장소명, 카테고리). 엽서 전송 기록에 장소명을 복사할 때도 사용 */
    fun placeInfo(placeId: String): Pair<String, String> = when (placeId) {
        "mjc" -> "명지전문대학" to "학교"
        "hongje_falls" -> "홍제폭포" to "관광 명소"
        else -> placeId to ""
    }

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

                    val (name, category) = placeInfo(document.id)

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