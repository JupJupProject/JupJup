package com.jupjup.app.postcard

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.jupjup.app.R
import android.widget.ImageView
enum class PostcardListMode { RECEIVED, SENT }

/** 받은 엽서 / 보낸 엽서 목록 공용 Adapter. mode에 따라 항목에 표시하는 내용만 다르다. */
class PostcardAdapter(
    private val mode: PostcardListMode,
    private val onClick: (SentPostcard) -> Unit,
) : RecyclerView.Adapter<PostcardAdapter.ViewHolder>() {

    private var items: List<SentPostcard> = emptyList()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val placeName: TextView = view.findViewById(R.id.itemPlaceName)
        val thumbnail: ImageView = view.findViewById(R.id.postcardThumbnail)
        val subText: TextView = view.findViewById(R.id.itemSubText)
        val dateText: TextView = view.findViewById(R.id.itemDateText)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun submit(newItems: List<SentPostcard>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_postcard, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val context = holder.itemView.context

        holder.placeName.text = item.placeName
        holder.thumbnail.setImageResource(
            PostcardImages.forPlace(items[position].placeId) ?: R.drawable.postcard_placeholder
        )
        when (mode) {
            // 보낸 사람 · 그룹 / 받은 일시
            PostcardListMode.RECEIVED -> {
                holder.subText.text =
                    context.getString(R.string.postcard_item_sub, item.senderNickname, item.groupName)
                holder.dateText.text = formatPostcardDate(item.sentAt)
            }
            // 그룹 · 전송 대상 / 수량 · 전송 일시
            PostcardListMode.SENT -> {
                holder.subText.text =
                    context.getString(R.string.postcard_item_sub, item.groupName, context.targetSummary(item))
                holder.dateText.text = context.getString(
                    R.string.postcard_sent_item_date,
                    item.count,
                    formatPostcardDate(item.sentAt),
                )
            }
        }

        holder.itemView.setOnClickListener { onClick(item) }
    }
}
