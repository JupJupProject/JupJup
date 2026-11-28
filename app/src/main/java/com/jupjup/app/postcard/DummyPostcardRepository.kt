package com.jupjup.app.postcard

import java.util.Calendar
import java.util.Date

/**
 * 메모리에만 있는 더미 저장소. 앱을 끄면 초기값으로 돌아간다.
 *
 * 테스트용으로 준비한 상태:
 * - 정문 카페 5장: 어느 그룹이든 전송 가능
 * - 중앙공원 2장: '동아리'(나 포함 4명) 그룹 전체 전송 시 3장 필요 → 1장 부족
 * - 도서관 앞 벤치 0장: 개인 전송도 불가
 * - '나만 있는 그룹': 받을 사람 없음
 */
object DummyPostcardRepository : PostcardRepository {

    private val me = GroupMember("uid_me", "나")
    private val minji = GroupMember("uid_minji", "민지")
    private val seojun = GroupMember("uid_seojun", "서준")
    private val haeun = GroupMember("uid_haeun", "하은")

    override val currentUid: String = me.uid

    private val groups = listOf(
        PostcardGroup("group_club", "동아리", listOf(me, minji, seojun, haeun)),
        PostcardGroup("group_pair", "단짝", listOf(me, minji)),
        PostcardGroup("group_solo", "나만 있는 그룹", listOf(me)),
    )

    private val owned = mutableListOf(
        OwnedPostcard("place_cafe", "정문 카페", "카페", 5),
        OwnedPostcard("place_park", "중앙공원", "공원", 2),
        OwnedPostcard("place_library", "도서관 앞 벤치", "휴식", 0),
    )

    private val transfers = mutableListOf(
        // 받은 엽서
        SentPostcard(
            id = "transfer_1",
            senderUid = minji.uid, senderNickname = minji.nickname,
            receiverUids = listOf(me.uid), receiverNicknames = listOf(me.nickname),
            groupId = "group_pair", groupName = "단짝",
            placeId = "place_park", placeName = "중앙공원",
            message = "오늘 산책하다가 주웠어!",
            targetType = TargetType.INDIVIDUAL,
            sentAt = daysAgo(0, 9, 30),
        ),
        SentPostcard(
            id = "transfer_2",
            senderUid = seojun.uid, senderNickname = seojun.nickname,
            receiverUids = listOf(me.uid, minji.uid, haeun.uid),
            receiverNicknames = listOf(me.nickname, minji.nickname, haeun.nickname),
            groupId = "group_club", groupName = "동아리",
            placeId = "place_cafe", placeName = "정문 카페",
            message = "시험 끝나고 여기서 보자",
            targetType = TargetType.GROUP,
            sentAt = daysAgo(1, 18, 5),
        ),
        SentPostcard(
            id = "transfer_3",
            senderUid = haeun.uid, senderNickname = haeun.nickname,
            receiverUids = listOf(me.uid), receiverNicknames = listOf(me.nickname),
            groupId = "group_club", groupName = "동아리",
            placeId = "place_library", placeName = "도서관 앞 벤치",
            message = "",
            targetType = TargetType.INDIVIDUAL,
            sentAt = daysAgo(3, 13, 40),
        ),
        // 보낸 엽서
        SentPostcard(
            id = "transfer_4",
            senderUid = me.uid, senderNickname = me.nickname,
            receiverUids = listOf(minji.uid), receiverNicknames = listOf(minji.nickname),
            groupId = "group_pair", groupName = "단짝",
            placeId = "place_cafe", placeName = "정문 카페",
            message = "여기 라떼 맛있음",
            targetType = TargetType.INDIVIDUAL,
            sentAt = daysAgo(2, 11, 0),
        ),
        SentPostcard(
            id = "transfer_5",
            senderUid = me.uid, senderNickname = me.nickname,
            receiverUids = listOf(minji.uid, seojun.uid, haeun.uid),
            receiverNicknames = listOf(minji.nickname, seojun.nickname, haeun.nickname),
            groupId = "group_club", groupName = "동아리",
            placeId = "place_park", placeName = "중앙공원",
            message = "다들 주말에 공원 가자",
            targetType = TargetType.GROUP,
            sentAt = daysAgo(4, 16, 20),
        ),
    )

    private var nextId = 100

    override fun loadReceived(onResult: (Result<List<SentPostcard>>) -> Unit) {
        onResult(Result.success(transfers.filter { currentUid in it.receiverUids }.newestFirst()))
    }

    override fun loadSent(onResult: (Result<List<SentPostcard>>) -> Unit) {
        onResult(Result.success(transfers.filter { it.senderUid == currentUid }.newestFirst()))
    }

    override fun loadTransfer(id: String, onResult: (Result<SentPostcard?>) -> Unit) {
        onResult(Result.success(transfers.firstOrNull { it.id == id }))
    }

    override fun loadOwnedPostcards(onResult: (Result<List<OwnedPostcard>>) -> Unit) {
        onResult(Result.success(owned.toList()))
    }

    override fun loadOwnedPostcard(placeId: String, onResult: (Result<OwnedPostcard?>) -> Unit) {
        onResult(Result.success(owned.firstOrNull { it.placeId == placeId }))
    }

    override fun loadGroups(onResult: (Result<List<PostcardGroup>>) -> Unit) {
        onResult(Result.success(groups.filter { group -> group.members.any { it.uid == currentUid } }))
    }

    override fun send(request: SendRequest, onResult: (Result<SentPostcard>) -> Unit) {
        val index = owned.indexOfFirst { it.placeId == request.placeId }
        if (index < 0) {
            onResult(Result.failure(IllegalArgumentException("보유하지 않은 엽서: ${request.placeId}")))
            return
        }

        val validReceivers = request.receivers.all { it in request.group.members && it.uid != currentUid }
        if (!validReceivers) {
            onResult(Result.failure(IllegalArgumentException("그룹 구성원이 아닌 수신자가 있음")))
            return
        }

        // Firestore 구현에서는 이 검사 + 차감 + 기록 저장을 하나의 트랜잭션으로 묶는다.
        val postcard = owned[index]
        val reason = PostcardSendRule.blockReason(postcard.count, request.receivers, request.message)
        if (reason != null) {
            onResult(Result.failure(IllegalStateException("전송 불가: $reason")))
            return
        }

        owned[index] = postcard.copy(count = postcard.count - request.receivers.size)

        val transfer = SentPostcard(
            id = "transfer_${nextId++}",
            senderUid = me.uid,
            senderNickname = me.nickname,
            receiverUids = request.receivers.map { it.uid },
            receiverNicknames = request.receivers.map { it.nickname },
            groupId = request.group.id,
            groupName = request.group.name,
            placeId = postcard.placeId,
            placeName = postcard.placeName,
            message = request.message.trim(),
            targetType = request.targetType,
            sentAt = Date(),
        )
        transfers.add(transfer)
        onResult(Result.success(transfer))
    }

    private fun List<SentPostcard>.newestFirst(): List<SentPostcard> =
        sortedByDescending { it.sentAt }

    private fun daysAgo(days: Int, hour: Int, minute: Int): Date =
        Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, -days)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
        }.time
}
