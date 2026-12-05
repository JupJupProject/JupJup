package com.jupjup.app.postcard

import com.jupjup.app.JupToast
import android.content.Context
import android.util.Log
import android.view.View
import androidx.core.content.ContextCompat
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.jupjup.app.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/*
 * B 화면들이 공통으로 쓰는 UI 도우미.
 */

internal const val POSTCARD_LOG_TAG = "JupJupPostcard"

/** 받은/보낸 엽서 상세 화면으로 넘기는 전송 기록 ID */
internal const val EXTRA_TRANSFER_ID = "transferId"

/**
 * setContentView 다음에 호출.
 * - 상태바·내비게이션바·키보드 영역만큼 루트(postcardRoot)에 패딩
 * - 툴바 뒤로가기 버튼 → 화면 종료
 */
internal fun AppCompatActivity.setupPostcardScreen(): MaterialToolbar {
    val root = findViewById<View>(R.id.postcardRoot)
    ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
        )
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        insets
    }

    val toolbar = findViewById<MaterialToolbar>(R.id.postcardToolbar)
    toolbar.setNavigationOnClickListener { finish() }
    return toolbar
}

internal fun formatPostcardDate(date: Date?): String {
    if (date == null) return "-"

    val formatter = SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.KOREA)
    formatter.timeZone = TimeZone.getTimeZone("Asia/Seoul")
    return formatter.format(date)
}
/** 목록용 전송 대상 요약: 개인이면 닉네임, 그룹 전체면 "그룹 전체 (3명)" */
internal fun Context.targetSummary(postcard: SentPostcard): String = when (postcard.targetType) {
    TargetType.INDIVIDUAL -> postcard.receiverNicknames.firstOrNull().orEmpty()
    TargetType.GROUP -> getString(R.string.postcard_target_group_wide, postcard.count)
}

/** 상세용 전송 대상: 그룹 전체면 "그룹 전체 3명 (민지, 서준, 하은)" */
internal fun Context.targetDetail(postcard: SentPostcard): String = when (postcard.targetType) {
    TargetType.INDIVIDUAL -> postcard.receiverNicknames.firstOrNull().orEmpty()
    TargetType.GROUP -> getString(
        R.string.postcard_target_group_wide_detail,
        postcard.count,
        postcard.receiverNicknames.joinToString(", "),
    )
}

/** 상세 화면 메시지 카드: 비어 있으면 "(메시지 없음)"을 연한 글자로 */
internal fun Context.showPostcardMessage(view: TextView, message: String) {
    val empty = message.isBlank()
    view.text = if (empty) getString(R.string.postcard_message_empty) else message
    view.setTextColor(ContextCompat.getColor(this, if (empty) R.color.ink_muted else R.color.ink))
}

internal fun Context.showPostcardError(@StringRes messageRes: Int, error: Throwable?) {
    Log.e(POSTCARD_LOG_TAG, getString(messageRes), error)
    JupToast.makeText(this, messageRes, Toast.LENGTH_SHORT).show()
}
