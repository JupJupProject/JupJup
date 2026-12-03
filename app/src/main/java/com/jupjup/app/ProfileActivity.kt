package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.CompoundButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.WriteBatch
import java.text.DateFormat
import java.util.Locale

class ProfileActivity : AppCompatActivity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var profileLoaded = false
    private var storedLocationConsent = false
    private var savedNicknameClaimKey: String? = null
    private lateinit var locationConsentSwitch: CompoundButton
    private lateinit var deleteAccountButton: android.widget.Button
    private lateinit var authMethodsStatus: TextView
    private lateinit var kakaoLinkButton: android.widget.Button
    private lateinit var emailLinkButton: android.widget.Button
    private var kakaoLinkInFlight = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)
        // targetSdk 35+는 화면이 시스템 바 아래까지 그려진다 → 바 높이만큼 여백
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.profileRoot)) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val user = auth.currentUser
        if (user == null) {
            openLogin()
            return
        }
        kakaoLinkInFlight = savedInstanceState?.getBoolean(KEY_KAKAO_LINK_IN_FLIGHT) ?: false

        locationConsentSwitch = findViewById(R.id.locationConsentSwitch)
        deleteAccountButton = findViewById(R.id.deleteAccountButton)
        authMethodsStatus = findViewById(R.id.profileAuthMethodsTextView)
        kakaoLinkButton = findViewById(R.id.profileKakaoLinkButton)
        emailLinkButton = findViewById(R.id.profileEmailLinkButton)

        findViewById<android.widget.Button>(R.id.profileBackButton).setOnClickListener { finish() }
        findViewById<android.widget.Button>(R.id.creditsButton).setOnClickListener {
            startActivity(Intent(this, CreditsActivity::class.java))
        }
        loadStats()
        findViewById<android.widget.Button>(R.id.privacyPolicyButton).setOnClickListener {
            openLegalDocument(LegalDocumentActivity.TYPE_PRIVACY)
        }
        findViewById<android.widget.Button>(R.id.termsButton).setOnClickListener {
            openLegalDocument(LegalDocumentActivity.TYPE_TERMS)
        }
        findViewById<android.widget.Button>(R.id.profileLogoutButton).setOnClickListener {
            auth.signOut()
            getSharedPreferences(LoginActivity.AUTH_PREFERENCES, MODE_PRIVATE)
                .edit().putBoolean(LoginActivity.AUTO_LOGIN_KEY, false).apply()
            openLogin()
        }
        deleteAccountButton.setOnClickListener { showDeleteAccountConfirmation(user) }
        kakaoLinkButton.setOnClickListener { linkKakaoProvider(user) }
        emailLinkButton.setOnClickListener { showEmailLoginLinkDialog(user) }
        locationConsentSwitch.setOnCheckedChangeListener { _, accepted ->
            if (profileLoaded && accepted != storedLocationConsent) {
                updateLocationConsent(user, accepted)
            }
        }

        loadProfile(user)
        updateAuthMethodControls(user)
        if (kakaoLinkInFlight) {
            kakaoLinkButton.isEnabled = false
            val pendingResult = auth.pendingAuthResult
            if (pendingResult != null) {
                completeKakaoLink(pendingResult, user)
            } else {
                kakaoLinkInFlight = false
                kakaoLinkButton.isEnabled = true
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_KAKAO_LINK_IN_FLIGHT, kakaoLinkInFlight)
        super.onSaveInstanceState(outState)
    }

    private fun updateAuthMethodControls(user: FirebaseUser) {
        val providerIds = user.providerData.map { it.providerId }.toSet()
        val hasKakao = KakaoAuthConfig.PROVIDER_ID in providerIds
        val hasEmailPassword = EmailAuthProvider.PROVIDER_ID in providerIds
        val linkedMethods = buildList {
            if (hasEmailPassword) add("이메일")
            if (hasKakao) add("카카오")
        }
        authMethodsStatus.text = if (linkedMethods.isEmpty()) {
            "연결된 로그인 방법을 확인할 수 없습니다."
        } else {
            "연결된 로그인: ${linkedMethods.joinToString(", ")}"
        }

        kakaoLinkButton.visibility = if (hasKakao) View.GONE else View.VISIBLE
        emailLinkButton.visibility = if (hasEmailPassword || user.email.isNullOrBlank()) {
            View.GONE
        } else {
            View.VISIBLE
        }
    }

    private fun linkKakaoProvider(user: FirebaseUser) {
        kakaoLinkButton.isEnabled = false
        kakaoLinkInFlight = true
        val task = auth.pendingAuthResult
            ?: user.startActivityForLinkWithProvider(this, KakaoAuthConfig.buildProvider())
        completeKakaoLink(task, user)
    }

    private fun completeKakaoLink(task: Task<AuthResult>, user: FirebaseUser) {
        task.addOnSuccessListener { result ->
            kakaoLinkInFlight = false
            val linkedUser = result.user ?: auth.currentUser ?: user
            updateAuthMethodControls(linkedUser)
            showMessage("카카오 로그인을 같은 계정에 연결했습니다.")
        }.addOnFailureListener { error ->
            kakaoLinkInFlight = false
            kakaoLinkButton.isEnabled = true
            if (error is FirebaseAuthUserCollisionException) {
                showMessage("이 카카오 계정은 다른 줍줍 계정에 이미 연결되어 있습니다.")
            } else {
                showMessage("카카오 연결에 실패했습니다. Firebase OIDC 설정을 확인해 주세요.")
            }
        }
    }

    private fun showEmailLoginLinkDialog(user: FirebaseUser) {
        val email = user.email?.trim().orEmpty()
        if (email.isBlank()) {
            showMessage("카카오 계정에서 이메일 제공에 동의해야 이메일 로그인을 연결할 수 있습니다.")
            return
        }

        val passwordInput = EditText(this).apply {
            hint = "새 비밀번호"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val confirmationInput = EditText(this).apply {
            hint = "비밀번호 확인"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val margin = (20 * resources.displayMetrics.density).toInt()
            setPadding(margin, 0, margin, 0)
            addView(passwordInput)
            addView(confirmationInput)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("이메일 로그인 연결")
            .setMessage("$email 주소와 새 비밀번호를 같은 계정에 연결합니다.")
            .setView(content)
            .setNegativeButton("취소", null)
            .setPositiveButton("연결", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val password = passwordInput.text.toString()
                if (password.length < MIN_PASSWORD_LENGTH ||
                    password.none { !it.isLetterOrDigit() && !it.isWhitespace() }
                ) {
                    passwordInput.error = "8자 이상이며 특수문자를 1개 이상 포함해 주세요."
                    return@setOnClickListener
                }
                if (password != confirmationInput.text.toString()) {
                    confirmationInput.error = "비밀번호가 일치하지 않습니다."
                    return@setOnClickListener
                }

                dialog.dismiss()
                emailLinkButton.isEnabled = false
                user.linkWithCredential(EmailAuthProvider.getCredential(email, password))
                    .addOnSuccessListener { result ->
                        val linkedUser = result.user ?: auth.currentUser ?: user
                        updateAuthMethodControls(linkedUser)
                        if (!linkedUser.isEmailVerified) {
                            linkedUser.sendEmailVerification().addOnCompleteListener { task ->
                                showMessage(
                                    if (task.isSuccessful) {
                                        "이메일 로그인을 연결했습니다. 이메일 인증을 완료해 주세요."
                                    } else {
                                        "이메일 로그인은 연결했지만 인증 메일 전송에 실패했습니다."
                                    }
                                )
                            }
                        } else {
                            showMessage("이메일 로그인을 같은 계정에 연결했습니다.")
                        }
                    }
                    .addOnFailureListener { error ->
                        emailLinkButton.isEnabled = true
                        if (error is FirebaseAuthUserCollisionException) {
                            showMessage("이 이메일은 다른 줍줍 계정에 이미 연결되어 있습니다.")
                        } else {
                            showMessage("이메일 로그인 연결에 실패했습니다. 계정 정보를 확인해 주세요.")
                        }
                    }
            }
        }
        dialog.show()
    }

    private fun loadProfile(user: FirebaseUser) {
        val nicknameView = findViewById<TextView>(R.id.profileNicknameTextView)
        val emailView = findViewById<TextView>(R.id.profileEmailTextView)
        val createdAtView = findViewById<TextView>(R.id.profileCreatedAtTextView)

        db.collection(USERS_COLLECTION).document(user.uid).get()
            .addOnSuccessListener { profile ->
                val nickname = profile.getString("nickname")
                nicknameView.text = nickname ?: "닉네임 정보 없음"
                findViewById<TextView>(R.id.profileAvatarTextView).text =
                    nickname?.trim()?.firstOrNull()?.toString() ?: "줍"
                savedNicknameClaimKey = profile.getString("nicknameClaimKey")
                    ?: nickname?.trim()?.lowercase()
                emailView.text = profile.getString("email") ?: user.email ?: "이메일 정보 없음"
                val createdAt = profile.getTimestamp("createdAt")?.toDate()
                createdAtView.text = createdAt?.let {
                    DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.KOREA).format(it)
                } ?: "확인할 수 없음"

                storedLocationConsent = profile.getBoolean("locationConsent") == true
                locationConsentSwitch.isChecked = storedLocationConsent
                profileLoaded = true
            }
            .addOnFailureListener { error ->
                nicknameView.text = "정보를 불러오지 못했습니다."
                emailView.text = user.email ?: "이메일 정보 없음"
                createdAtView.text = "확인할 수 없음"
                profileLoaded = true
                showFirestoreError(error)
            }
    }

    private fun updateLocationConsent(user: FirebaseUser, accepted: Boolean) {
        profileLoaded = false
        db.collection(USERS_COLLECTION).document(user.uid)
            .update(
                mapOf(
                    "locationConsent" to accepted,
                    "locationConsentVersion" to CONSENT_VERSION,
                    "locationConsentUpdatedAt" to FieldValue.serverTimestamp()
                )
            )
            .addOnSuccessListener {
                storedLocationConsent = accepted
                profileLoaded = true
                showMessage(
                    if (accepted) "위치정보 이용에 동의했습니다." else "위치정보 이용 동의를 철회했습니다."
                )
            }
            .addOnFailureListener { error ->
                profileLoaded = true
                locationConsentSwitch.isChecked = storedLocationConsent
                showFirestoreError(error)
            }
    }

    private fun showDeleteAccountConfirmation(user: FirebaseUser) {
        AlertDialog.Builder(this)
            .setTitle("회원 탈퇴")
            .setMessage(
                "프로필과 닉네임을 삭제하고 모든 그룹에서 탈퇴합니다. " +
                    "그룹장인 경우 남은 첫 구성원에게 권한을 넘기며, 혼자 남은 그룹은 삭제됩니다. " +
                    "계속하시겠습니까?"
            )
            .setNegativeButton("취소", null)
        .setPositiveButton("계속") { _, _ ->
            when {
                hasProvider(user, EmailAuthProvider.PROVIDER_ID) -> showPasswordConfirmation(user)
                hasProvider(user, KakaoAuthConfig.PROVIDER_ID) -> showKakaoDeleteConfirmation(user)
                else -> showMessage("계정을 확인할 로그인 방법이 없습니다.")
            }
        }
            .show()
    }

    private fun hasProvider(user: FirebaseUser, providerId: String): Boolean =
        user.providerData.any { it.providerId == providerId }

    private fun showKakaoDeleteConfirmation(user: FirebaseUser) {
        val confirmation = CheckBox(this).apply {
            text = "회원 탈퇴와 개인정보 삭제에 동의합니다."
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val margin = (20 * resources.displayMetrics.density).toInt()
            setPadding(margin, 0, margin, 0)
            addView(confirmation)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("카카오 본인 확인")
            .setMessage("카카오 계정으로 다시 확인한 뒤 회원 탈퇴를 진행합니다.")
            .setView(content)
            .setNegativeButton("취소", null)
            .setPositiveButton("카카오로 확인") { _, _ -> }
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (!confirmation.isChecked) {
                    showMessage("탈퇴 확인란을 체크해 주세요.")
                    return@setOnClickListener
                }
                dialog.dismiss()
                deleteAccountButton.isEnabled = false
                user.startActivityForReauthenticateWithProvider(this, KakaoAuthConfig.buildProvider())
                    .addOnSuccessListener { removeFirestoreDataThenAuthUser(user) }
                    .addOnFailureListener {
                        deleteAccountButton.isEnabled = true
                        showMessage("카카오 본인 확인에 실패했습니다. 다시 시도해 주세요.")
                    }
            }
        }
        dialog.show()
    }

    private fun showPasswordConfirmation(user: FirebaseUser) {
        val passwordInput = EditText(this).apply {
            hint = "현재 비밀번호"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val confirmation = CheckBox(this).apply {
            text = "회원 탈퇴와 개인정보 삭제에 동의합니다."
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val margin = (20 * resources.displayMetrics.density).toInt()
            setPadding(margin, 0, margin, 0)
            addView(passwordInput)
            addView(confirmation)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("본인 확인")
            .setMessage("탈퇴를 완료하려면 현재 비밀번호를 입력해 주세요.")
            .setView(content)
            .setNegativeButton("취소", null)
            .setPositiveButton("회원 탈퇴", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val password = passwordInput.text.toString()
                if (password.isEmpty()) {
                    passwordInput.error = "비밀번호를 입력해 주세요."
                    return@setOnClickListener
                }
                if (!confirmation.isChecked) {
                    showMessage("탈퇴 확인란을 체크해 주세요.")
                    return@setOnClickListener
                }
                dialog.dismiss()
                reauthenticateAndDelete(user, password)
            }
        }
        dialog.show()
    }

    private fun reauthenticateAndDelete(user: FirebaseUser, password: String) {
        val email = user.email
        if (email.isNullOrBlank()) {
            showMessage("이메일 계정 정보가 없어 본인 확인을 할 수 없습니다.")
            return
        }

        deleteAccountButton.isEnabled = false
        user.reauthenticate(EmailAuthProvider.getCredential(email, password))
            .addOnSuccessListener { removeFirestoreDataThenAuthUser(user) }
            .addOnFailureListener {
                deleteAccountButton.isEnabled = true
                showMessage("비밀번호가 올바르지 않거나 다시 로그인이 필요합니다.")
            }
    }

    private fun removeFirestoreDataThenAuthUser(user: FirebaseUser) {
        val uid = user.uid
        db.collection(GROUPS_COLLECTION)
            .whereArrayContains("memberUids", uid)
            .get()
            .addOnSuccessListener { groups ->
                val claimKey = savedNicknameClaimKey
                if (claimKey == null) {
                    commitAccountCleanup(user, groups.documents, null)
                    return@addOnSuccessListener
                }

                val claimRef = db.collection(NICKNAME_CLAIMS_COLLECTION).document(claimKey)
                claimRef.get()
                    .addOnSuccessListener { claim ->
                        val claimOwnerUid = claim.getString("uid")
                        val claimBelongsToUser = claim.exists() &&
                            (claimOwnerUid == null || claimOwnerUid == uid)
                        commitAccountCleanup(
                            user,
                            groups.documents,
                            if (claimBelongsToUser) claimRef else null
                        )
                    }
                    .addOnFailureListener { error ->
                        deleteAccountButton.isEnabled = true
                        showFirestoreError(error)
                    }
            }
            .addOnFailureListener { error ->
                deleteAccountButton.isEnabled = true
                showFirestoreError(error)
            }
    }

    private fun commitAccountCleanup(
        user: FirebaseUser,
        groups: List<com.google.firebase.firestore.DocumentSnapshot>,
        nicknameClaimRef: com.google.firebase.firestore.DocumentReference?
    ) {
        val uid = user.uid
        val batches = mutableListOf<WriteBatch>()
        var batch = db.batch()
        var writeCount = 0

        fun queueWrite(write: (WriteBatch) -> Unit) {
            if (writeCount == MAX_BATCH_WRITES) {
                batches.add(batch)
                batch = db.batch()
                writeCount = 0
            }
            write(batch)
            writeCount++
        }

        groups.forEach { group ->
            val members = (group.get("memberUids") as? List<*>)
                ?.filterIsInstance<String>() ?: emptyList()
            if (uid !in members) return@forEach

            val remainingMembers = members.filterNot { it == uid }
            val groupRef = db.collection(GROUPS_COLLECTION).document(group.id)
            if (group.getString("ownerUid") == uid) {
                if (remainingMembers.isEmpty()) {
                    queueWrite { it.delete(groupRef) }
                } else {
                    queueWrite {
                        it.update(
                            groupRef,
                            mapOf(
                                "memberUids" to FieldValue.arrayRemove(uid),
                                "memberNicknames.$uid" to FieldValue.delete(),
                                "ownerUid" to remainingMembers.first()
                            )
                        )
                    }
                }
            } else {
                queueWrite {
                    it.update(
                        groupRef,
                        mapOf(
                            "memberUids" to FieldValue.arrayRemove(uid),
                            "memberNicknames.$uid" to FieldValue.delete()
                        )
                    )
                }
            }
        }

        if (nicknameClaimRef != null) {
            queueWrite { it.delete(nicknameClaimRef) }
        }

        val userRef = db.collection(USERS_COLLECTION).document(uid)
        userRef.get()
            .addOnSuccessListener { profile ->
                if (profile.exists()) queueWrite { it.delete(userRef) }
                if (writeCount > 0) batches.add(batch)
                commitDeletionBatches(batches, 0, user)
            }
            .addOnFailureListener { error ->
                deleteAccountButton.isEnabled = true
                showFirestoreError(error)
            }
    }

    private fun commitDeletionBatches(
        batches: List<WriteBatch>,
        index: Int,
        user: FirebaseUser
    ) {
        if (index >= batches.size) {
            deleteAuthUser(user)
            return
        }
        batches[index].commit()
            .addOnSuccessListener { commitDeletionBatches(batches, index + 1, user) }
            .addOnFailureListener { error ->
                deleteAccountButton.isEnabled = true
                showFirestoreError(error)
            }
    }

    private fun deleteAuthUser(user: FirebaseUser) {
        user.delete()
            .addOnSuccessListener {
                auth.signOut()
                getSharedPreferences(LoginActivity.AUTH_PREFERENCES, MODE_PRIVATE)
                    .edit().putBoolean(LoginActivity.AUTO_LOGIN_KEY, false).apply()
                showMessage("회원 탈퇴가 완료되었습니다.")
                openLogin()
            }
            .addOnFailureListener {
                deleteAccountButton.isEnabled = true
                showMessage("Firestore 정보는 삭제했지만 계정 삭제에 실패했습니다. 다시 시도해 주세요.")
            }
    }

    /** 모은 엽서(장수 합) · 방문한 장소(곳 수) · 보낸 엽서 */
    private fun loadStats() {
        com.jupjup.app.postcard.OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener(this) { owned ->
                setStat(R.id.profileStatCollected, R.id.profileStatCollectedValue, owned.sumOf { it.count }, "모은 엽서")
                setStat(R.id.profileStatPlaces, R.id.profileStatPlacesValue, owned.size, "방문한 장소")
            }
        com.jupjup.app.postcard.PostcardRepository.instance.loadSent { result ->
            if (isDestroyed) return@loadSent
            result.onSuccess { setStat(R.id.profileStatSent, R.id.profileStatSentValue, it.size, "보낸 엽서") }
        }
    }

    private fun setStat(containerId: Int, valueId: Int, value: Int, label: String) {
        findViewById<TextView>(valueId).text = value.toString()
        findViewById<View>(containerId).contentDescription = "$label ${value}"
    }

    private fun openLegalDocument(type: String) {
        startActivity(
            Intent(this, LegalDocumentActivity::class.java)
                .putExtra(LegalDocumentActivity.EXTRA_DOCUMENT_TYPE, type)
        )
    }

    private fun showFirestoreError(error: Exception) {
        val message = if (error is FirebaseFirestoreException &&
            error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        ) {
            "Firestore 규칙이 삭제 또는 동의 설정 변경을 거부했습니다. 최신 규칙을 게시해 주세요."
        } else {
            error.message ?: "요청을 완료하지 못했습니다. 네트워크를 확인해 주세요."
        }
        showMessage(message)
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun openLogin() {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    companion object {
        private const val USERS_COLLECTION = "users"
        private const val GROUPS_COLLECTION = "groups"
        private const val NICKNAME_CLAIMS_COLLECTION = "nicknameClaims"
        private const val CONSENT_VERSION = "1.0.0"
        private const val MAX_BATCH_WRITES = 400
        private const val MIN_PASSWORD_LENGTH = 8
        private const val KEY_KAKAO_LINK_IN_FLIGHT = "kakao_link_in_flight"
    }
}
