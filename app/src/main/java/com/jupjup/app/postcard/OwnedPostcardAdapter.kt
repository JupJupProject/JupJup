package com.jupjup.app.postcard

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.jupjup.app.databinding.ItemOwnedPostcardBinding
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import androidx.core.view.isVisible

class OwnedPostcardAdapter(
    private val onClick: (OwnedPostcard) -> Unit
) : ListAdapter<OwnedPostcard, OwnedPostcardAdapter.ViewHolder>(Diff) {
    private val dateFormat = SimpleDateFormat("yyyy.MM.dd", Locale.KOREA).apply {
        timeZone = TimeZone.getTimeZone("Asia/Seoul")
    }

    class ViewHolder(val binding: ItemOwnedPostcardBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return ViewHolder(ItemOwnedPostcardBinding.inflate(inflater, parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val postcard = getItem(position)

        with(holder.binding) {
            val photoRes = PostcardImages.forPlace(postcard.placeId)

            cardPhoto.isVisible = photoRes != null
            cardImageLabel.isVisible = photoRes == null

            if (photoRes != null) {
                cardPhoto.setImageResource(photoRes)
            } else {
                cardPhoto.setImageDrawable(null)
                cardImageLabel.text = "${postcard.category} 엽서"
            }
            cardCount.text = "보유 ${postcard.count}장"
            cardPlaceName.text = postcard.placeName
            cardDate.text = postcard.lastCollectedAt?.let { dateFormat.format(it) }.orEmpty()
            root.setOnClickListener { onClick(postcard) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<OwnedPostcard>() {
        override fun areItemsTheSame(oldItem: OwnedPostcard, newItem: OwnedPostcard) =
            oldItem.placeId == newItem.placeId

        override fun areContentsTheSame(oldItem: OwnedPostcard, newItem: OwnedPostcard) =
            oldItem == newItem
    }
}