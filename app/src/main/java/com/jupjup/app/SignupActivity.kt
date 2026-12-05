package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Patterns
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException

class SignupActivity : AppCompatActivity() {
    private lateinit var auth: FirebaseAuth
    private val db by lazy { FirebaseFirestore.getInstance() }
    private var checkedNickname: String? = null
    private var waitingForEmailVerification = false
    private var pendingEmail: String? = null
    private var emailSendInFlight = false
    private var verificationCheckInFlight = false
    private var isKakaoProfileSetup = false
    private var kakaoSignupInFlight = false
    private var autoLoginAfterKakao = true

    private lateinit var nicknameInput: EditText
    private lateinit var checkNicknameButton: Button
    private lateinit var nicknameStatus: TextView
    private lateinit var emailInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var confirmPasswordInput: EditText
    private lateinit var signupButton: Button
    private lateinit var privacyConsentCheckBox: CheckBox
    private lateinit var locationConsentCheckBox: CheckBox
    private lateinit var termsConsentCheckBox: CheckBox
    private lateinit var age14CheckBox: CheckBox
    private lateinit var privacyDetailsButton: Button
    private lateinit var termsDetailsButton: Button
    private lateinit var emailVerificationStatus: TextView
    private lateinit var checkEmailVerificationButton: Button
    private lateinit var resendVerificationEmailButton: Button
    private lateinit var kakaoSignupButton: Button
    private lateinit var signupDescription: TextView
    private lateinit var passwordRequirement: TextView
    private lateinit var signupEmailDivider: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        auth = FirebaseAuth.getInstance()
        setContentView(R.layout.activity_signup)

        nicknameInput = findViewById(R.id.signupNicknameEditText)
        checkNicknameButton = findViewById(R.id.checkNicknameButton)
        nicknameStatus = findViewById(R.id.nicknameStatusTextView)
        emailInput = findViewById(R.id.signupEmailEditText)
        passwordInput = findViewById(R.id.signupPasswordEditText)
        confirmPasswordInput = findViewById(R.id.signupConfirmPasswordEditText)
        signupButton = findViewById(R.id.signupButton)
        privacyConsentCheckBox = findViewById(R.id.privacyConsentCheckBox)
        locationConsentCheckBox = findViewById(R.id.locationConsentCheckBox)
        termsConsentCheckBox = findViewById(R.id.termsConsentCheckBox)
        age14CheckBox = findViewById(R.id.age14CheckBox)
        privacyDetailsButton = findViewById(R.id.privacyDetailsButton)
        termsDetailsButton = findViewById(R.id.termsDetailsButton)
        emailVerificationStatus = findViewById(R.id.emailVerificationStatusTextView)
        checkEmailVerificationButton = findViewById(R.id.checkEmailVerificationButton)
        resendVerificationEmailButton = findViewById(R.id.resendVerificationEmailButton)

        isKakaoProfileSetup = savedInstanceState?.getBoolean(KEY_KAKAO_PROFILE_SETUP)
            ?: intent.getBooleanExtra(EXTRA_KAKAO_PROFILE_SETUP, false)
        kakaoSignupInFlight = savedInstanceState?.getBoolean(KEY_KAKAO_SIGNUP_IN_FLIGHT) ?: false
        autoLoginAfterKakao = savedInstanceState?.getBoolean(KEY_KAKAO_AUTO_LOGIN)
            ?: intent.getBooleanExtra(EXTRA_KAKAO_AUTO_LOGIN, true)
        waitingForEmailVerification = savedInstanceState?.getBoolean(KEY_WAITING_FOR_VERIFICATION) ?: false
        pendingEmail = savedInstanceState?.getString(KEY_PENDING_EMAIL)
        kakaoSignupButton = findViewById(R.id.signupKakaoButton)
        signupDescription = findViewById(R.id.signupDescriptionTextView)
        passwordRequirement = findViewById(R.id.signupPasswordRequirementTextView)
        signupEmailDivider = findViewById(R.id.signupEmailDivider)
        // 이메일·비밀번호 칸에 한글을 치면 아래에 안내
        listOf(
            emailInput to R.id.signupEmailGuideTextView,
            passwordInput to R.id.signupPasswordGuideTextView,
            confirmPasswordInput to R.id.signupConfirmPasswordGuideTextView,
        ).forEach { (input, guideId) ->
            val guide = findViewById<TextView>(guideId)
            guide.text = EnglishOnlyInput.GUIDE
            EnglishOnlyInput.attach(input) { show ->
                guide.visibility = if (show) View.VISIBLE else View.GONE
            }
        }

        if (waitingForEmailVerification) {
            showEmailVerificationStage()
        } else if (isKakaoProfileSetup) {
            showKakaoProfileSetup()
        } else if (kakaoSignupInFlight) {
            val pendingResult = auth.pendingAuthResult
            if (pendingResult != null) {
                completeKakaoSignup(pendingResult)
            } else {
                kakaoSignupInFlight = false
            }
        }

        nicknameInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                checkedNickname = null
                nicknameStatus.text = ""
                checkNicknameButton.text = "중복 확인"
                checkNicknameButton.isEnabled = !s.isNullOrBlank()
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })

        checkNicknameButton.setOnClickListener { checkNickname() }
        signupButton.setOnClickListener { submitSignup() }
        kakaoSignupButton.setOnClickListener { startKakaoSignup() }
        privacyDetailsButton.setOnClickListener {
            openLegalDocument(LegalDocumentActivity.TYPE_PRIVACY)
        }
        termsDetailsButton.setOnClickListener {
            openLegalDocument(LegalDocumentActivity.TYPE_TERMS)
        }
        checkEmailVerificationButton.setOnClickListener { checkEmailVerification(showPendingMessage = true) }
        resendVerificationEmailButton.setOnClickListener { resendVerificationEmail() }

        findViewById<TextView>(R.id.goToLoginTextView).setOnClickListener {
            if (isKakaoProfileSetup) {
                auth.signOut()
                getSharedPreferences(LoginActivity.AUTH_PREFERENCES, MODE_PRIVATE)
                    .edit().putBoolean(LoginActivity.AUTO_LOGIN_KEY, false).apply()
            }
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        if (waitingForEmailVerification) {
            checkEmailVerification(showPendingMessage = false)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(KEY_WAITING_FOR_VERIFICATION, waitingForEmailVerification)
        outState.putString(KEY_PENDING_EMAIL, pendingEmail)
        outState.putBoolean(KEY_KAKAO_PROFILE_SETUP, isKakaoProfileSetup)
        outState.putBoolean(KEY_KAKAO_SIGNUP_IN_FLIGHT, kakaoSignupInFlight)
        outState.putBoolean(KEY_KAKAO_AUTO_LOGIN, autoLoginAfterKakao)
        super.onSaveInstanceState(outState)
    }

    private fun startKakaoSignup() {
        if (!privacyConsentCheckBox.isChecked) {
            showMessage("개인정보 수집·이용 동의가 필요합니다.")
            return
        }
        if (!termsConsentCheckBox.isChecked) {
            showMessage("이용약관 동의가 필요합니다.")
            return
        }
        if (!age14CheckBox.isChecked) {
            showMessage("만 14세 이상만 가입할 수 있습니다.")
            return
        }

        autoLoginAfterKakao = true
        getSharedPreferences(LoginActivity.AUTH_PREFERENCES, MODE_PRIVATE)
            .edit().putBoolean(LoginActivity.AUTO_LOGIN_KEY, false).apply()
        kakaoSignupInFlight = true
        kakaoSignupButton.isEnabled = false
        val task = auth.pendingAuthResult
            ?: auth.startActivityForSignInWithProvider(this, KakaoAuthConfig.buildProvider())
        completeKakaoSignup(task)
    }

    private fun completeKakaoSignup(task: Task<AuthResult>) {
        task.addOnSuccessListener { result ->
            kakaoSignupInFlight = false
            val user = result.user
            if (user == null || user.email.isNullOrBlank()) {
                auth.signOut()
                kakaoSignupButton.isEnabled = true
                showMessage("카카오 계정에서 이메일 제공에 동의해야 가입할 수 있습니다.")
                return@addOnSuccessListener
            }

            db.collection(USERS_COLLECTION).document(user.uid).get()
                .addOnSuccessListener { profile ->
                    if (profile.exists()) {
                        getSharedPreferences(LoginActivity.AUTH_PREFERENCES, MODE_PRIVATE)
                            .edit().putBoolean(LoginActivity.AUTO_LOGIN_KEY, autoLoginAfterKakao).apply()
                        openMain()
                    } else {
                        isKakaoProfileSetup = true
                        showKakaoProfileSetup()
                    }
                }
                .addOnFailureListener {
                    kakaoSignupButton.isEnabled = true
                    showMessage("계정 정보를 확인하지 못했습니다. 네트워크를 확인해 주세요.")
                }
        }.addOnFailureListener { error ->
            kakaoSignupInFlight = false
            kakaoSignupButton.isEnabled = true
            if (isKakaoAccountCollision(error)) {
                showMessage("이미 이메일 계정이 있습니다. 해당 계정으로 로그인한 뒤 카카오를 연결해 주세요.")
            } else {
                showMessage("카카오 가입에 실패했습니다. Firebase OIDC 설정을 확인해 주세요.")
            }
        }
    }

    private fun showKakaoProfileSetup() {
        val user = auth.currentUser
        val email = user?.email?.trim().orEmpty()
        if (user == null || email.isBlank()) {
            auth.signOut()
            getSharedPreferences(LoginActivity.AUTH_PREFERENCES, MODE_PRIVATE)
                .edit().putBoolean(LoginActivity.AUTO_LOGIN_KEY, false).apply()
            showMessage("카카오 계정에서 이메일 제공에 동의해야 가입할 수 있습니다.")
            openLogin()
            return
        }

        signupDescription.text = "카카오 인증이 완료됐어요. 닉네임과 가입 동의를 마쳐 주세요."
        emailInput.setText(email)
        emailInput.isEnabled = false
        emailInput.alpha = 0.7f
        passwordInput.visibility = View.GONE
        confirmPasswordInput.visibility = View.GONE
        passwordRequirement.visibility = View.GONE
        kakaoSignupButton.visibility = View.GONE
        signupEmailDivider.visibility = View.GONE
        signupButton.text = "가입 완료"
    }

    private fun isKakaoAccountCollision(error: Exception): Boolean {
        if (error is FirebaseAuthUserCollisionException) return true
        val errorCode = (error as? FirebaseAuthException)?.errorCode ?: return false
        return errorCode == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ||
            errorCode == "ERROR_EMAIL_ALREADY_IN_USE" ||
            errorCode == "ERROR_CREDENTIAL_ALREADY_IN_USE"
    }

    private fun checkNickname() {
        val nickname = nicknameInput.text.toString().trim()
        if (nickname.isEmpty()) {
            nicknameInput.error = "닉네임을 입력해 주세요."
            return
        }

        val nicknameKey = normalizeNickname(nickname)
        checkNicknameButton.isEnabled = false
        db.collection(NICKNAME_CLAIMS_COLLECTION).document(nicknameKey).get()
            .addOnSuccessListener { document ->
                checkNicknameButton.isEnabled = true
                if (document.exists()) {
                    checkedNickname = null
                    nicknameStatus.text = "이미 사용 중인 닉네임입니다."
                    checkNicknameButton.text = "중복 확인"
                } else {
                    checkedNickname = nicknameKey
                    nicknameStatus.text = "사용할 수 있는 닉네임입니다."
                    checkNicknameButton.text = "확인 완료"
                    checkNicknameButton.isEnabled = false
                }
            }
            .addOnFailureListener { error ->
                checkNicknameButton.isEnabled = true
                nicknameStatus.text = "닉네임 확인에 실패했습니다. Firestore 규칙을 확인해 주세요."
                showFirestoreError(error)
            }
    }

    private fun submitSignup() {
        val kakaoUser = if (isKakaoProfileSetup) auth.currentUser else null
        val nickname = nicknameInput.text.toString().trim()
        val nicknameKey = normalizeNickname(nickname)
        val email = kakaoUser?.email?.trim() ?: emailInput.text.toString().trim()
        val password = passwordInput.text.toString()
        val confirmPassword = confirmPasswordInput.text.toString()
        val locationConsent = locationConsentCheckBox.isChecked

        if (nickname.isEmpty()) {
            nicknameInput.error = "닉네임을 입력해 주세요."
            return
        }
        if (checkedNickname != nicknameKey) {
            nicknameInput.error = "닉네임 중복 확인을 해 주세요."
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailInput.error = "올바른 이메일 형식으로 입력해 주세요."
            return
        }
        if (!isKakaoProfileSetup) {
            if (password.length < MIN_PASSWORD_LENGTH ||
                password.none { !it.isLetterOrDigit() && !it.isWhitespace() }
            ) {
                passwordInput.error = "비밀번호는 8자 이상이며 특수문자를 1개 이상 포함해야 합니다."
                return
            }
            if (password != confirmPassword) {
                confirmPasswordInput.error = "비밀번호가 일치하지 않습니다."
                return
            }
        } else if (kakaoUser == null) {
            showMessage("카카오 인증이 만료되었습니다. 다시 로그인해 주세요.")
            openLogin()
            return
        }
        if (!privacyConsentCheckBox.isChecked) {
            showMessage("개인정보 수집·이용 동의가 필요합니다.")
            return
        }
        if (!termsConsentCheckBox.isChecked) {
            showMessage("이용약관 동의가 필요합니다.")
            return
        }
        if (!age14CheckBox.isChecked) {
            showMessage("만 14세 이상만 가입할 수 있습니다.")
            return
        }

        val existingUser = auth.currentUser
        if (existingUser != null) {
            saveUserProfile(
                user = existingUser,
                email = email,
                nickname = nickname,
                nicknameKey = nicknameKey,
                locationConsent = locationConsent,
                requireEmailVerification = !isKakaoProfileSetup,
                autoLoginAfterSave = autoLoginAfterKakao
            )
            return
        }

        signupButton.isEnabled = false
        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener { task ->
                val user = if (task.isSuccessful) task.result?.user else null
                if (user == null) {
                    signupButton.isEnabled = true
                    val error = task.exception
                    showMessage(
                        if (error != null && isKakaoAccountCollision(error)) {
                            "이 이메일은 다른 줍줍 계정에 연결되어 있습니다. 기존 로그인 방법으로 들어간 뒤 내 정보에서 연결해 주세요."
                        } else {
                            "회원가입에 실패했습니다. 이메일이 이미 등록되었거나 Firebase 설정을 확인해 주세요."
                        }
                    )
                    return@addOnCompleteListener
                }

                saveUserProfile(
                    user,
                    email,
                    nickname,
                    nicknameKey,
                    locationConsent,
                    deleteAccountOnNicknameConflict = true,
                    autoLoginAfterSave = false
                )
            }
    }

    private fun saveUserProfile(
        user: FirebaseUser,
        email: String,
        nickname: String,
        nicknameKey: String,
        locationConsent: Boolean,
        deleteAccountOnNicknameConflict: Boolean = false,
        requireEmailVerification: Boolean = true,
        autoLoginAfterSave: Boolean = false
    ) {
        signupButton.isEnabled = false
        val claimRef = db.collection(NICKNAME_CLAIMS_COLLECTION).document(nicknameKey)
        val userRef = db.collection(USERS_COLLECTION).document(user.uid)
        val userData = hashMapOf<String, Any>(
            "uid" to user.uid,
            "email" to email,
            "nickname" to nickname,
            "nicknameClaimKey" to nicknameKey,
            "createdAt" to FieldValue.serverTimestamp(),
            "personalDataConsent" to true,
            "privacyPolicyVersion" to PRIVACY_POLICY_VERSION,
            "privacyConsentAt" to FieldValue.serverTimestamp(),
            "termsConsent" to true,
            "termsVersion" to TERMS_VERSION,
            "termsConsentAt" to FieldValue.serverTimestamp(),
            "ageOver14Confirmed" to true,
            "locationConsent" to locationConsent,
            "locationConsentVersion" to LOCATION_CONSENT_VERSION,
            "locationConsentUpdatedAt" to FieldValue.serverTimestamp()
        )

        val consentData = userData.filterKeys {
            it !in setOf("uid", "email", "createdAt")
        }
        db.runTransaction { transaction ->
            val existingClaim = transaction.get(claimRef)
            val existingProfile = transaction.get(userRef)
            val oldClaimOwner = existingClaim.getString("uid")
            val savedNicknameKey = existingProfile.getString("nicknameClaimKey")
                ?: existingProfile.getString("nickname")?.let(::normalizeNickname)

            if (oldClaimOwner != null && oldClaimOwner != user.uid) {
                throw NicknameTakenException()
            }
            if (existingClaim.exists() && !existingProfile.exists()) {
                throw NicknameTakenException()
            }
            if (existingProfile.exists()) {
                if (existingProfile.getString("uid") != user.uid) {
                    throw NicknameTakenException()
                }
                if (savedNicknameKey != nicknameKey) {
                    throw IllegalStateException("이미 저장된 계정 정보가 있습니다. 기존 계정으로 로그인해 주세요.")
                }
            }

            // The claim document is empty; the private UID-to-key mapping stays in users/{uid}.
            transaction.set(claimRef, emptyMap<String, Any>())
            if (existingProfile.exists()) {
                transaction.update(userRef, consentData)
            } else {
                transaction.set(userRef, userData)
            }
            null
        }.addOnSuccessListener {
            if (requireEmailVerification) {
                pendingEmail = email
                waitingForEmailVerification = true
                showEmailVerificationStage()
                sendVerificationEmail(user)
            } else {
                waitingForEmailVerification = false
                getSharedPreferences(LoginActivity.AUTH_PREFERENCES, MODE_PRIVATE)
                    .edit().putBoolean(LoginActivity.AUTO_LOGIN_KEY, autoLoginAfterSave).apply()
                openMain()
            }
        }.addOnFailureListener { error ->
            if (error is NicknameTakenException && deleteAccountOnNicknameConflict) {
                user.delete().addOnCompleteListener {
                    auth.signOut()
                    signupButton.isEnabled = true
                    showMessage("이미 사용 중인 닉네임입니다. 다른 닉네임을 선택해 주세요.")
                }
            } else {
                signupButton.isEnabled = true
                showFirestoreError(error)
            }
        }
    }

    private fun showEmailVerificationStage() {
        kakaoSignupButton.visibility = View.GONE
        signupEmailDivider.visibility = View.GONE
        nicknameInput.visibility = View.GONE
        checkNicknameButton.visibility = View.GONE
        nicknameStatus.visibility = View.GONE
        emailInput.visibility = View.GONE
        passwordInput.visibility = View.GONE
        confirmPasswordInput.visibility = View.GONE
        passwordRequirement.visibility = View.GONE
        privacyConsentCheckBox.visibility = View.GONE
        locationConsentCheckBox.visibility = View.GONE
        termsConsentCheckBox.visibility = View.GONE
        age14CheckBox.visibility = View.GONE
        privacyDetailsButton.visibility = View.GONE
        termsDetailsButton.visibility = View.GONE
        signupButton.visibility = View.GONE
        emailVerificationStatus.visibility = View.VISIBLE
        checkEmailVerificationButton.visibility = View.VISIBLE
        resendVerificationEmailButton.visibility = View.VISIBLE
        emailVerificationStatus.text =
            "${pendingEmail.orEmpty()} 주소로 인증 링크를 보냈습니다.\n메일 링크를 누른 뒤 앱으로 돌아오세요."
    }

    private fun sendVerificationEmail(user: FirebaseUser) {
        if (emailSendInFlight) return
        emailSendInFlight = true
        setEmailActionsEnabled(false)
        user.sendEmailVerification().addOnCompleteListener { task ->
            emailSendInFlight = false
            setEmailActionsEnabled(true)
            emailVerificationStatus.text = if (task.isSuccessful) {
                "인증 링크를 보냈습니다. 링크를 누른 뒤 ‘인증 완료 확인’을 눌러 주세요."
            } else {
                "인증 메일을 보내지 못했습니다. 네트워크를 확인한 뒤 다시 보내 주세요."
            }
        }
    }

    private fun resendVerificationEmail() {
        val user = auth.currentUser
        if (user == null) {
            showMessage("인증할 계정을 찾을 수 없습니다. 다시 가입해 주세요.")
            return
        }
        sendVerificationEmail(user)
    }

    private fun checkEmailVerification(showPendingMessage: Boolean) {
        if (!waitingForEmailVerification || verificationCheckInFlight) return
        val user = auth.currentUser
        if (user == null) {
            emailVerificationStatus.text = "인증 계정 상태를 확인할 수 없습니다. 다시 로그인해 주세요."
            return
        }

        verificationCheckInFlight = true
        checkEmailVerificationButton.isEnabled = false
        user.reload().addOnCompleteListener { task ->
            verificationCheckInFlight = false
            checkEmailVerificationButton.isEnabled = true
            if (!task.isSuccessful) {
                emailVerificationStatus.text = "인증 상태를 확인하지 못했습니다. 네트워크를 확인해 주세요."
                return@addOnCompleteListener
            }

            if (user.isEmailVerified) {
                waitingForEmailVerification = false
                auth.signOut()
                showMessage("이메일 인증이 완료되었습니다. 로그인해 주세요.")
                openLogin()
            } else if (showPendingMessage) {
                emailVerificationStatus.text =
                    "아직 인증되지 않았습니다. 메일 링크를 누른 뒤 다시 확인해 주세요."
            }
        }
    }

    private fun setEmailActionsEnabled(enabled: Boolean) {
        checkEmailVerificationButton.isEnabled = enabled
        resendVerificationEmailButton.isEnabled = enabled
    }

    private fun openLegalDocument(type: String) {
        startActivity(
            Intent(this, LegalDocumentActivity::class.java)
                .putExtra(LegalDocumentActivity.EXTRA_DOCUMENT_TYPE, type)
        )
    }

    private fun normalizeNickname(nickname: String): String = nickname.trim().lowercase()

    private fun showFirestoreError(error: Exception) {
        val message = if (error is FirebaseFirestoreException &&
            error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        ) {
            "Firestore 규칙이 닉네임 또는 사용자 정보 저장을 거부했습니다. 규칙을 확인해 주세요."
        } else {
            error.message ?: "요청에 실패했습니다. 네트워크와 Firebase 설정을 확인해 주세요."
        }
        showMessage(message)
    }

    private fun showMessage(message: String) {
        JupToast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun openLogin() {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    private class NicknameTakenException : Exception("이미 사용 중인 닉네임입니다.")

    companion object {
        const val EXTRA_KAKAO_PROFILE_SETUP = "kakao_profile_setup"
        const val EXTRA_KAKAO_AUTO_LOGIN = "kakao_auto_login"
        private const val USERS_COLLECTION = "users"
        private const val NICKNAME_CLAIMS_COLLECTION = "nicknameClaims"
        private const val MIN_PASSWORD_LENGTH = 8
        private const val PRIVACY_POLICY_VERSION = "2026-11-29"
        private const val TERMS_VERSION = "2026-11-29"
        private const val LOCATION_CONSENT_VERSION = "2026-11-29"
        private const val KEY_WAITING_FOR_VERIFICATION = "waitingForEmailVerification"
        private const val KEY_PENDING_EMAIL = "pendingVerificationEmail"
        private const val KEY_KAKAO_PROFILE_SETUP = "kakao_profile_setup_state"
        private const val KEY_KAKAO_SIGNUP_IN_FLIGHT = "kakao_signup_in_flight"
        private const val KEY_KAKAO_AUTO_LOGIN = "kakao_auto_login_state"
    }
}
