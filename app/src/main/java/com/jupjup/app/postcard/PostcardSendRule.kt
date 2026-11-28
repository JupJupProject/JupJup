package com.jupjup.app.postcard

/** 전송할 수 없는 이유 */
enum class SendBlockReason {
    /** 받을 사람이 없음 (그룹에 나만 있거나, 개인 전송인데 수신자를 고르지 않음) */
    NO_RECEIVER,

    /** 보유 수량 < 수신자 수 */
    SHORTAGE,

    /** 메시지가 50자 초과 */
    MESSAGE_TOO_LONG,
}

/**
 * 엽서 전송 규칙 (기획서 3-1, 3-2). 화면 · Firebase와 무관한 순수 계산이라 단위 테스트로 검증한다.
 */
object PostcardSendRule {

    const val MESSAGE_MAX_LENGTH = 50

    /**
     * 실제 수신자 목록.
     * - 개인: 선택한 구성원 1명 (본인을 고르면 빈 목록)
     * - 그룹 전체: 본인을 제외한 모든 구성원
     */
    fun receivers(
        group: PostcardGroup,
        myUid: String,
        targetType: TargetType,
        selectedMemberUid: String?,
    ): List<GroupMember> = when (targetType) {
        TargetType.INDIVIDUAL -> group.members.filter { it.uid == selectedMemberUid && it.uid != myUid }
        TargetType.GROUP -> group.members.filter { it.uid != myUid }
    }

    /** 부족한 수량. 부족하지 않으면 0 */
    fun shortage(ownedCount: Int, requiredCount: Int): Int =
        (requiredCount - ownedCount).coerceAtLeast(0)

    /** 전송 가능하면 null, 불가능하면 그 이유 */
    fun blockReason(
        ownedCount: Int,
        receivers: List<GroupMember>,
        message: String,
    ): SendBlockReason? = when {
        receivers.isEmpty() -> SendBlockReason.NO_RECEIVER
        message.trim().length > MESSAGE_MAX_LENGTH -> SendBlockReason.MESSAGE_TOO_LONG
        shortage(ownedCount, receivers.size) > 0 -> SendBlockReason.SHORTAGE
        else -> null
    }
}
