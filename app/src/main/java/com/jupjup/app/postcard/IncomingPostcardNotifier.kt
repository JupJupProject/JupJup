package com.jupjup.app.postcard

import android.content.Context
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.jupjup.app.JupToast

object IncomingPostcardNotifier {

    private var registration: ListenerRegistration? = null
    private var listeningUid: String? = null
    private var isInitialLoad = true
    private val notifiedIds = mutableSetOf<String>()

    fun start(context: Context) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            stop()
            return
        }
        if (registration != null && listeningUid == uid) return

        stop()
        listeningUid = uid
        isInitialLoad = true
        val appContext = context.applicationContext

        registration = FirebaseFirestore.getInstance()
            .collection(SentPostcard.COLLECTION)
            .whereArrayContains(SentPostcard.FIELD_RECEIVER_UIDS, uid)
            .addSnapshotListener { snapshots, error ->
                if (error != null || snapshots == null) return@addSnapshotListener

                // 첫 로딩 시 기존 엽서 기록(캐시만 내려온 경우 서버 스냅샷까지 대기)
                if (isInitialLoad) {
                    snapshots.documents.forEach { notifiedIds.add(it.id) }
                    if (!snapshots.metadata.isFromCache) {
                        isInitialLoad = false
                    }
                    return@addSnapshotListener
                }

                for (change in snapshots.documentChanges) {
                    if (change.type == DocumentChange.Type.ADDED) {
                        val doc = change.document
                        if (notifiedIds.add(doc.id)) {
                            val postcard = SentPostcard.fromSnapshot(doc) ?: continue
                            // 내가 나에게 보낸 기록은 알림 제외
                            if (postcard.senderUid == uid) continue
                            showPostcardToast(appContext, postcard)
                        }
                    }
                }
            }
    }

    fun stop() {
        registration?.remove()
        registration = null
        listeningUid = null
        isInitialLoad = true
        notifiedIds.clear()
    }

    private fun showPostcardToast(context: Context, postcard: SentPostcard) {
        val message = "${postcard.senderNickname}님이 엽서를 보냈어요!\n[${postcard.placeName}]"
        JupToast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}