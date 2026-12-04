package com.jupjup.app

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.jupjup.app.databinding.ActivityGroupChatBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class GroupChatActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGroupChatBinding
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var groupCode = ""
    private var currentUid = ""
    private var memberNicknames: Map<String, String> = emptyMap()
    private var messageListener: ListenerRegistration? = null
    private var isActivityStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGroupChatBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // 키보드가 올라오면 입력줄이 키보드 위로 올라오도록 IME 높이도 반영
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }

        groupCode = intent.getStringExtra(EXTRA_GROUP_CODE).orEmpty()
        val groupName = intent.getStringExtra(EXTRA_GROUP_NAME).orEmpty()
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
        binding.groupChatAttachmentButton.setOnClickListener {
            showMessage("첨부 기능은 아직 연결되지 않았어요.")
        }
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
        messageListener?.remove()
        messageListener = null
        super.onStop()
    }

    private fun loadGroupAndListen() {
        db.collection(GROUPS_COLLECTION).document(groupCode).get()
            .addOnSuccessListener { group ->
                if (!isActivityStarted || isFinishing || isDestroyed) return@addOnSuccessListener
                if (!group.exists()) {
                    showMessage("그룹을 찾을 수 없습니다.")
                    finish()
                    return@addOnSuccessListener
                }

                val memberUids = (group.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>().orEmpty()
                if (currentUid !in memberUids) {
                    showMessage("이 그룹의 구성원만 채팅을 볼 수 있습니다.")
                    finish()
                    return@addOnSuccessListener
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
                listenForMessages()
            }
            .addOnFailureListener {
                if (!isActivityStarted || isDestroyed) return@addOnFailureListener
                showMessage("그룹 정보를 불러오지 못했습니다. Firestore 규칙을 확인해 주세요.")
            }
    }

    private fun listenForMessages() {
        messageListener?.remove()
        messageListener = db.collection(GROUPS_COLLECTION)
            .document(groupCode)
            .collection(MESSAGES_COLLECTION)
            .orderBy(FIELD_SENT_AT, Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (!isActivityStarted || isDestroyed) return@addSnapshotListener
                if (error != null) {
                    showMessage("메시지를 불러오지 못했습니다. Firestore 규칙을 확인해 주세요.")
                    return@addSnapshotListener
                }
                renderMessages(snapshot?.documents.orEmpty())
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
        val message = hashMapOf<String, Any>(
            FIELD_SENDER_UID to currentUid,
            FIELD_TEXT to text,
            FIELD_SENT_AT to FieldValue.serverTimestamp()
        )
        db.collection(GROUPS_COLLECTION)
            .document(groupCode)
            .collection(MESSAGES_COLLECTION)
            .add(message)
            .addOnSuccessListener {
                binding.groupChatMessageInput.text?.clear()
                scrollToLatestMessage()
            }
            .addOnFailureListener {
                showMessage("메시지를 보내지 못했습니다. 네트워크와 Firestore 규칙을 확인해 주세요.")
            }
            .addOnCompleteListener {
                if (!isDestroyed) binding.groupChatSendButton.isEnabled = true
            }
    }

    private fun renderMessages(messages: List<DocumentSnapshot>) {
        val messageList = binding.groupChatMessageList
        while (messageList.childCount > 1) {
            messageList.removeViewAt(1)
        }

        binding.groupChatEmptyState.visibility = if (messages.isEmpty()) View.VISIBLE else View.GONE
        var previousDay: String? = null
        messages.forEach { message ->
            val sentAt = message.getTimestamp(FIELD_SENT_AT)?.toDate()
            if (sentAt != null) {
                val day = SimpleDateFormat(DATE_FORMAT, Locale.KOREA).format(sentAt)
                if (day != previousDay) {
                    addDateDivider(day)
                    previousDay = day
                }
            }

            val text = message.getString(FIELD_TEXT)?.takeIf { it.isNotBlank() } ?: return@forEach
            val senderUid = message.getString(FIELD_SENDER_UID).orEmpty()
            addMessageRow(senderUid, text, sentAt)
        }
        scrollToLatestMessage()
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

        val nickname = memberNicknames[senderUid] ?: "알 수 없는 사용자"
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

        // 말풍선 옆에 보낸 시각(내 것은 왼쪽, 받은 것은 오른쪽)
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
        }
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
            line.addView(bubble)
        } else {
            line.addView(bubble)
            line.addView(time, timeParams.apply { marginStart = dp(6) })
        }
        content.addView(line)
        row.addView(content)
        binding.groupChatMessageList.addView(row, rowParams)
    }

    /** 보낸 사람마다 같은 아바타 톤. 복숭아는 '내 것'이라 쓰지 않는다. */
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
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val EXTRA_GROUP_CODE = "group_code"
        const val EXTRA_GROUP_NAME = "group_name"
        private const val GROUPS_COLLECTION = "groups"
        private const val MESSAGES_COLLECTION = "messages"
        private const val FIELD_SENDER_UID = "senderUid"
        private const val FIELD_TEXT = "text"
        private const val FIELD_SENT_AT = "sentAt"
        private const val MAX_MESSAGE_LENGTH = 500
        private const val DATE_FORMAT = "yyyy년 M월 d일"
        private const val TIME_FORMAT = "a h:mm"
    }
}
