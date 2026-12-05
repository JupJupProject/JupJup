package com.jupjup.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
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
import com.google.firebase.firestore.FirebaseFirestoreException
import com.jupjup.app.databinding.ActivityGroupBinding
import java.security.SecureRandom

data class GroupSummary(
    val id: String,
    val name: String,
    val memberCount: Int
)

class GroupActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGroupBinding
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGroupBinding.inflate(layoutInflater)
        setContentView(binding.root)
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        if (auth.currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        BottomNav.select(binding.bottomNav.root, BottomNav.Tab.GROUP)
        binding.bottomNav.navMapButton.setOnClickListener { finish() }
        binding.bottomNav.navAlbumButton.setOnClickListener {
            startActivity(Intent(this, AlbumActivity::class.java))
            finish()
        }
        binding.createGroupButton.setOnClickListener { showCreateGroupDialog() }
        binding.joinGroupButton.setOnClickListener { showJoinGroupDialog() }
    }

    override fun onStart() {
        super.onStart()
        if (::binding.isInitialized && auth.currentUser != null) {
            com.jupjup.app.postcard.IncomingPostcardNotifier.start(this)
            loadGroups()
        }
    }

    private fun showCreateGroupDialog() {
        val nameInput = EditText(this).apply {
            hint = "그룹 이름"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            filters = arrayOf(InputFilter.LengthFilter(30))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("그룹 만들기")
            .setMessage("그룹 이름을 입력하세요. 초대 코드는 자동으로 발급됩니다.")
            .setView(dialogInputContainer(nameInput))
            .setNegativeButton("취소", null)
            .setPositiveButton("만들기", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameInput.text.toString().trim()
                if (name.isEmpty()) {
                    nameInput.error = "그룹 이름을 입력해 주세요."
                } else {
                    dialog.dismiss()
                    createGroup(name)
                }
            }
        }
        dialog.show()
    }

    private fun showJoinGroupDialog() {
        val codeInput = EditText(this).apply {
            hint = "초대 코드"
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(InputFilter.LengthFilter(INVITE_CODE_LENGTH))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("그룹 참여하기")
            .setMessage("초대 코드를 입력하세요.")
            .setView(dialogInputContainer(codeInput))
            .setNegativeButton("취소", null)
            .setPositiveButton("참여", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val code = codeInput.text.toString().trim().uppercase()
                if (!INVITE_CODE_PATTERN.matches(code)) {
                    codeInput.error = "12자리 초대 코드를 입력해 주세요."
                } else {
                    dialog.dismiss()
                    joinGroup(code)
                }
            }
        }
        dialog.show()
    }

    private fun createGroup(name: String) {
        val user = auth.currentUser ?: return showMessage("로그인이 필요합니다.")
        val inviteCode = generateInviteCode()
        val groupRef = db.collection(GROUPS_COLLECTION).document(inviteCode)
        val userRef = db.collection(USERS_COLLECTION).document(user.uid)

        setActionsEnabled(false)
        db.runTransaction { transaction ->
            val nickname = requireNickname(transaction.get(userRef))
            if (transaction.get(groupRef).exists()) {
                throw IllegalStateException("초대 코드가 겹쳤습니다. 다시 시도해 주세요.")
            }
            val groupData = hashMapOf<String, Any>(
                "name" to name,
                "ownerUid" to user.uid,
                "memberUids" to listOf(user.uid),
                "memberNicknames" to mapOf(user.uid to nickname),
                "createdAt" to FieldValue.serverTimestamp()
            )
            transaction.set(groupRef, groupData)
            null
        }.addOnSuccessListener {
            setActionsEnabled(true)
            showMessage("그룹을 만들었습니다. 초대 코드: $inviteCode")
            loadGroups()
        }.addOnFailureListener { error ->
            setActionsEnabled(true)
            showFirestoreError(error)
        }
    }

    private fun joinGroup(inviteCode: String) {
        val user = auth.currentUser ?: return showMessage("로그인이 필요합니다.")
        val groupRef = db.collection(GROUPS_COLLECTION).document(inviteCode)
        val userRef = db.collection(USERS_COLLECTION).document(user.uid)

        setActionsEnabled(false)
        db.runTransaction { transaction ->
            val nickname = requireNickname(transaction.get(userRef))
            val group = transaction.get(groupRef)
            if (!group.exists()) {
                throw IllegalArgumentException("초대 코드가 올바르지 않습니다.")
            }

            val memberUids = group.get("memberUids") as? List<*> ?: emptyList<Any>()
            if (user.uid in memberUids) {
                throw IllegalStateException("이미 참여 중인 그룹입니다.")
            }
            if (memberUids.size >= MAX_GROUP_MEMBERS) {
                throw IllegalStateException("그룹 인원이 최대 4명입니다.")
            }

            transaction.update(
                groupRef,
                mapOf(
                    "memberUids" to FieldValue.arrayUnion(user.uid),
                    "memberNicknames.${user.uid}" to nickname
                )
            )
            null
        }.addOnSuccessListener {
            setActionsEnabled(true)
            showMessage("그룹에 참여했습니다.")
            loadGroups()
        }.addOnFailureListener { error ->
            setActionsEnabled(true)
            showFirestoreError(error)
        }
    }

    private fun loadGroups() {
        val uid = auth.currentUser?.uid ?: return
        db.collection(GROUPS_COLLECTION)
            .whereArrayContains("memberUids", uid)
            .get()
            .addOnSuccessListener { result ->
                val groups = result.documents.mapNotNull { document ->
                    val name = document.getString("name") ?: return@mapNotNull null
                    val memberUids = document.get("memberUids") as? List<*> ?: emptyList<Any>()
                    GroupSummary(document.id, name, memberUids.size)
                }.sortedBy { it.name.lowercase() }
                renderGroups(groups)
            }
            .addOnFailureListener { error -> showFirestoreError(error) }
    }

    private fun renderGroups(groups: List<GroupSummary>) {
        binding.groupListContainer.removeAllViews()
        binding.emptyGroupText.visibility = if (groups.isEmpty()) View.VISIBLE else View.GONE

        groups.forEach { group ->
            val item = layoutInflater.inflate(R.layout.item_group, binding.groupListContainer, false)
            item.findViewById<TextView>(R.id.groupAvatarTextView).text =
                group.name.firstOrNull()?.toString() ?: "✉"
            // 아바타 톤은 순서대로 돌려 쓴다(DESIGN.md "4. 색" 아바타)
            item.findViewById<TextView>(R.id.groupAvatarTextView).backgroundTintList =
                androidx.core.content.ContextCompat.getColorStateList(
                    this, AVATAR_TONES[binding.groupListContainer.childCount % AVATAR_TONES.size]
                )
            item.findViewById<TextView>(R.id.groupNameTextView).text = group.name
            item.findViewById<TextView>(R.id.groupMemberCountTextView).text =
                "멤버 ${group.memberCount}/${MAX_GROUP_MEMBERS}명"
            item.findViewById<TextView>(R.id.groupNewPostcardBadge).visibility = View.GONE
            item.setOnClickListener { openGroupRoom(group.id) }
            item.findViewById<TextView>(R.id.groupOpenChevron).setOnClickListener {
                openGroupRoom(group.id)
            }
            item.findViewById<Button>(R.id.groupMenuButton).setOnClickListener {
                copyInviteCode(group.id)
            }
            binding.groupListContainer.addView(item)
        }
    }

    private fun requireNickname(profile: DocumentSnapshot): String =
        profile.getString("nickname")?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("닉네임 정보를 찾을 수 없습니다. 다시 로그인해 주세요.")

    private fun openGroupRoom(code: String) {
        startActivity(
            Intent(this, GroupRoomActivity::class.java)
                .putExtra(GroupRoomActivity.EXTRA_GROUP_CODE, code)
        )
    }

    private fun copyInviteCode(code: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("초대 코드", code))
        showMessage("초대 코드를 복사했습니다.")
    }

    private fun generateInviteCode(): String = buildString {
        repeat(INVITE_CODE_LENGTH) {
            append(INVITE_CODE_ALPHABET[random.nextInt(INVITE_CODE_ALPHABET.length)])
        }
    }

    private fun setActionsEnabled(enabled: Boolean) {
        binding.createGroupButton.isEnabled = enabled
        binding.joinGroupButton.isEnabled = enabled
    }

    private fun showFirestoreError(error: Exception) {
        val message = when {
            error is FirebaseFirestoreException &&
                error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Firestore 규칙이 그룹 읽기 또는 저장을 거부했습니다. 그룹 규칙을 추가해 주세요."
            error.message?.contains("초대 코드") == true -> error.message!!
            error.message?.contains("이미 참여") == true -> error.message!!
            error.message?.contains("최대 4명") == true -> error.message!!
            error.message?.contains("닉네임") == true -> error.message!!
            else -> "그룹 요청에 실패했습니다. 네트워크와 Firestore 설정을 확인해 주세요."
        }
        showMessage(message)
    }

    /** AlertDialog에 입력 칸을 넣을 때 제목·안내 문구와 같은 좌우 여백(24dp)을 준다 */
    private fun dialogInputContainer(input: EditText): FrameLayout {
        val horizontal = (24 * resources.displayMetrics.density).toInt()
        return FrameLayout(this).apply {
            setPadding(horizontal, 0, horizontal, 0)
            addView(
                input,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
    }

    private fun showMessage(message: String) {
        JupToast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    companion object {
        private val AVATAR_TONES = intArrayOf(
            R.color.avatar_mint, R.color.avatar_sky, R.color.avatar_butter, R.color.avatar_sand
        )
        const val GROUPS_COLLECTION = "groups"
        const val USERS_COLLECTION = "users"
        const val MAX_GROUP_MEMBERS = 4
        private const val INVITE_CODE_LENGTH = 12
        private const val INVITE_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private val INVITE_CODE_PATTERN = Regex("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{12}")
        private val random = SecureRandom()
    }
}
