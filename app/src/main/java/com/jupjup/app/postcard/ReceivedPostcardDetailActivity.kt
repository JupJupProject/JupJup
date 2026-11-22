package com.jupjup.app.postcard

import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.jupjup.app.R

/**
 * 받은 엽서 상세 (기획서 4-5).
 * 현재 위치와 관계없이 볼 수 있고, 재전송은 불가능하므로 '보내기' 버튼이 없다.
 */
class ReceivedPostcardDetailActivity : AppCompatActivity() {

    private val repository = PostcardRepository.instance

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_received_postcard_detail)
        setupPostcardScreen()

        val transferId = intent.getStringExtra(EXTRA_TRANSFER_ID)
        if (transferId == null) {
            closeWithNotFound()
            return
        }

        repository.loadTransfer(transferId) { result ->
            if (isDestroyed) return@loadTransfer
            result
                .onSuccess { postcard -> if (postcard == null) closeWithNotFound() else show(postcard) }
                .onFailure {
                    showPostcardError(R.string.postcard_not_found, it)
                    finish()
                }
        }
    }

    private fun show(postcard: SentPostcard) {
        findViewById<TextView>(R.id.detailPlaceName).text = postcard.placeName
        findViewById<TextView>(R.id.detailSender).text = postcard.senderNickname
        findViewById<TextView>(R.id.detailGroup).text = postcard.groupName
        findViewById<TextView>(R.id.detailDate).text = formatPostcardDate(postcard.sentAt)
        findViewById<TextView>(R.id.detailMessage).text =
            postcard.message.ifEmpty { getString(R.string.postcard_message_empty) }
    }

    private fun closeWithNotFound() {
        Toast.makeText(this, R.string.postcard_not_found, Toast.LENGTH_SHORT).show()
        finish()
    }
}
