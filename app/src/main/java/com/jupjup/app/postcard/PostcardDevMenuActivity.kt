package com.jupjup.app.postcard

import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.jupjup.app.R

/**
 * 개발용 진입 화면. MainActivity를 건드리지 않고 B 화면들을 실행해보기 위한 것.
 * 기능 통합 시 이 파일, activity_postcard_dev_menu.xml, Manifest 등록을 삭제한다.
 */
class PostcardDevMenuActivity : AppCompatActivity() {

    private val repository = PostcardRepository.instance
    private lateinit var sendButtonContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_postcard_dev_menu)
        setupPostcardScreen()

        findViewById<Button>(R.id.devReceivedButton).setOnClickListener {
            startActivity(PostcardListActivity.intent(this, PostcardListMode.RECEIVED))
        }
        findViewById<Button>(R.id.devSentButton).setOnClickListener {
            startActivity(PostcardListActivity.intent(this, PostcardListMode.SENT))
        }
        sendButtonContainer = findViewById(R.id.devSendButtonContainer)
    }

    // 전송 후 돌아오면 보유 수량이 바뀌므로 매번 다시 그린다.
    override fun onResume() {
        super.onResume()
        repository.loadOwnedPostcards { result ->
            if (isDestroyed) return@loadOwnedPostcards
            result
                .onSuccess { list ->
                    sendButtonContainer.removeAllViews()
                    list.forEach { postcard ->
                        val button = MaterialButton(this).apply {
                            text = getString(R.string.postcard_dev_send_button, postcard.placeName, postcard.count)
                            setOnClickListener {
                                startActivity(SendPostcardActivity.intent(this@PostcardDevMenuActivity, postcard.placeId))
                            }
                        }
                        sendButtonContainer.addView(
                            button,
                            LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT,
                            ),
                        )
                    }
                }
                .onFailure { showPostcardError(R.string.postcard_not_found, it) }
        }
    }
}
