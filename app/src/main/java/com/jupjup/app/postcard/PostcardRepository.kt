package com.jupjup.app.postcard

/**
 * B 화면들이 데이터를 읽고 쓰는 창구.
 *
 * 지금은 더미 구현([DummyPostcardRepository])을 쓰고,
 * Firestore 구조가 확정되면 Firestore 구현을 만들어 [instance]만 바꾼다.
 * 화면(Activity) 코드는 이 인터페이스만 알기 때문에 수정할 필요가 없다.
 *
 * Firebase API와 같은 방식으로 결과를 콜백으로 돌려준다.
 */
interface PostcardRepository {

    /** 로그인한 사용자 uid (C 담당 로그인이 붙으면 FirebaseAuth.currentUser.uid) */
    val currentUid: String

    fun loadReceived(onResult: (Result<List<SentPostcard>>) -> Unit)

    fun loadSent(onResult: (Result<List<SentPostcard>>) -> Unit)

    /** 전송 기록 1건. 없으면 null */
    fun loadTransfer(id: String, onResult: (Result<SentPostcard?>) -> Unit)

    fun loadOwnedPostcards(onResult: (Result<List<OwnedPostcard>>) -> Unit)

    /** 보유 엽서 1종류. 없으면 null */
    fun loadOwnedPostcard(placeId: String, onResult: (Result<OwnedPostcard?>) -> Unit)

    fun loadGroups(onResult: (Result<List<PostcardGroup>>) -> Unit)

    /**
     * 엽서 전송. 아래 3가지가 전부 성공하거나 전부 실패해야 한다.
     * 1. 발신자 보유 수량을 수신자 수만큼 차감
     * 2. 수신자에게 엽서 추가 (= receiverUids에 포함된 전송 기록)
     * 3. 전송 기록 저장
     */
    fun send(request: SendRequest, onResult: (Result<SentPostcard>) -> Unit)

    companion object {
        val instance: PostcardRepository
            get() = FirestorePostcardRepository
    }
}
