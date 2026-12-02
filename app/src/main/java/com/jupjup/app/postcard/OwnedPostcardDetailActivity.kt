package com.jupjup.app.postcard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.jupjup.app.databinding.ActivityOwnedPostcardDetailBinding
import com.jupjup.app.postcard.SendPostcardActivity.Companion.EXTRA_PLACE_ID

class OwnedPostcardDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOwnedPostcardDetailBinding
    private lateinit var placeId: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityOwnedPostcardDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        placeId = intent.getStringExtra(EXTRA_PLACE_ID).orEmpty()
        if (placeId.isBlank()) {
            finish()
            return
        }

        binding.backButton.setOnClickListener { finish() }
        binding.sendButton.isEnabled = false
        binding.sendButton.setOnClickListener {
            val intent = SendPostcardActivity.intent(this, placeId)
                .putExtra(SendPostcardActivity.EXTRA_FROM_ALBUM,true)
            startActivity(intent)
        }
    }

    override fun onStart() {
        super.onStart()
        if (isFinishing) return

        binding.sendButton.isEnabled = false
        binding.ownedCount.text = "보유 수량 확인 중"

        OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener(this) { postcards ->
                val postcard = postcards.firstOrNull { it.placeId == placeId }
                if (postcard == null) {
                    Toast.makeText(this, "보유 중인 엽서가 없어요.", Toast.LENGTH_SHORT).show()
                    finish()
                    return@addOnSuccessListener
                }

                binding.placeName.text = postcard.placeName
                val photoRes = PostcardImages.forPlace(postcard.placeId)
                binding.ownedPhoto.isVisible = photoRes != null
                binding.imageLabel.isVisible = photoRes == null
                if(photoRes != null){
                    binding.ownedPhoto.setImageResource(photoRes)
                }else{
                    binding.imageLabel.text = "${postcard.category} 엽서 이미지"
                }
                binding.category.text = "카테고리 · ${postcard.category}"
                binding.ownedCount.text = "보유 수량 ${postcard.count}장"
                binding.sendButton.isEnabled = postcard.count > 0
            }
            .addOnFailureListener(this) {
                binding.ownedCount.text = "보유 수량을 불러오지 못했어요."
            }
    }

    companion object {
        private const val EXTRA_PLACE_ID = "placeId"

        fun intent(context: Context, placeId: String): Intent =
            Intent(context, OwnedPostcardDetailActivity::class.java)
                .putExtra(EXTRA_PLACE_ID, placeId)
    }
}