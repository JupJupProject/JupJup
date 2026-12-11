package com.jupjup.app.postcard

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Date

/**
 * Firestore 구현.
 *
 * - 보유 엽서: users/{uid}/inventory/{placeId} (A 담당 구조, quantity)
 * - 그룹·구성원: groups/{inviteCode} 의 memberUids + memberNicknames
 * - 전송 기록: postcardTransfers/{autoId} ([SentPostcard] 참고)
 *
 * 받은 엽서는 수신자의 inventory에 더하지 않는다. receiverUids에 내 uid가 있는 전송 기록 = 받은 엽서.
 * (기획서 3-2: 받은 엽서는 다시 보낼 수 없으므로 보유 수량과 분리)
 */
object FirestorePostcardRepository : PostcardRepository {

    private const val USERS = "users"
    private const val INVENTORY = "inventory"
    private const val GROUPS = "groups"
    private const val MESSAGES = "messages"

    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    private val transferCache = java.util.concurrent.ConcurrentHashMap<String, SentPostcard>()

    fun cacheTransfer(transfer: SentPostcard) {
        transferCache[transfer.id] = transfer
    }

    override val currentUid: String
        get() = auth.currentUser?.uid.orEmpty()

    private fun requireUid(onFailure: (Throwable) -> Unit): String? =
        auth.currentUser?.uid ?: run {
            onFailure(IllegalStateException("로그인이 필요합니다."))
            null
        }

    override fun loadReceived(onResult: (Result<List<SentPostcard>>) -> Unit) {
        val uid = requireUid { onResult(Result.failure(it)) } ?: return
        val query = db.collection(SentPostcard.COLLECTION)
            .whereArrayContains(SentPostcard.FIELD_RECEIVER_UIDS, uid)
        query.get(com.google.firebase.firestore.Source.CACHE)
            .addOnSuccessListener { cached ->
                if (!cached.isEmpty) onResult(Result.success(cached.documents.toTransfers()))
            }
        query.get()
            .addOnSuccessListener { result ->
                onResult(Result.success(result.documents.toTransfers()))
            }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    override fun loadSent(onResult: (Result<List<SentPostcard>>) -> Unit) {
        val uid = requireUid { onResult(Result.failure(it)) } ?: return
        val query = db.collection(SentPostcard.COLLECTION)
            .whereEqualTo(SentPostcard.FIELD_SENDER_UID, uid)
        query.get(com.google.firebase.firestore.Source.CACHE)
            .addOnSuccessListener { cached ->
                if (!cached.isEmpty) onResult(Result.success(cached.documents.toTransfers()))
            }
        query.get()
            .addOnSuccessListener { result ->
                onResult(Result.success(result.documents.toTransfers()))
            }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    override fun loadTransfer(id: String, onResult: (Result<SentPostcard?>) -> Unit) {
        transferCache[id]?.let { cachedInMemory ->
            onResult(Result.success(cachedInMemory))
        }

        val docRef = db.collection(SentPostcard.COLLECTION).document(id)
        docRef.get(com.google.firebase.firestore.Source.CACHE)
            .addOnSuccessListener { cached ->
                if (cached.exists()) {
                    SentPostcard.fromSnapshot(cached)?.let {
                        transferCache[id] = it
                        onResult(Result.success(it))
                    }
                }
            }
        docRef.get()
            .addOnSuccessListener { document ->
                val latest = if (document.exists()) SentPostcard.fromSnapshot(document) else null
                if (latest != null) transferCache[id] = latest
                onResult(Result.success(latest))
            }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    override fun loadOwnedPostcards(onResult: (Result<List<OwnedPostcard>>) -> Unit) {
        OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener { onResult(Result.success(it)) }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    override fun loadOwnedPostcard(placeId: String, onResult: (Result<OwnedPostcard?>) -> Unit) {
        loadOwnedPostcards { result ->
            onResult(result.map { list -> list.firstOrNull { it.placeId == placeId } })
        }
    }

    override fun loadGroups(onResult: (Result<List<PostcardGroup>>) -> Unit) {
        val uid = requireUid { onResult(Result.failure(it)) } ?: return
        db.collection(GROUPS)
            .whereArrayContains("memberUids", uid)
            .get()
            .addOnSuccessListener { result ->
                val groups = result.documents
                    .mapNotNull { it.toPostcardGroup() }
                    .sortedBy { it.name.lowercase() }
                onResult(Result.success(groups))
            }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    /**
     * 트랜잭션 하나로 처리한다. 보유 수량 확인 → 차감 → 전송 기록 저장이 전부 성공하거나 전부 실패.
     * Firestore 규칙도 "전송 기록 생성 시 보유 수량이 수신자 수만큼 줄었는지"를 검사한다.
     */
    override fun send(request: SendRequest, onResult: (Result<SentPostcard>) -> Unit) {
        val uid = requireUid { onResult(Result.failure(it)) } ?: return
        val inventoryRef = db.collection(USERS).document(uid)
            .collection(INVENTORY).document(request.placeId)
        val userRef = db.collection(USERS).document(uid)
        val groupRef = db.collection(GROUPS).document(request.group.id)
        val transferRef = db.collection(SentPostcard.COLLECTION).document()
        val chatMessageRef = if (request.showInChat) {
            groupRef.collection(MESSAGES).document(transferRef.id)
        } else {
            null
        }

        db.runTransaction { transaction ->
            // 트랜잭션 규칙: 읽기를 전부 끝낸 뒤에 쓰기
            val inventory = transaction.get(inventoryRef)
            val profile = transaction.get(userRef)
            val group = transaction.get(groupRef)

            val owned = inventory.getLong("quantity")?.toInt() ?: 0
            val nickname = profile.getString("nickname")
                ?: throw IllegalStateException("닉네임 정보를 찾을 수 없습니다.")

            // 화면에서 그룹을 불러온 뒤 구성원이 바뀌었을 수 있으므로 최신 그룹으로 다시 검사
            val latestGroup = group.toPostcardGroup()
                ?: throw IllegalStateException("그룹을 찾을 수 없습니다.")
            if (latestGroup.members.none { it.uid == uid }) {
                throw IllegalStateException("참여 중인 그룹이 아닙니다.")
            }
            val latestUids = latestGroup.members.map { it.uid }.toSet()
            val receivers = when (request.targetType) {
                TargetType.GROUP -> latestGroup.members.filter { it.uid != uid }
                TargetType.INDIVIDUAL -> request.receivers.filter { it.uid in latestUids && it.uid != uid }
            }

            val reason = PostcardSendRule.blockReason(owned, receivers, request.message)
            if (reason != null) throw IllegalStateException("전송 불가: $reason")

            val transfer = SentPostcard(
                id = transferRef.id,
                senderUid = uid,
                senderNickname = nickname,
                receiverUids = receivers.map { it.uid },
                receiverNicknames = receivers.map { it.nickname },
                groupId = latestGroup.id,
                groupName = latestGroup.name,
                placeId = request.placeId,
                placeName = OwnedPostcardRepository.placeInfo(request.placeId).first,
                message = request.message.trim(),
                designId = request.designId,
                targetType = request.targetType,
                sentAt = null,
            )

            // lastCollectedAt은 건드리지 않는다 (A의 하루 1회 획득 판정에 쓰임)
            transaction.update(inventoryRef, "quantity", (owned - receivers.size).toLong())
            transaction.set(transferRef, transfer.toFirestoreMap())
            chatMessageRef?.let { transaction.set(it, transfer.toChatMessageMap()) }
            transfer.copy(sentAt = Date())
        }
            .addOnSuccessListener {
                transferCache[it.id] = it
                onResult(Result.success(it))
            }
            .addOnFailureListener { onResult(Result.failure(it)) }
    }

    private fun DocumentSnapshot.toPostcardGroup(): PostcardGroup? {
        if (!exists()) return null
        val name = getString("name") ?: return null
        val memberUids = (get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
        val nicknames = (get("memberNicknames") as? Map<*, *>).orEmpty()
        val members = memberUids.map { memberUid ->
            GroupMember(memberUid, nicknames[memberUid] as? String ?: "알 수 없는 사용자")
        }
        return PostcardGroup(id, name, members)
    }

    /** 채팅 메시지 ID를 전송 기록 ID와 같게 해 메시지와 엽서 상세를 안전하게 연결한다. */
    private fun SentPostcard.toChatMessageMap(): Map<String, Any> = mapOf(
        "senderUid" to senderUid,
        "senderNickname" to senderNickname,
        "text" to message,
        "sentAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
        "messageType" to "POSTCARD",
        "postcardTransferId" to id,
        "groupName" to groupName,
        "placeId" to placeId,
        "placeName" to placeName,
        "designId" to designId,
        "targetType" to targetType.name,
        "receiverUids" to receiverUids,
        "receiverNicknames" to receiverNicknames,
    )

    /** 최신순. 방금 보내서 서버 시각이 아직 없는 기록(sentAt == null)은 맨 위 */
    private fun List<DocumentSnapshot>.toTransfers(): List<SentPostcard> =
        mapNotNull { SentPostcard.fromSnapshot(it) }
            .sortedByDescending { it.sentAt ?: Date(Long.MAX_VALUE) }
}
