package com.jupjup.app.postcard

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import java.util.Date

/** 전송 대상 종류 */
enum class TargetType {
    /** 그룹 내 특정 구성원 1명 */
    INDIVIDUAL,

    /** 발신자를 제외한 그룹 전체 구성원 */
    GROUP,
}

/**
 * 엽서 전송 기록 1건. Firestore `postcardTransfers` 컬렉션의 문서 1개와 1:1로 대응한다.
 *
 * 같은 문서를 두 방향으로 조회한다.
 * - 받은 엽서: receiverUids 배열에 내 uid가 들어 있는 문서 (whereArrayContains)
 * - 보낸 엽서: senderUid가 내 uid인 문서 (whereEqualTo)
 *
 * 닉네임·그룹명·장소명은 전송 시점의 값을 복사해서 저장한다(비정규화).
 * 목록을 그릴 때 users / groups / places 문서를 추가로 읽지 않기 위해서다.
 */
data class SentPostcard(
    /** Firestore 문서 ID. 필드로 저장하지 않고 문서 ID를 그대로 쓴다. */
    val id: String,
    val senderUid: String,
    val senderNickname: String,
    /** 수신자 uid 목록. 개인 전송이면 1개, 그룹 전체 전송이면 (구성원 수 - 1)개 */
    val receiverUids: List<String>,
    /** receiverUids와 같은 순서의 닉네임 목록 */
    val receiverNicknames: List<String>,
    val groupId: String,
    val groupName: String,
    val placeId: String,
    val placeName: String,
    /** 최대 50자. 빈 문자열 허용 */
    val message: String,
    val targetType: TargetType,
    /** 서버가 기록한 전송 시각. 저장 직후 로컬 캐시에서 읽으면 null일 수 있다. */
    val sentAt: Date?,
    val designId: String = PostcardDesign.DEFAULT.id
) {
    /** 전송 수량 = 수신자 수 (기획서 3-2). Firestore에 저장하지 않고 계산한다. */
    val count: Int
        get() = receiverUids.size

    /** Firestore에 저장할 필드. sentAt은 기기 시간이 아니라 서버 시간으로 기록한다. */
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        FIELD_SENDER_UID to senderUid,
        FIELD_SENDER_NICKNAME to senderNickname,
        FIELD_RECEIVER_UIDS to receiverUids,
        FIELD_RECEIVER_NICKNAMES to receiverNicknames,
        FIELD_GROUP_ID to groupId,
        FIELD_GROUP_NAME to groupName,
        FIELD_PLACE_ID to placeId,
        FIELD_PLACE_NAME to placeName,
        FIELD_MESSAGE to message,
        FIELD_DESIGN_ID to designId,
        FIELD_TARGET_TYPE to targetType.name,
        FIELD_SENT_AT to FieldValue.serverTimestamp(),
    )

    companion object {
        const val COLLECTION = "postcardTransfers"

        const val FIELD_SENDER_UID = "senderUid"
        const val FIELD_SENDER_NICKNAME = "senderNickname"
        const val FIELD_RECEIVER_UIDS = "receiverUids"
        const val FIELD_RECEIVER_NICKNAMES = "receiverNicknames"
        const val FIELD_GROUP_ID = "groupId"
        const val FIELD_GROUP_NAME = "groupName"
        const val FIELD_PLACE_ID = "placeId"
        const val FIELD_PLACE_NAME = "placeName"
        const val FIELD_MESSAGE = "message"
        const val FIELD_DESIGN_ID = "designId"
        const val FIELD_TARGET_TYPE = "targetType"
        const val FIELD_SENT_AT = "sentAt"

        /** Firestore 문서 → SentPostcard. 필수 필드가 없거나 형식이 다르면 null. */
        fun fromSnapshot(doc: DocumentSnapshot): SentPostcard? {
            val senderUid = doc.getString(FIELD_SENDER_UID) ?: return null
            val receiverUids = doc.getStringList(FIELD_RECEIVER_UIDS) ?: return null
            val targetType = doc.getString(FIELD_TARGET_TYPE)
                ?.let { name -> TargetType.entries.firstOrNull { it.name == name } }
                ?: return null

            return SentPostcard(
                id = doc.id,
                senderUid = senderUid,
                senderNickname = doc.getString(FIELD_SENDER_NICKNAME).orEmpty(),
                receiverUids = receiverUids,
                receiverNicknames = doc.getStringList(FIELD_RECEIVER_NICKNAMES).orEmpty(),
                groupId = doc.getString(FIELD_GROUP_ID).orEmpty(),
                groupName = doc.getString(FIELD_GROUP_NAME).orEmpty(),
                placeId = doc.getString(FIELD_PLACE_ID).orEmpty(),
                placeName = doc.getString(FIELD_PLACE_NAME).orEmpty(),
                message = doc.getString(FIELD_MESSAGE).orEmpty(),
                designId = doc.getString(FIELD_DESIGN_ID) ?: PostcardDesign.DEFAULT.id,
                targetType = targetType,
                sentAt = doc.getTimestamp(FIELD_SENT_AT)?.toDate(),
            )
        }

        private fun DocumentSnapshot.getStringList(field: String): List<String>? =
            (get(field) as? List<*>)?.filterIsInstance<String>()
    }
}
