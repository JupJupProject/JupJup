package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class SignupActivity : AppCompatActivity() {
    private lateinit var auth: FirebaseAuth
    private val db by lazy { FirebaseFirestore.getInstance() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        auth = FirebaseAuth.getInstance()
        setContentView(R.layout.activity_signup)

        val emailInput = findViewById<EditText>(R.id.signupEmailEditText)
        val passwordInput = findViewById<EditText>(R.id.signupPasswordEditText)
        val nicknameInput = findViewById<EditText>(R.id.signupNicknameEditText)
        val confirmPasswordInput = findViewById<EditText>(R.id.signupConfirmPasswordEditText)
        val signupButton = findViewById<Button>(R.id.signupButton)

        signupButton.setOnClickListener {
            val email = emailInput.text.toString().trim()
            val password = passwordInput.text.toString()
            val nickname = nicknameInput.text.toString().trim()
            val confirmPassword = confirmPasswordInput.text.toString()

            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                emailInput.error = "올바른 이메일을 입력해 주세요."
                return@setOnClickListener
            }
            if (password.length < 6) {
                passwordInput.error = "비밀번호는 6자 이상 입력해 주세요."
                return@setOnClickListener
            }
            if (nickname.isEmpty()) {
                nicknameInput.error = "닉네임을 입력해 주세요."
                return@setOnClickListener
            }
            if (password != confirmPassword) {
                confirmPasswordInput.error = "비밀번호가 일치하지 않습니다."
                return@setOnClickListener
            }

            val existingUser = auth.currentUser
            if (existingUser != null) {
                saveUserProfile(existingUser, email, nickname, signupButton)
                return@setOnClickListener
            }

            signupButton.isEnabled = false
            auth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener { task ->
                    val user = if (task.isSuccessful) task.result?.user else null
                    if (user == null) {
                        signupButton.isEnabled = true
                        Toast.makeText(
                            this,
                            "회원가입에 실패했습니다. 이메일 사용 여부와 Firebase 설정을 확인해 주세요.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@addOnCompleteListener
                    }

                    saveUserProfile(user, email, nickname, signupButton)
                }
        }

        findViewById<TextView>(R.id.goToLoginTextView).setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    private fun saveUserProfile(
        user: FirebaseUser,
        email: String,
        nickname: String,
        signupButton: Button
    ) {
        signupButton.isEnabled = false
        val userData = hashMapOf<String, Any>(
            "uid" to user.uid,
            "email" to email,
            "nickname" to nickname,
            "createdAt" to FieldValue.serverTimestamp()
        )

        db.collection("users").document(user.uid).set(userData)
            .addOnSuccessListener {
                user.sendEmailVerification()
                    .addOnCompleteListener { verificationTask ->
                        auth.signOut()
                        val message = if (verificationTask.isSuccessful) {
                            "가입이 완료되었습니다. 이메일 인증 링크를 누른 뒤 로그인해 주세요."
                        } else {
                            "가입 정보는 저장됐지만 인증 메일을 보내지 못했습니다. 로그인하면 다시 보낼 수 있습니다."
                        }
                        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                        openLogin()
                    }
            }
            .addOnFailureListener {
                signupButton.isEnabled = true
                Toast.makeText(
                    this,
                    "사용자 정보 저장에 실패했습니다. 설정을 확인한 뒤 다시 눌러 재시도해 주세요.",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun openLogin() {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }
}
