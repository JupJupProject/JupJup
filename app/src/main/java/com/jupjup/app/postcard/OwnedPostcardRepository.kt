package com.jupjup.app.postcard

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.jupjup.app.Places
import com.jupjup.app.PostcardPlace
import com.naver.maps.geometry.LatLng

object OwnedPostcardRepository {

    /** 장소 ID → (장소명, 카테고리). 기본 10곳 + 로드된 그룹 장소 모두 지원 */
    fun placeInfo(placeId: String): Pair<String, String> {
        Places.find(placeId)?.let { return it.name to it.category }
        return when (placeId) {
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
            else -> placeId to "그룹 장소"
        }
    }

    // 로그인한 사용자가 보유한 엽서를 장소별로 조회
    fun loadOwnedPostcards(): Task<List<OwnedPostcard>> {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: return Tasks.forResult(emptyList())
        val db = FirebaseFirestore.getInstance()

        // 1) 내가 속한 모든 그룹의 커스텀 장소들을 Places 캐시에 채운다
        val syncGroupPlacesTask = db.collection("groups")
            .whereArrayContains("memberUids", uid)
            .get()
            .continueWithTask<Void> { groupTask ->
                val groupDocs = groupTask.result?.documents.orEmpty()
                if (groupDocs.isEmpty()) {
                    Tasks.forResult(null)
                } else {
                    val subTasks = groupDocs.map { groupDoc ->
                        val inviteCode = groupDoc.id
                        val groupName = groupDoc.getString("name") ?: "그룹"
                        db.collection("groups").document(inviteCode)
                            .collection("places")
                            .get()
                            .addOnSuccessListener { placeSnaps ->
                                for (doc in placeSnaps.documents) {
                                    val lat = doc.getDouble("latitude") ?: continue
                                    val lng = doc.getDouble("longitude") ?: continue
                                    Places.putGroupPlace(
                                        PostcardPlace(
                                            id = doc.id,
                                            name = doc.getString("name") ?: "그룹 장소",
                                            position = LatLng(lat, lng),
                                            category = "그룹 장소 · $groupName",
                                            designId = doc.getString("designId") ?: "classic",
                                            groupId = inviteCode,
                                            artId = doc.getString("art")
                                        )
                                    )
                                }
                            }
                    }
                    Tasks.whenAll(subTasks)
                }
            }

        // 2) 그룹 장소 동기화가 끝난 뒤 inventory를 읽고 최신 획득순으로 정렬한다
        return syncGroupPlacesTask.continueWithTask {
            db.collection("users").document(uid)
                .collection("inventory")
                .get()
        }.continueWith { task ->
            val docs = task.result?.documents ?: return@continueWith emptyList()
            docs.mapNotNull { doc ->
                val count = doc.getLong("quantity")?.toInt() ?: 0
                if (count <= 0) return@mapNotNull null
                val (name, category) = placeInfo(doc.id)
                OwnedPostcard(
                    placeId = doc.id,
                    placeName = name,
                    category = category,
                    count = count,
                    lastCollectedAt = doc.getTimestamp("lastCollectedAt")?.toDate()
                )
            }.sortedByDescending { it.lastCollectedAt }
        }
    }
}