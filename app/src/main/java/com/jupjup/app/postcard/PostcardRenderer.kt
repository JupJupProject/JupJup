package com.jupjup.app.postcard

import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import com.jupjup.app.Places
import com.jupjup.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 엽서 디자인 목록. id는 Firestore `designId`에 그대로 저장된다.
 * 시안: 캔버스 PostcardsA(classic·scrap·airmail) / PostcardsB(fieldmap) / velog 레퍼런스(christmas).
 */
enum class PostcardDesign(
    val id: String,
    @StringRes val label: Int,
    @LayoutRes val layout: Int,
) {
    CLASSIC("classic", R.string.postcard_design_classic, R.layout.view_postcard_classic),
    SCRAP("scrap", R.string.postcard_design_scrap, R.layout.view_postcard_scrap),
    AIRMAIL("airmail", R.string.postcard_design_airmail, R.layout.view_postcard_airmail),
    FIELDMAP("fieldmap", R.string.postcard_design_fieldmap, R.layout.view_postcard_fieldmap),
    CHRISTMAS("christmas", R.string.postcard_design_christmas, R.layout.view_postcard_christmas);

    companion object {
        val DEFAULT = CLASSIC

        /**
         * 저장된 designId → 디자인. 예전 디자인 "ticket"·"poster"(12/04에 없앰)와 모르는 값은
         * 기본 디자인으로 그린다. Firestore 데이터는 그대로 두고 그릴 때만 바꾼다.
         */
        fun of(id: String?): PostcardDesign = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** 엽서 한 장을 그리는 데 필요한 값. 사진·좌표·분류는 placeId로 찾는다. */
data class PostcardContent(
    val placeId: String,
    val placeName: String,
    val message: String,
    /** 소인·도장에 찍히는 날짜. null이면 오늘 */
    val date: Date? = null,
    /** 받는 사람·보낸 사람 (크리스마스 To./From. 칸). 모르면 빈 칸 */
    val to: String = "",
    val from: String = "",
)

object PostcardRenderer {

    /** 보낸/받은 엽서 상세 화면용 */
    fun show(container: FrameLayout, postcard: SentPostcard): TextView = show(
        container,
        PostcardDesign.of(postcard.designId),
        PostcardContent(
            placeId = postcard.placeId,
            placeName = postcard.placeName,
            message = postcard.message,
            date = postcard.sentAt,
            to = when (postcard.targetType) {
                TargetType.INDIVIDUAL -> postcard.receiverNicknames.firstOrNull().orEmpty()
                TargetType.GROUP -> postcard.groupName
            },
            from = postcard.senderNickname,
        ),
        emptyMessage = container.context.getString(R.string.postcard_message_empty),
    )

    /**
     * container 안을 비우고 design 레이아웃으로 엽서를 그린다.
     * 미리보기에서 메시지를 바로 바꿀 수 있도록 메시지 TextView를 돌려준다.
     */
    fun show(
        container: FrameLayout,
        design: PostcardDesign,
        content: PostcardContent,
        emptyMessage: String = "",
    ): TextView {
        val context = container.context
        container.removeAllViews()
        val card = LayoutInflater.from(context).inflate(design.layout, container, false)
        container.addView(card)

        val photoRes = PostcardImages.forPlace(content.placeId) ?: R.drawable.postcard_placeholder
        // 크리스마스는 큰 사진 없이 우표 칸에만 사진이 들어간다
        card.findViewById<ImageView?>(R.id.postcardPhoto)?.setImageResource(photoRes)
        card.findViewById<ImageView?>(R.id.postcardStampPhoto)?.setImageResource(photoRes)
        card.findViewById<TextView>(R.id.postcardPlace).text = content.placeName

        val messageView = card.findViewById<TextView>(R.id.postcardMessage)
        messageView.text = content.message.ifEmpty { emptyMessage }

        val stampDate = content.date ?: Date()
        val date = formatDate(stampDate, "yyyy.MM.dd")
        card.findViewById<TextView?>(R.id.postcardDate)?.text = when (design) {
            PostcardDesign.SCRAP -> context.getString(R.string.postcard_scrap_date, date)
            PostcardDesign.FIELDMAP -> context.getString(R.string.postcard_field_scale, date)
            PostcardDesign.CHRISTMAS -> formatDate(stampDate, "yy.MM.dd")
            else -> date
        }
        card.findViewById<TextView?>(R.id.postcardYear)?.text = formatDate(stampDate, "yyyy")
        card.findViewById<TextView?>(R.id.postcardTo)?.text = content.to
        card.findViewById<TextView?>(R.id.postcardFrom)?.text = content.from

        val place = Places.find(content.placeId)
        card.findViewById<TextView?>(R.id.postcardCategory)?.text =
            context.getString(R.string.postcard_field_note_label, place?.category ?: content.placeName)
        card.findViewById<TextView?>(R.id.postcardCoords)?.let { coords ->
            if (place == null) {
                coords.visibility = View.GONE
            } else {
                coords.text = String.format(
                    Locale.US, "%.4f° N\n%.4f° E",
                    place.position.latitude, place.position.longitude,
                )
            }
        }

        card.contentDescription = "${content.placeName} 엽서"
        return messageView
    }

    private fun formatDate(date: Date, pattern: String): String =
        SimpleDateFormat(pattern, Locale.KOREA).apply {
            timeZone = TimeZone.getTimeZone("Asia/Seoul")
        }.format(date)
}
