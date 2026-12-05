package com.jupjup.app.postcard

import com.jupjup.app.JupToast
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.jupjup.app.R
import com.jupjup.app.databinding.ActivityReceivedPostcardDetailBinding
/**
 * 받은 엽서 상세 (기획서 4-5).
 * 현재 위치와 관계없이 볼 수 있고, 재전송은 불가능하므로 '보내기' 버튼이 없다.
 */
class ReceivedPostcardDetailActivity : AppCompatActivity() {

    private val repository = PostcardRepository.instance
    private lateinit var binding: ActivityReceivedPostcardDetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityReceivedPostcardDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)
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
        PostcardRenderer.show(binding.detailPostcardContainer, postcard)
        binding.detailPlaceName.text = postcard.placeName
        binding.detailSummary.text = "From. ${postcard.senderNickname} · ${formatPostcardShortDate(postcard.sentAt)}"
        binding.detailSender.text = postcard.senderNickname
        binding.detailGroup.text = postcard.groupName
        binding.detailDate.text = formatPostcardDate(postcard.sentAt)
        binding.detailMessage.text = postcard.message.ifBlank { getString(R.string.postcard_message_empty) }
    }

    private fun closeWithNotFound() {
        JupToast.makeText(this, R.string.postcard_not_found, Toast.LENGTH_SHORT).show()
        finish()
    }
}
