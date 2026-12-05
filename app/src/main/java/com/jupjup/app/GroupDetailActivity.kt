package com.jupjup.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.jupjup.app.databinding.ActivityGroupDetailBinding

/** 그룹 상세: 초대 코드와 구성원 목록. 구성원 중 본인은 '나'로 표시한다. */
class GroupDetailActivity : AppCompatActivity() {
    private lateinit var binding: ActivityGroupDetailBinding
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private lateinit var groupId: String
    private var nicknameBackfillTried = false

    private data class Member(
        val uid: String,
        val nickname: String?,
        val isMe: Boolean,
        val isOwner: Boolean
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityGroupDetailBinding.inflate(layoutInflater)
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
        val id = intent.getStringExtra(EXTRA_GROUP_ID)
        if (id.isNullOrBlank()) {
            showMessage("그룹 정보를 찾을 수 없습니다.")
            finish()
            return
        }
        groupId = id

        binding.groupDetailBackButton.setOnClickListener { finish() }
        binding.groupDetailInviteCodeTextView.text = groupId
        binding.groupDetailCopyButton.setOnClickListener { copyInviteCode() }
        binding.groupDetailRetryButton.setOnClickListener { loadGroup() }
    }

    override fun onStart() {
        super.onStart()
        if (::groupId.isInitialized && auth.currentUser != null) loadGroup()
    }

    private fun loadGroup() {
        val uid = auth.currentUser?.uid ?: return
        showLoading()
        db.collection(GroupActivity.GROUPS_COLLECTION).document(groupId).get()
            .addOnSuccessListener { document ->
                if (isDestroyed) return@addOnSuccessListener
                val memberUids = (document.get("memberUids") as? List<*>)
                    ?.filterIsInstance<String>().orEmpty()
                if (!document.exists() || uid !in memberUids) {
                    showMessage("참여 중인 그룹이 아닙니다.")
                    finish()
                    return@addOnSuccessListener
                }

                val nicknames = (document.get("memberNicknames") as? Map<*, *>).orEmpty()
                if (nicknames[uid] == null && !nicknameBackfillTried) {
                    // memberNicknames 도입 전에 만든 그룹이면 내 닉네임을 채워 넣고 다시 불러온다.
                    nicknameBackfillTried = true
                    backfillMyNickname(uid)
                    return@addOnSuccessListener
                }
                render(document, memberUids, nicknames, uid)
            }
            .addOnFailureListener { error ->
                if (isDestroyed) return@addOnFailureListener
                showError(error)
            }
    }

    private fun backfillMyNickname(uid: String) {
        db.collection(GroupActivity.USERS_COLLECTION).document(uid).get()
            .continueWithTask { task ->
                val nickname = task.result?.getString("nickname")
                    ?: throw IllegalStateException("닉네임 정보를 찾을 수 없습니다.")
                db.collection(GroupActivity.GROUPS_COLLECTION).document(groupId)
                    .update("memberNicknames.$uid", nickname)
            }
            // 실패해도 화면은 보여준다. 내 닉네임 자리에는 '알 수 없는 사용자'가 표시됨
            .addOnCompleteListener { if (!isDestroyed) loadGroup() }
    }

    private fun render(
        document: DocumentSnapshot,
        memberUids: List<String>,
        nicknames: Map<*, *>,
        myUid: String
    ) {
        val ownerUid = document.getString("ownerUid")
        val members = memberUids.map { memberUid ->
            Member(
                uid = memberUid,
                nickname = nicknames[memberUid] as? String,
                isMe = memberUid == myUid,
                isOwner = memberUid == ownerUid
            )
        }.sortedByDescending { it.isMe } // 나를 맨 위에

        binding.groupDetailNameTextView.text = document.getString("name") ?: "이름 없는 그룹"
        binding.groupDetailMemberCountTextView.text =
            "구성원 ${members.size}/${GroupActivity.MAX_GROUP_MEMBERS}명"

        binding.groupDetailMemberContainer.removeAllViews()
        members.forEach { member ->
            val row = layoutInflater.inflate(
                R.layout.item_group_member,
                binding.groupDetailMemberContainer,
                false
            )
            row.findViewById<TextView>(R.id.memberNicknameTextView).text =
                member.nickname ?: "알 수 없는 사용자"
            row.findViewById<TextView>(R.id.memberMeBadge).visibility =
                if (member.isMe) View.VISIBLE else View.GONE
            row.findViewById<TextView>(R.id.memberOwnerBadge).visibility =
                if (member.isOwner) View.VISIBLE else View.GONE
            binding.groupDetailMemberContainer.addView(row)
        }

        binding.groupDetailStatusTextView.visibility = View.GONE
        binding.groupDetailRetryButton.visibility = View.GONE
        binding.groupDetailContent.visibility = View.VISIBLE
    }

    private fun showLoading() {
        binding.groupDetailStatusTextView.text = "불러오는 중…"
        binding.groupDetailStatusTextView.visibility = View.VISIBLE
        binding.groupDetailRetryButton.visibility = View.GONE
    }

    private fun showError(error: Exception) {
        val message = if (error is FirebaseFirestoreException &&
            error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        ) {
            "Firestore 규칙이 그룹 조회를 거부했습니다."
        } else {
            "그룹 정보를 불러오지 못했습니다. 네트워크를 확인하고 다시 시도해 주세요."
        }
        binding.groupDetailStatusTextView.text = message
        binding.groupDetailStatusTextView.visibility = View.VISIBLE
        binding.groupDetailRetryButton.visibility = View.VISIBLE
    }

    private fun copyInviteCode() {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("초대 코드", groupId))
        showMessage("초대 코드를 복사했습니다.")
    }

    private fun showMessage(message: String) {
        JupToast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    companion object {
        const val EXTRA_GROUP_ID = "extra_group_id"
    }
}
