package com.jupjup.app.postcard

import android.view.LayoutInflater
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.jupjup.app.R
import com.jupjup.app.databinding.ViewPostcardPosterBinding
import com.jupjup.app.databinding.ViewPostcardScrapBinding
import com.jupjup.app.databinding.ViewPostcardTicketBinding

object PostcardRenderer {

    fun show(container: FrameLayout, postcard: SentPostcard) {
        val inflater = LayoutInflater.from(container.context)
        container.removeAllViews()

        val photoView: ImageView
        val placeView: TextView
        val messageView: TextView

        when (postcard.designId) {
            "scrap" -> {
                val card = ViewPostcardScrapBinding.inflate(inflater, container, true)
                photoView = card.postcardPhoto
                placeView = card.postcardPlace
                messageView = card.postcardMessage
            }

            "poster" -> {
                val card = ViewPostcardPosterBinding.inflate(inflater, container, true)
                photoView = card.postcardPhoto
                placeView = card.postcardPlace
                messageView = card.postcardMessage
            }

            else -> {
                val card = ViewPostcardTicketBinding.inflate(inflater, container, true)
                photoView = card.postcardPhoto
                placeView = card.postcardPlace
                messageView = card.postcardMessage
            }
        }

        placeView.text = postcard.placeName
        messageView.text = postcard.message.ifEmpty {
            container.context.getString(R.string.postcard_message_empty)
        }

        val photoRes = PostcardImages.forPlace(postcard.placeId)
            ?: R.drawable.postcard_placeholder
        photoView.setImageResource(photoRes)
    }
}