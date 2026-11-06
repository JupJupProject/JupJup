package com.jupjup.app

import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

class MainActivity : AppCompatActivity() {

    private lateinit var testButton: Button
    private lateinit var statusText: TextView

    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                systemBars.left,
                systemBars.top,
                systemBars.right,
                systemBars.bottom
            )
            insets
        }

        testButton = findViewById(R.id.testFirebaseButton)
        statusText = findViewById(R.id.statusText)

        testButton.setOnClickListener {
            testFirebaseConnection()
        }
    }

    private fun testFirebaseConnection() {
        testButton.isEnabled = false
        statusText.text = "1. 로그인 확인 중..."

        // 이미 로그인했다면 기존 계정을 사용
        val currentUser = auth.currentUser
        if (currentUser != null) {
            saveAndRead(currentUser.uid)
            return
        }

        // 처음 실행할 때 익명 계정 생성
        auth.signInAnonymously()
            .addOnSuccessListener { result ->
                val user = result.user
                if (user != null) {
                    saveAndRead(user.uid)
                } else {
                    showFailure("로그인", IllegalStateException("사용자 정보가 없습니다."))
                }
            }
            .addOnFailureListener { error ->
                showFailure("로그인", error)
            }
    }

    private fun saveAndRead(uid: String) {
        statusText.text = "2. Firestore에 저장 중..."

        // 보안 규칙에 맞춰 문서 이름을 로그인한 사용자의 UID로 지정
        val document = db.collection("connectionTests").document(uid)

        val data = hashMapOf<String, Any>(
            "appName" to "줍줍",
            "message" to "Firebase 연결 성공!",
            "updatedAt" to FieldValue.serverTimestamp()
        )

        document.set(data)
            .addOnSuccessListener {
                statusText.text = "3. 서버에서 데이터 조회 중..."

                // 기기에 저장된 캐시가 아닌 서버에서 직접 조회
                document.get(Source.SERVER)
                    .addOnSuccessListener { snapshot ->
                        val message = snapshot.getString("message")

                        if (snapshot.exists() && message == data["message"]) {
                            statusText.text =
                                "연결 테스트 성공!\n\n" +
                                        "로그인 완료\n" +
                                        "저장 완료\n" +
                                        "서버 조회 완료\n\n" +
                                        "읽어온 내용: $message"
                            testButton.isEnabled = true
                        } else {
                            showFailure(
                                "조회 결과 확인",
                                IllegalStateException("저장한 내용과 조회한 내용이 다릅니다.")
                            )
                        }
                    }
                    .addOnFailureListener { error ->
                        showFailure("조회", error)
                    }
            }
            .addOnFailureListener { error ->
                showFailure("저장", error)
            }
    }

    private fun showFailure(step: String, error: Exception) {
        Log.e("JupJupFirebase", "$step 실패", error)
        statusText.text = "$step 실패\n\n${error.localizedMessage}"
        testButton.isEnabled = true
    }
}