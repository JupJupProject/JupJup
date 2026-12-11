package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.jupjup.app.databinding.ActivityGroupChatBinding
import com.jupjup.app.postcard.EXTRA_TRANSFER_ID
import com.jupjup.app.postcard.OwnedPostcardRepository
import com.jupjup.app.postcard.PostcardContent
import com.jupjup.app.postcard.PostcardDesign
import com.jupjup.app.postcard.PostcardRenderer
import com.jupjup.app.postcard.ReceivedPostcardDetailActivity
import com.jupjup.app.postcard.SendPostcardActivity
import com.jupjup.app.postcard.SentPostcardDetailActivity
import com.jupjup.app.postcard.TargetType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GroupChatActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGroupChatBinding
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var groupCode = ""
    private var groupName = ""
    private var currentUid = ""
    private var memberNicknames: Map<String, String> = emptyMap()
    private var groupListener: ListenerRegistration? = null
    private var messageListener: ListenerRegistration? = null
    private var isListeningMessages = false
    private var isActivityStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGroupChatBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }

        groupCode = intent.getStringExtra(EXTRA_GROUP_CODE).orEmpty()
        groupName = intent.getStringExtra(EXTRA_GROUP_NAME).orEmpty()

        binding.groupChatTitle.text = groupName.ifBlank { "그룹 채팅" }
        binding.groupChatGroupAvatar.text = groupName.firstOrNull()?.toString() ?: "✉"

        val user = auth.currentUser
        if (groupCode.isBlank() || user == null) {
            showMessage("로그인한 계정과 그룹 정보가 필요합니다.")
            finish()
            return
        }
        currentUid = user.uid

        binding.groupChatBackButton.setOnClickListener { finish() }
        binding.groupChatAttachmentButton.setOnClickListener { pickPostcardToSend() }
        binding.groupChatSendButton.setOnClickListener { sendMessage() }
    }

    override fun onStart() {
        super.onStart()
        com.jupjup.app.postcard.IncomingPostcardNotifier.start(this)
        isActivityStarted = true
        if (groupCode.isNotBlank() && currentUid.isNotBlank()) loadGroupAndListen()
    }

    override fun onStop() {
        isActivityStarted = false
        groupListener?.remove()
        groupListener = null
        messageListener?.remove()
        messageListener = null
        isListeningMessages = false
        super.onStop()
    }

    private fun loadGroupAndListen() {
        groupListener?.remove()
        groupListener = db.collection(GROUPS_COLLECTION).document(groupCode)
            .addSnapshotListener { group, error ->
                if (!isActivityStarted || isFinishing || isDestroyed) return@addSnapshotListener
                if (error != null) {
                    showMessage("그룹 정보를 불러오지 못했습니다. Firestore 규칙을 확인해 주세요.")
                    return@addSnapshotListener
                }
                if (group == null || !group.exists()) {
                    showMessage("그룹을 찾을 수 없습니다.")
                    finish()
                    return@addSnapshotListener
                }

                val memberUids = (group.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>().orEmpty()
                if (currentUid !in memberUids) {
                    showMessage("이 그룹의 구성원만 채팅을 볼 수 있습니다.")
                    finish()
                    return@addSnapshotListener
                }

                group.getString("name")?.takeIf { it.isNotBlank() }?.let { latestName ->
                    groupName = latestName
                    binding.groupChatTitle.text = latestName
                    binding.groupChatGroupAvatar.text = latestName.firstOrNull()?.toString() ?: "✉"
                }

                memberNicknames = (group.get("memberNicknames") as? Map<*, *>)
                    .orEmpty()
                    .mapNotNull { (uid, nickname) ->
                        val memberUid = uid as? String
                        val memberNickname = nickname as? String
                        if (memberUid != null && !memberNickname.isNullOrBlank()) {
                            memberUid to memberNickname
                        } else {
                            null
                        }
                    }
                    .toMap()

                if (!isListeningMessages) {
                    isListeningMessages = true
                    listenForMessages()
                }
            }
    }

    private fun listenForMessages() {
        messageListener?.remove()
        // 보안 규칙(hasOnly)을 지키면서 서버 타임스탬프 지연 없이 즉시 띄우기 위해 클라이언트에서 정렬
        messageListener = db.collection(GROUPS_COLLECTION)
            .document(groupCode)
            .collection(MESSAGES_COLLECTION)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (!isActivityStarted || isDestroyed) return@addSnapshotListener
                if (error != null) {
                    showMessage("메시지를 불러오지 못했습니다. Firestore 규칙을 확인해 주세요.")
                    return@addSnapshotListener
                }
                val sortedDocs = snapshot?.documents.orEmpty().sortedBy { doc ->
                    doc.getTimestamp(FIELD_SENT_AT)?.toDate()?.time ?: Long.MAX_VALUE
                }
                renderMessages(sortedDocs)
            }
    }

    private fun sendMessage() {
        val text = binding.groupChatMessageInput.text.toString().trim()
        if (text.isEmpty()) return
        if (text.length > MAX_MESSAGE_LENGTH) {
            showMessage("메시지는 ${MAX_MESSAGE_LENGTH}자까지 보낼 수 있습니다.")
            return
        }

        binding.groupChatSendButton.isEnabled = false
        // Firestore 보안 규칙의 keys().hasOnly(['senderUid', 'text', 'sentAt', 'messageType']) 준수
        val message = hashMapOf<String, Any>(
            FIELD_SENDER_UID to currentUid,
            FIELD_TEXT to text,
            FIELD_SENT_AT to FieldValue.serverTimestamp()
        )
        binding.groupChatMessageInput.text?.clear()

        db.collection(GROUPS_COLLECTION)
            .document(groupCode)
            .collection(MESSAGES_COLLECTION)
            .add(message)
            .addOnSuccessListener {
                scrollToLatestMessage()
            }
            .addOnFailureListener {
                if (!isDestroyed && binding.groupChatMessageInput.text.isNullOrBlank()) {
                    binding.groupChatMessageInput.setText(text)
                }
                showMessage("메시지를 보내지 못했습니다. 네트워크와 Firestore 규칙을 확인해 주세요.")
            }
            .addOnCompleteListener {
                if (!isDestroyed) binding.groupChatSendButton.isEnabled = true
            }
    }

    private fun pickPostcardToSend() {
        binding.groupChatAttachmentButton.isEnabled = false
        OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener { postcards ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                binding.groupChatAttachmentButton.isEnabled = true

                val sendable = postcards.filter { postcard ->
                    val placeGroupId = Places.find(postcard.placeId)?.groupId
                    placeGroupId == null || placeGroupId == groupCode
                }

                if (sendable.isEmpty()) {
                    showMessage("이 그룹에 보낼 수 있는 엽서가 없어요. 지도에서 엽서를 먼저 주워 주세요.")
                    return@addOnSuccessListener
                }

                val displayGroupName = groupName.ifBlank { "우리 그룹" }
                val labels = sendable.map { postcard ->
                    val isGroupPlace = Places.find(postcard.placeId)?.groupId != null
                    if (isGroupPlace) {
                        "${postcard.placeName} [$displayGroupName] (보유 ${postcard.count}장)"
                    } else {
                        "${postcard.placeName} (보유 ${postcard.count}장)"
                    }
                }.toTypedArray()

                AlertDialog.Builder(this)
                    .setTitle("보낼 엽서 선택")
                    .setItems(labels) { _, which ->
                        val postcard = sendable[which]
                        startActivity(
                            SendPostcardActivity.intent(this, postcard.placeId)
                                .putExtra(SendPostcardActivity.EXTRA_GROUP_ID, groupCode)
                                .putExtra(SendPostcardActivity.EXTRA_SHOW_IN_CHAT, true)
                        )
                    }
                    .setNegativeButton("취소", null)
                    .show()
            }
            .addOnFailureListener {
                if (isFinishing || isDestroyed) return@addOnFailureListener
                binding.groupChatAttachmentButton.isEnabled = true
                showMessage("보유 엽서를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.")
            }
    }

    private val renderedMessageIds = mutableSetOf<String>()
    private var lastRenderedDate: String? = null

    private fun renderMessages(messages: List<DocumentSnapshot>) {
        binding.groupChatEmptyState.visibility = if (messages.isEmpty()) View.VISIBLE else View.GONE

        if (messages.isEmpty()) {
            while (binding.groupChatMessageList.childCount > 1) {
                binding.groupChatMessageList.removeViewAt(1)
            }
            renderedMessageIds.clear()
            lastRenderedDate = null
            return
        }

        var hasNewItem = false
        messages.forEach { message ->
            if (!renderedMessageIds.add(message.id)) return@forEach

            hasNewItem = true
            val sentAt = message.getTimestamp(FIELD_SENT_AT)?.toDate() ?: Date()
            val day = SimpleDateFormat(DATE_FORMAT, Locale.KOREA).format(sentAt)
            if (day != lastRenderedDate) {
                addDateDivider(day)
                lastRenderedDate = day
            }

            val senderUid = message.getString(FIELD_SENDER_UID).orEmpty()
            when (message.getString(FIELD_MESSAGE_TYPE) ?: MESSAGE_TYPE_TEXT) {
                MESSAGE_TYPE_TEXT -> {
                    val text = message.getString(FIELD_TEXT)?.takeIf { it.isNotBlank() }
                        ?: return@forEach
                    addMessageRow(senderUid, text, sentAt)
                }
                MESSAGE_TYPE_POSTCARD -> addPostcardMessageRow(message, senderUid, sentAt)
            }
        }
        if (hasNewItem) scrollToLatestMessage()
    }

    private fun addDateDivider(day: String) {
        val divider = TextView(this).apply {
            text = day
            setTextAppearance(R.style.TextAppearance_JupJup_Caption)
            setTextColor(getColor(R.color.ink_secondary))
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setBackgroundResource(R.drawable.bg_chat_day_label)
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(12)
        }
        binding.groupChatMessageList.addView(divider, params)
    }

    private fun addMessageRow(senderUid: String, text: String, sentAt: Date?) {
        val isMine = senderUid == currentUid
        val bubble = TextView(this).apply {
            this.text = text
            maxWidth = dp(if (isMine) 240 else 250)
            setTextAppearance(R.style.TextAppearance_JupJup_Body)
            setPadding(
                resources.getDimensionPixelSize(R.dimen.bubble_padding_horizontal),
                resources.getDimensionPixelSize(R.dimen.bubble_padding_vertical),
                resources.getDimensionPixelSize(R.dimen.bubble_padding_horizontal),
                resources.getDimensionPixelSize(R.dimen.bubble_padding_vertical)
            )
            setBackgroundResource(
                if (isMine) R.drawable.bg_chat_bubble_outgoing else R.drawable.bg_chat_bubble
            )
        }
        addMessageContentRow(senderUid, sentAt, bubble)
    }

    private fun addPostcardMessageRow(message: DocumentSnapshot, senderUid: String, sentAt: Date?) {
        val transferId = message.getString(FIELD_POSTCARD_TRANSFER_ID) ?: return
        val placeId = message.getString(FIELD_POSTCARD_PLACE_ID) ?: return
        val targetType = TargetType.entries.firstOrNull {
            it.name == message.getString(FIELD_POSTCARD_TARGET_TYPE)
        } ?: return
        val receiverUids = (message.get("receiverUids") as? List<*>)
            ?.filterIsInstance<String>().orEmpty()
        val receiverNicknames = (message.get("receiverNicknames") as? List<*>)
            ?.filterIsInstance<String>().orEmpty()
        val senderNickname = message.getString(FIELD_SENDER_NICKNAME)
            ?.takeIf { it.isNotBlank() }
            ?: memberNicknames[senderUid]
            ?: "알 수 없는 사용자"
        val placeName = message.getString(FIELD_POSTCARD_PLACE_NAME).orEmpty()
        val groupName = message.getString(FIELD_POSTCARD_GROUP_NAME).orEmpty()
        val postcard = FrameLayout(this)
        val cardWidth = dp(236)
        PostcardRenderer.show(
            postcard,
            PostcardDesign.of(message.getString(FIELD_POSTCARD_DESIGN_ID)),
            PostcardContent(
                placeId = placeId,
                placeName = placeName,
                message = message.getString(FIELD_TEXT).orEmpty(),
                date = sentAt,
                to = if (targetType == TargetType.GROUP) {
                    groupName
                } else {
                    receiverNicknames.firstOrNull().orEmpty()
                },
                from = senderNickname,
            ),
            emptyMessage = getString(R.string.postcard_message_empty),
        )

        if (senderUid == currentUid || currentUid in receiverUids) {
            com.jupjup.app.postcard.FirestorePostcardRepository.cacheTransfer(
                com.jupjup.app.postcard.SentPostcard(
                    id = transferId,
                    senderUid = senderUid,
                    senderNickname = senderNickname,
                    receiverUids = receiverUids,
                    receiverNicknames = receiverNicknames,
                    groupId = groupCode,
                    groupName = groupName,
                    placeId = placeId,
                    placeName = placeName,
                    message = message.getString(FIELD_TEXT).orEmpty(),
                    designId = message.getString(FIELD_POSTCARD_DESIGN_ID) ?: PostcardDesign.DEFAULT.id,
                    targetType = targetType,
                    sentAt = sentAt,
                )
            )
            postcard.setOnClickListener {
                val detailActivity = if (senderUid == currentUid) {
                    SentPostcardDetailActivity::class.java
                } else {
                    ReceivedPostcardDetailActivity::class.java
                }
                startActivity(
                    Intent(this, detailActivity).putExtra(EXTRA_TRANSFER_ID, transferId)
                )
            }
        }
        addMessageContentRow(
            senderUid = senderUid,
            sentAt = sentAt,
            bubble = postcard,
            senderNickname = senderNickname,
            bubbleLayoutParams = LinearLayout.LayoutParams(cardWidth, cardWidth * 2 / 3),
        )
    }

    private fun addMessageContentRow(
        senderUid: String,
        sentAt: Date?,
        bubble: View,
        senderNickname: String? = null,
        bubbleLayoutParams: LinearLayout.LayoutParams? = null,
    ) {
        val isMine = senderUid == currentUid
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (isMine) Gravity.END else Gravity.START
        }
        val rowParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(12)
        }

        val nickname = senderNickname ?: memberNicknames[senderUid] ?: "알 수 없는 사용자"
        if (!isMine) {
            val avatar = TextView(this).apply {
                this.text = nickname.firstOrNull()?.toString() ?: "?"
                gravity = Gravity.CENTER
                setTextAppearance(R.style.TextAppearance_JupJup_Label)
                setBackgroundResource(R.drawable.bg_avatar)
                backgroundTintList = getColorStateList(avatarTone(senderUid))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            row.addView(avatar, LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                setMarginEnd(dp(8))
            })
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (isMine) Gravity.END else Gravity.START
        }
        if (!isMine) {
            val sender = TextView(this).apply {
                this.text = nickname
                setTextAppearance(R.style.TextAppearance_JupJup_BodySmall)
                setPadding(0, 0, 0, dp(4))
            }
            content.addView(sender)
        }

        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
        val time = TextView(this).apply {
            this.text = sentAt?.let {
                SimpleDateFormat(TIME_FORMAT, Locale.KOREA).format(it)
            } ?: "전송 중"
            setTextAppearance(R.style.TextAppearance_JupJup_Caption)
            maxLines = 1
        }
        val timeParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        if (isMine) {
            line.addView(time, timeParams.apply { marginEnd = dp(6) })
            if (bubbleLayoutParams == null) line.addView(bubble) else line.addView(bubble, bubbleLayoutParams)
        } else {
            if (bubbleLayoutParams == null) line.addView(bubble) else line.addView(bubble, bubbleLayoutParams)
            line.addView(time, timeParams.apply { marginStart = dp(6) })
        }
        content.addView(line)
        row.addView(content)
        binding.groupChatMessageList.addView(row, rowParams)
    }

    private fun avatarTone(uid: String): Int {
        val tones = intArrayOf(R.color.avatar_mint, R.color.avatar_sky, R.color.avatar_butter, R.color.avatar_sand)
        return tones[Math.floorMod(uid.hashCode(), tones.size)]
    }

    private fun scrollToLatestMessage() {
        binding.groupChatScrollView.post {
            binding.groupChatScrollView.fullScroll(View.FOCUS_DOWN)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showMessage(message: String) {
        JupToast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val EXTRA_GROUP_CODE = "group_code"
        const val EXTRA_GROUP_NAME = "group_name"
        private const val GROUPS_COLLECTION = "groups"
        private const val MESSAGES_COLLECTION = "messages"
        private const val FIELD_SENDER_UID = "senderUid"
        private const val FIELD_SENDER_NICKNAME = "senderNickname"
        private const val FIELD_TEXT = "text"
        private const val FIELD_SENT_AT = "sentAt"
        private const val FIELD_MESSAGE_TYPE = "messageType"
        private const val MESSAGE_TYPE_TEXT = "TEXT"
        private const val MESSAGE_TYPE_POSTCARD = "POSTCARD"
        private const val FIELD_POSTCARD_TRANSFER_ID = "postcardTransferId"
        private const val FIELD_POSTCARD_PLACE_ID = "placeId"
        private const val FIELD_POSTCARD_PLACE_NAME = "placeName"
        private const val FIELD_POSTCARD_GROUP_NAME = "groupName"
        private const val FIELD_POSTCARD_DESIGN_ID = "designId"
        private const val FIELD_POSTCARD_TARGET_TYPE = "targetType"
        private const val MAX_MESSAGE_LENGTH = 500
        private const val DATE_FORMAT = "yyyy년 M월 d일"
        private const val TIME_FORMAT = "a h:mm"
    }
}