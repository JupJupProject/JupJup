package com.jupjup.app.postcard

import com.jupjup.app.JupToast
import android.content.Context
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

object IncomingPostcardNotifier {

    private var registration: ListenerRegistration? = null
    private var listeningUid: String? = null
    private var isInitialLoad = true
    private val notifiedIds = mutableSetOf<String>()

    fun start(context: Context) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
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

                // 첫 로딩 시에는 기존에 이미 받았던 엽서 목록을 기록만 하고 알림은 띄우지 않는다.
                if (isInitialLoad) {
                    isInitialLoad = false
                    snapshots.documents.forEach { notifiedIds.add(it.id) }
                    return@addSnapshotListener
                }

                for (change in snapshots.documentChanges) {
                    if (change.type == DocumentChange.Type.ADDED) {
                        val doc = change.document
                        if (notifiedIds.add(doc.id)) {
                            val postcard = SentPostcard.fromSnapshot(doc) ?: continue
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
    }

    private fun showPostcardToast(context: Context, postcard: SentPostcard) {
        val message = "${postcard.senderNickname}님이 엽서를 보냈어요!\n[${postcard.placeName}]"
        JupToast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}