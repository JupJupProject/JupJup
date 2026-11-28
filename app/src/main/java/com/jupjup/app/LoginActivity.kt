package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class LoginActivity : AppCompatActivity() {
    private lateinit var auth: FirebaseAuth
    private val authPreferences by lazy {
        getSharedPreferences(AUTH_PREFERENCES, MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        auth = FirebaseAuth.getInstance()
        setContentView(R.layout.activity_login)

        val emailInput = findViewById<EditText>(R.id.loginEmailEditText)
        val passwordInput = findViewById<EditText>(R.id.loginPasswordEditText)
        val loginButton = findViewById<Button>(R.id.loginButton)
        val autoLoginCheckBox = findViewById<CheckBox>(R.id.autoLoginCheckBox)
        autoLoginCheckBox.isChecked = authPreferences.getBoolean(AUTO_LOGIN_KEY, false)

        val cachedUser = auth.currentUser
        if (cachedUser != null) {
            if (!autoLoginCheckBox.isChecked) {
                auth.signOut()
            } else {
                loginButton.isEnabled = false
                cachedUser.reload().addOnCompleteListener { task ->
                    if (task.isSuccessful && cachedUser.isEmailVerified) {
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
                    showMessage("로그인에 실패했습니다. 이메일과 비밀번호를 확인해 주세요.")
                }
        }

        findViewById<TextView>(R.id.goToSignupTextView).setOnClickListener {
            startActivity(Intent(this, SignupActivity::class.java))
            finish()
        }
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    companion object {
        const val AUTH_PREFERENCES = "auth_preferences"
        const val AUTO_LOGIN_KEY = "auto_login"
    }
}
