package com.jupjup.app.postcard

import com.jupjup.app.JupToast
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.jupjup.app.R
import com.jupjup.app.databinding.ActivitySentPostcardDetailBinding
/** 보낸 엽서 상세 (기획서 4-5): 이미지, 메시지, 그룹, 대상 인원, 전송 수량, 전송 일시 */
class SentPostcardDetailActivity : AppCompatActivity() {

    private val repository = PostcardRepository.instance

    private lateinit var binding: ActivitySentPostcardDetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySentPostcardDetailBinding.inflate(layoutInflater)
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
        binding.detailSummary.text = "To. ${targetSummary(postcard)} · ${formatPostcardShortDate(postcard.sentAt)}"

        binding.detailGroup.text = postcard.groupName
        binding.detailTarget.text = targetDetail(postcard)
        binding.detailCount.text = getString(R.string.postcard_count_format, postcard.count)
        binding.detailDate.text = formatPostcardDate(postcard.sentAt)
        binding.detailMessage.text = postcard.message.ifBlank {
            getString(R.string.postcard_message_empty)
        }
    }

    private fun closeWithNotFound() {
        JupToast.makeText(this, R.string.postcard_not_found, Toast.LENGTH_SHORT).show()
        finish()
    }
}
