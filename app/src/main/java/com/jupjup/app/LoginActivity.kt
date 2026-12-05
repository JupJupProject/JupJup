package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.gms.tasks.Task
import com.google.android.material.textfield.TextInputLayout
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LoginActivity : AppCompatActivity() {
    private lateinit var auth: FirebaseAuth
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val authPreferences by lazy {
        getSharedPreferences(AUTH_PREFERENCES, MODE_PRIVATE)
    }
    private lateinit var startPanel: View
    private lateinit var emailPanel: View

    // 이메일 로그인 화면에서 뒤로 가기 → 시작 화면
    private val backToStart = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = showStartPanel()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        auth = FirebaseAuth.getInstance()
        setContentView(R.layout.activity_login)
        // 시스템 바·키보드 높이만큼 여백(targetSdk 35+는 화면이 바 아래까지 그려진다)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.loginRoot)) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            insets
        }

        val emailInput = findViewById<EditText>(R.id.loginEmailEditText)
        val passwordInput = findViewById<EditText>(R.id.loginPasswordEditText)
        // 한글을 치면 칸 아래에 안내
        val emailLayout = findViewById<TextInputLayout>(R.id.loginEmailInputLayout)
        val passwordLayout = findViewById<TextInputLayout>(R.id.loginPasswordInputLayout)
        EnglishOnlyInput.attach(emailInput) { show ->
            emailLayout.helperText = if (show) EnglishOnlyInput.GUIDE else null
        }
        EnglishOnlyInput.attach(passwordInput) { show ->
            passwordLayout.helperText = if (show) EnglishOnlyInput.GUIDE else null
        }
        val loginButton = findViewById<Button>(R.id.loginButton)
        val kakaoLoginButton = findViewById<Button>(R.id.loginKakaoButton)
        val autoLoginCheckBox = findViewById<CheckBox>(R.id.autoLoginCheckBox)
        autoLoginCheckBox.isChecked = authPreferences.getBoolean(AUTO_LOGIN_KEY, false)

        startPanel = findViewById(R.id.loginStartPanel)
        emailPanel = findViewById(R.id.loginEmailPanel)
        onBackPressedDispatcher.addCallback(this, backToStart)
        if (savedInstanceState?.getBoolean(STATE_EMAIL_PANEL) == true) showEmailPanel()
        findViewById<TextView>(R.id.startPostmarkDate).text =
            SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).format(Date())
        findViewById<View>(R.id.startEmailLoginButton).setOnClickListener { showEmailPanel() }
        findViewById<View>(R.id.loginBackButton).setOnClickListener { showStartPanel() }
        findViewById<View>(R.id.goToSignupFromStart).setOnClickListener { openSignup() }
        findViewById<View>(R.id.forgotPasswordTextView).setOnClickListener {
            sendPasswordReset(emailInput)
        }

        val pendingKakaoResult = auth.pendingAuthResult
        if (pendingKakaoResult != null) {
            kakaoLoginButton.isEnabled = false
            completeKakaoSignIn(pendingKakaoResult, autoLoginCheckBox.isChecked, kakaoLoginButton)
        } else {
            val cachedUser = auth.currentUser
            if (cachedUser != null) {
                if (!autoLoginCheckBox.isChecked) {
                    auth.signOut()
                } else {
                    loginButton.isEnabled = false
                    cachedUser.reload().addOnCompleteListener { task ->
                        if (task.isSuccessful && isEmailVerifiedLoginAllowed(cachedUser)) {
                            openMain()
                        } else {
                            auth.signOut()
                            loginButton.isEnabled = true
                            if (!task.isSuccessful) {
                                autoLoginCheckBox.isChecked = false
                                authPreferences.edit().putBoolean(AUTO_LOGIN_KEY, false).apply()
                                showMessage("저장된 로그인 정보가 만료되었습니다. 다시 로그인해 주세요.")
                            }
                        }
                    }
                }
            }
        }

        loginButton.setOnClickListener {
            val email = emailInput.text.toString().trim()
            val password = passwordInput.text.toString()

            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                emailInput.error = "올바른 이메일을 입력해 주세요."
                return@setOnClickListener
            }
            if (password.isEmpty()) {
                passwordInput.error = "비밀번호를 입력해 주세요."
                return@setOnClickListener
            }

            loginButton.isEnabled = false
            auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener { result ->
                    val user = result.user
                    if (user == null) {
                        auth.signOut()
                        loginButton.isEnabled = true
                        showMessage("로그인 정보를 확인할 수 없습니다.")
                        return@addOnSuccessListener
                    }

                    user.reload().addOnCompleteListener reloadListener@ { reloadTask ->
                        if (!reloadTask.isSuccessful) {
                            auth.signOut()
                            loginButton.isEnabled = true
                            showMessage("이메일 인증 상태를 확인하지 못했습니다. 네트워크를 확인해 주세요.")
                            return@reloadListener
                        }

                        if (user.isEmailVerified) {
                            authPreferences.edit()
                                .putBoolean(AUTO_LOGIN_KEY, autoLoginCheckBox.isChecked)
                                .apply()
                            openMain()
                        } else {
                            user.sendEmailVerification()
                                .addOnCompleteListener verificationListener@ { verificationTask ->
                                    auth.signOut()
                                    loginButton.isEnabled = true
                                    val message = if (verificationTask.isSuccessful) {
                                        "이메일 인증 링크를 보냈습니다. 메일에서 인증한 뒤 다시 로그인해 주세요."
                                    } else {
                                        "이메일 인증이 필요합니다. 인증 메일 전송에 실패했으니 다시 시도해 주세요."
                                    }
                                    showMessage(message)
                                }
                        }
                    }
                }
                .addOnFailureListener {
                    loginButton.isEnabled = true
                    showMessage(
                        "로그인에 실패했습니다. 이메일과 비밀번호를 확인해 주세요. " +
                            "카카오 계정은 카카오 로그인 버튼을 사용해 주세요."
                    )
                }
        }

        kakaoLoginButton.setOnClickListener {
            kakaoLoginButton.isEnabled = false
            val task = auth.startActivityForSignInWithProvider(this, KakaoAuthConfig.buildProvider())
            completeKakaoSignIn(task, autoLoginCheckBox.isChecked, kakaoLoginButton)
        }

        findViewById<View>(R.id.goToSignupTextView).setOnClickListener { openSignup() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_EMAIL_PANEL, emailPanel.visibility == View.VISIBLE)
    }

    private fun showEmailPanel() {
        startPanel.visibility = View.GONE
        emailPanel.visibility = View.VISIBLE
        backToStart.isEnabled = true
    }

    private fun showStartPanel() {
        emailPanel.visibility = View.GONE
        startPanel.visibility = View.VISIBLE
        backToStart.isEnabled = false
    }

    private fun openSignup() {
        startActivity(Intent(this, SignupActivity::class.java))
        finish()
    }

    private fun sendPasswordReset(emailInput: EditText) {
        val email = emailInput.text.toString().trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailInput.error = "비밀번호를 바꿀 이메일을 먼저 입력해 주세요."
            emailInput.requestFocus()
            return
        }
        auth.sendPasswordResetEmail(email)
            .addOnSuccessListener { showMessage("비밀번호 재설정 메일을 보냈습니다. 메일함을 확인해 주세요.") }
            .addOnFailureListener { showMessage("메일을 보내지 못했습니다. 이메일 주소를 확인해 주세요.") }
    }

    private fun completeKakaoSignIn(
        task: Task<AuthResult>,
        autoLogin: Boolean,
        kakaoLoginButton: Button
    ) {
        task.addOnSuccessListener { result ->
            val user = result.user
            if (user == null) {
                auth.signOut()
                kakaoLoginButton.isEnabled = true
                showMessage("카카오 로그인 사용자를 확인할 수 없습니다.")
                return@addOnSuccessListener
            }
            if (user.email.isNullOrBlank()) {
                auth.signOut()
                kakaoLoginButton.isEnabled = true
                showMessage("카카오 계정에서 이메일 제공에 동의해야 가입할 수 있습니다.")
                return@addOnSuccessListener
            }

            db.collection(USERS_COLLECTION).document(user.uid).get()
                .addOnSuccessListener { profile ->
                    if (profile.exists()) {
                        authPreferences.edit().putBoolean(AUTO_LOGIN_KEY, autoLogin).apply()
                        openMain()
                    } else {
                        // 프로필 작성 전에 앱을 닫아도 미완성 Firebase 계정이 자동으로 열리지 않도록 합니다.
                        authPreferences.edit().putBoolean(AUTO_LOGIN_KEY, false).apply()
                        startActivity(
                            Intent(this, SignupActivity::class.java)
                                .putExtra(SignupActivity.EXTRA_KAKAO_PROFILE_SETUP, true)
                                .putExtra(SignupActivity.EXTRA_KAKAO_AUTO_LOGIN, autoLogin)
                        )
                        finish()
                    }
                }
                .addOnFailureListener {
                    auth.signOut()
                    authPreferences.edit().putBoolean(AUTO_LOGIN_KEY, false).apply()
                    kakaoLoginButton.isEnabled = true
                    showMessage("계정 정보를 확인하지 못했습니다. 네트워크를 확인해 주세요.")
                }
        }.addOnFailureListener { error ->
            kakaoLoginButton.isEnabled = true
            if (isKakaoAccountCollision(error)) {
                showMessage("이미 이메일 계정이 있습니다. 이메일로 로그인한 뒤 내 정보에서 카카오를 연결해 주세요.")
            } else {
                showMessage("카카오 로그인에 실패했습니다. Firebase OIDC 설정을 확인해 주세요.")
            }
        }
    }

    private fun isKakaoAccountCollision(error: Exception): Boolean {
        if (error is FirebaseAuthUserCollisionException) return true
        val errorCode = (error as? FirebaseAuthException)?.errorCode ?: return false
        return errorCode == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ||
            errorCode == "ERROR_EMAIL_ALREADY_IN_USE" ||
            errorCode == "ERROR_CREDENTIAL_ALREADY_IN_USE"
    }

    private fun isEmailVerifiedLoginAllowed(user: com.google.firebase.auth.FirebaseUser): Boolean =
        user.isEmailVerified || user.providerData.any {
            it.providerId == KakaoAuthConfig.PROVIDER_ID
        }

    private fun showMessage(message: String) {
        JupToast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    companion object {
        const val AUTH_PREFERENCES = "auth_preferences"
        const val AUTO_LOGIN_KEY = "auto_login"
        private const val USERS_COLLECTION = "users"
        private const val STATE_EMAIL_PANEL = "email_panel"
    }
}
