package com.jupjup.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.jupjup.app.databinding.ActivityGroupRoomBinding
import com.jupjup.app.postcard.EXTRA_TRANSFER_ID
import com.jupjup.app.postcard.OwnedPostcardRepository
import com.jupjup.app.postcard.PostcardImages
import com.jupjup.app.postcard.ReceivedPostcardDetailActivity
import com.jupjup.app.postcard.SendPostcardActivity
import com.jupjup.app.postcard.SentPostcard
import com.jupjup.app.postcard.SentPostcardDetailActivity
import com.jupjup.app.postcard.TargetType
import com.jupjup.app.postcard.formatPostcardDate

class GroupRoomActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGroupRoomBinding
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var groupName = "그룹"
    private var inviteCode = ""
    private var nicknameBackfillTried = false
    private var groupListener: ListenerRegistration? = null
    private var sharedPostcardsListener: ListenerRegistration? = null
    private var sharedPostcardsGroupCreatedAt: Timestamp? = null
    private var isActivityStarted = false

    private var cachedOwnedPostcards: List<com.jupjup.app.postcard.OwnedPostcard>? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGroupRoomBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, 0)
            insets
        }

        inviteCode = intent.getStringExtra(EXTRA_GROUP_CODE).orEmpty()
        if (inviteCode.isBlank()) {
            showMessage("그룹 정보를 찾을 수 없습니다.")
            finish()
            return
        }
        if (auth.currentUser == null) {
            showMessage("로그인한 계정이 있어야 그룹 방을 볼 수 있습니다.")
            finish()
            return
        }

        binding.groupRoomBackButton.setOnClickListener { finish() }
        binding.groupRoomCopyInviteCodeButton.setOnClickListener { copyInviteCode() }
        binding.groupRoomInviteButton.setOnClickListener { shareInviteCode() }
        binding.groupRoomChatButton.setOnClickListener {
            startActivity(
                Intent(this, GroupChatActivity::class.java)
                    .putExtra(GroupChatActivity.EXTRA_GROUP_CODE, inviteCode)
                    .putExtra(GroupChatActivity.EXTRA_GROUP_NAME, groupName)
            )
        }
        binding.groupRoomMenuButton.setOnClickListener { showGroupInfo() }
        binding.groupRoomSendPostcardButton.setOnClickListener { pickPostcardToSend() }

        BottomNav.applyBottomInset(binding.bottomNav.root)
        BottomNav.select(binding.bottomNav.root, BottomNav.Tab.GROUP, animate = false)
        binding.bottomNav.navMapButton.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            finish()
        }
        binding.bottomNav.navAlbumButton.setOnClickListener {
            startActivity(Intent(this, AlbumActivity::class.java))
            finish()
        }
        binding.bottomNav.navGroupButton.setOnClickListener { finish() }
    }

    override fun onStart() {
        super.onStart()
        isActivityStarted = true
        com.jupjup.app.postcard.IncomingPostcardNotifier.start(this)
        if (isFinishing || inviteCode.isBlank() || auth.currentUser == null) return
        listenToGroup()

        OwnedPostcardRepository.loadOwnedPostcards().addOnSuccessListener {
            if (!isDestroyed) cachedOwnedPostcards = it
        }
    }

    override fun onStop() {
        isActivityStarted = false
        groupListener?.remove()
        groupListener = null
        sharedPostcardsListener?.remove()
        sharedPostcardsListener = null
        sharedPostcardsGroupCreatedAt = null
        super.onStop()
    }

    private fun listenToGroup() {
        val user = auth.currentUser ?: return
        groupListener?.remove()
        groupListener = db.collection(GROUPS_COLLECTION).document(inviteCode)
            .addSnapshotListener(MetadataChanges.INCLUDE) { group, error ->
                if (isFinishing || isDestroyed) return@addSnapshotListener
                if (error != null) {
                    showFirestoreError(error)
                    if (error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                        finish()
                    }
                    return@addSnapshotListener
                }
                if (group == null) return@addSnapshotListener
                if (!group.exists()) {
                    if (group.metadata.isFromCache) return@addSnapshotListener
                    showMessage("그룹을 찾을 수 없습니다.")
                    finish()
                    return@addSnapshotListener
                }
                val memberUids = (group.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>().orEmpty()
                if (user.uid !in memberUids) {
                    if (group.metadata.isFromCache) return@addSnapshotListener
                    showMessage("그룹 구성원에서 나가 그룹방을 닫습니다.")
                    finish()
                    return@addSnapshotListener
                }

                groupName = group.getString("name") ?: "그룹"
                binding.groupRoomToolbarTitle.text = groupName
                binding.groupRoomNameTextView.text = groupName
                binding.groupRoomMemberCountTextView.text =
                    "멤버 ${memberUids.size}/${MAX_GROUP_MEMBERS}명"
                binding.groupRoomInviteCodeTextView.text = inviteCode
                val memberNicknames = (group.get("memberNicknames") as? Map<*, *>).orEmpty()
                renderMemberChips(user.uid, memberUids, memberNicknames)

                val groupCreatedAt = group.getTimestamp("createdAt")
                // 캐시 여부와 무관하게 createdAt이 확보되는 즉시 리스너 등록
                if (groupCreatedAt != null && sharedPostcardsGroupCreatedAt != groupCreatedAt) {
                    listenToSharedPostcards(groupCreatedAt)
                }

                if (memberNicknames[user.uid].let { it !is String || it.isBlank() } &&
                    !nicknameBackfillTried
                ) {
                    nicknameBackfillTried = true
                    backfillMyNickname(user.uid)
                }
            }
    }

    /** Firestore 보안 규칙(canReadGroupSharedTransfer)과 100% 일치하는 조건으로 그룹 전체 엽서 구독 */
    private fun listenToSharedPostcards(groupCreatedAt: Timestamp) {
        sharedPostcardsListener?.remove()
        sharedPostcardsGroupCreatedAt = groupCreatedAt
        sharedPostcardsListener = db.collection(SentPostcard.COLLECTION)
            .whereEqualTo(SentPostcard.FIELD_GROUP_ID, inviteCode)
            .whereEqualTo(SentPostcard.FIELD_TARGET_TYPE, TargetType.GROUP.name)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (!isActivityStarted || isFinishing || isDestroyed) return@addSnapshotListener
                if (error != null) {
                    Log.e("GroupRoomActivity", "함께 받은 엽서 조회 오류: ${error.code}", error)
                    return@addSnapshotListener
                }

                val postcards = snapshot?.documents.orEmpty()
                    .mapNotNull(SentPostcard::fromSnapshot)
                    .filter { postcard ->
                        val sentDate = postcard.sentAt
                        sentDate == null || sentDate.time >= groupCreatedAt.toDate().time
                    }
                    .sortedByDescending { it.sentAt?.time ?: Long.MAX_VALUE }

                renderSharedPostcards(postcards)
            }
    }

    private fun renderSharedPostcards(postcards: List<SentPostcard>) {
        val hasPostcards = postcards.isNotEmpty()
        binding.groupRoomEmptyPostcardState.visibility = if (hasPostcards) View.GONE else View.VISIBLE
        binding.groupRoomPostcardList.visibility = if (hasPostcards) View.VISIBLE else View.GONE
        binding.groupRoomPostcardList.removeAllViews()

        postcards.forEach { postcard ->
            val item = layoutInflater.inflate(
                R.layout.item_postcard,
                binding.groupRoomPostcardList,
                false,
            )
            item.findViewById<TextView>(R.id.itemPlaceName).text = postcard.placeName
            item.findViewById<ImageView>(R.id.postcardThumbnail).setImageResource(
                PostcardImages.forPlace(postcard.placeId) ?: R.drawable.postcard_placeholder
            )
            item.findViewById<TextView>(R.id.itemSubText).text = getString(
                R.string.postcard_item_sub,
                postcard.senderNickname,
                postcard.groupName,
            )
            item.findViewById<TextView>(R.id.itemDateText).text = formatPostcardDate(postcard.sentAt)
            item.setOnClickListener {
                val detailActivity = if (postcard.senderUid == auth.currentUser?.uid) {
                    SentPostcardDetailActivity::class.java
                } else {
                    ReceivedPostcardDetailActivity::class.java
                }
                startActivity(
                    Intent(this, detailActivity).putExtra(EXTRA_TRANSFER_ID, postcard.id)
                )
            }
            binding.groupRoomPostcardList.addView(item)
        }
    }

    private fun backfillMyNickname(uid: String) {
        db.collection(USERS_COLLECTION).document(uid).get()
            .addOnSuccessListener { profile ->
                val nickname = profile.getString("nickname")?.takeIf { it.isNotBlank() }
                    ?: return@addOnSuccessListener
                db.collection(GROUPS_COLLECTION).document(inviteCode)
                    .update("memberNicknames.$uid", nickname)
            }
            .addOnFailureListener { }
    }

    private fun renderMemberChips(
        myUid: String,
        memberUids: List<String>,
        nicknames: Map<*, *>
    ) {
        binding.groupRoomMemberList.removeAllViews()
        memberUids.sortedByDescending { it == myUid }.forEach { memberUid ->
            val nickname = (nicknames[memberUid] as? String)
                ?.takeIf { it.isNotBlank() }
                ?: "알 수 없는 사용자"
            val label = if (memberUid == myUid && nickname != "알 수 없는 사용자") {
                "$nickname (나)"
            } else {
                nickname
            }
            addMemberChip(nickname.firstOrNull()?.toString() ?: "?", label)
        }
    }

    private fun pickPostcardToSend() {
        val cached = cachedOwnedPostcards
        if (cached != null) {
            showSendPostcardDialog(cached)
            // 뒤에서 최신 보유 수량 갱신
            OwnedPostcardRepository.loadOwnedPostcards().addOnSuccessListener {
                if (!isDestroyed) cachedOwnedPostcards = it
            }
            return
        }

        binding.groupRoomSendPostcardButton.isEnabled = false
        OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener { postcards ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                binding.groupRoomSendPostcardButton.isEnabled = true
                cachedOwnedPostcards = postcards
                showSendPostcardDialog(postcards)
            }
            .addOnFailureListener {
                if (isFinishing || isDestroyed) return@addOnFailureListener
                binding.groupRoomSendPostcardButton.isEnabled = true
                showMessage("보유 엽서를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.")
            }
    }

    private fun showSendPostcardDialog(postcards: List<com.jupjup.app.postcard.OwnedPostcard>) {
        val sendable = postcards.filter { postcard ->
            val placeGroupId = Places.find(postcard.placeId)?.groupId
            placeGroupId == null || placeGroupId == inviteCode
        }

        if (sendable.isEmpty()) {
            showMessage("이 그룹에 보낼 수 있는 엽서가 없어요. 지도에서 엽서를 먼저 주워 주세요.")
            return
        }

        val labels = sendable.map { postcard ->
            val isGroupPlace = Places.find(postcard.placeId)?.groupId != null
            if (isGroupPlace) {
                "${postcard.placeName} [$groupName] (보유 ${postcard.count}장)"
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
                        .putExtra(SendPostcardActivity.EXTRA_GROUP_ID, inviteCode)
                )
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun addMemberChip(avatarLabel: String, name: String) {
        val chip = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val avatar = TextView(this).apply {
            text = avatarLabel
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.ink))
            textSize = 15f
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(getColor(R.color.avatar_sand))
            }
        }
        chip.addView(avatar, LinearLayout.LayoutParams(dp(36), dp(36)))
        val label = TextView(this).apply {
            text = name
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(getColor(R.color.ink_secondary))
            textSize = 12f
        }
        chip.addView(label, LinearLayout.LayoutParams(dp(68), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })
        binding.groupRoomMemberList.addView(
            chip,
            LinearLayout.LayoutParams(dp(72), LinearLayout.LayoutParams.WRAP_CONTENT)
        )
    }

    private fun copyInviteCode() {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("초대 코드", inviteCode))
        showMessage("초대 코드를 복사했습니다.")
    }

    private fun shareInviteCode() {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "줍줍 그룹 ‘$groupName’에 초대할게요. 초대 코드: $inviteCode")
        }
        startActivity(Intent.createChooser(shareIntent, "초대 코드 공유"))
    }

    private fun showGroupInfo() {
        AlertDialog.Builder(this)
            .setTitle(groupName)
            .setMessage("초대 코드: $inviteCode")
            .setPositiveButton("코드 복사") { _, _ -> copyInviteCode() }
            .setNegativeButton("닫기", null)
            .show()
    }

    private fun showFirestoreError(error: Exception) {
        val message = if (error is FirebaseFirestoreException &&
            error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        ) {
            "Firestore 규칙이 그룹 정보 조회를 거부했습니다. 그룹 규칙을 확인해 주세요."
        } else {
            error.message ?: "그룹 정보를 불러오지 못했습니다. 네트워크를 확인해 주세요."
        }
        showMessage(message)
    }

    private fun showMessage(message: String) {
        JupToast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_GROUP_CODE = "group_code"
        private const val GROUPS_COLLECTION = "groups"
        private const val USERS_COLLECTION = "users"
        private const val MAX_GROUP_MEMBERS = 4
    }
}