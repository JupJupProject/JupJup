package com.jupjup.app.postcard

import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.jupjup.app.R

/** 보낸 엽서 상세 (기획서 4-5): 이미지, 메시지, 그룹, 대상 인원, 전송 수량, 전송 일시 */
class SentPostcardDetailActivity : AppCompatActivity() {

    private val repository = PostcardRepository.instance

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_sent_postcard_detail)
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
        findViewById<TextView>(R.id.detailMessage).text =
            postcard.message.ifEmpty { getString(R.string.postcard_message_empty) }
        findViewById<TextView>(R.id.detailGroup).text = postcard.groupName
        findViewById<TextView>(R.id.detailTarget).text = targetDetail(postcard)
        findViewById<TextView>(R.id.detailCount).text =
            getString(R.string.postcard_count_format, postcard.count)
        findViewById<TextView>(R.id.detailDate).text = formatPostcardDate(postcard.sentAt)
    }

    private fun closeWithNotFound() {
        Toast.makeText(this, R.string.postcard_not_found, Toast.LENGTH_SHORT).show()
        finish()
    }
}
