package com.jupjup.app.postcard

/*
 * 전송 화면에서 쓰는 A·C 담당 데이터의 "B가 필요한 부분"만 옮긴 모델.
 * A·C의 Firestore 구조가 확정되면 Firestore 저장소에서 이 모델로 변환해서 쓴다.
 */

/** 내가 보유한 엽서 1종류 (A 담당: 장소·보유 수량) */
data class OwnedPostcard(
    val placeId: String,
    val placeName: String,
    val category: String,
    val count: Int,
    val lastCollectedAt: java.util.Date? = null,
)

/** 그룹 구성원 1명 (C 담당: 사용자 닉네임) */
data class GroupMember(
    val uid: String,
    val nickname: String,
)

/** 참여 중인 그룹 1개 (C 담당: 그룹·구성원). 구성원 목록에는 나도 포함된다. */
data class PostcardGroup(
    val id: String,
    val name: String,
    val members: List<GroupMember>,
)

/** 전송 화면 → 저장소로 넘기는 전송 요청 */
data class SendRequest(
    val placeId: String,
    val group: PostcardGroup,
    val receivers: List<GroupMember>,
    val targetType: TargetType,
    val message: String,
    val designId: String = PostcardDesign.DEFAULT.id,
    val showInChat: Boolean = false,
)
