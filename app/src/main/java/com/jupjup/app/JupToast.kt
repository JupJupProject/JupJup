package com.jupjup.app

import android.app.ActivityManager
import android.content.Context
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.StringRes

/**
 * 줍줍 디자인 토스트: 흰 캡슐 + ink 글자 + 연한 테두리·그림자 (12/06 A안, view_toast.xml).
 * Toast.makeText 자리에 그대로 바꿔 쓴다: JupToast.makeText(context, "문구", Toast.LENGTH_SHORT).show()
 *
 * Android 11+는 앱이 백그라운드일 때 커스텀 뷰 토스트를 막는다.
 * 그때는 시스템 기본 토스트로 대신 띄워서 문구가 사라지지 않게 한다.
 */
object JupToast {

    fun makeText(context: Context, @StringRes resId: Int, duration: Int): Toast =
        makeText(context, context.getString(resId), duration)

    @Suppress("DEPRECATION")
    fun makeText(context: Context, text: CharSequence, duration: Int): Toast {
        val appContext = context.applicationContext
        if (!isAppInForeground()) {
            return Toast.makeText(appContext, text, duration)
        }

        val view = LayoutInflater.from(appContext).inflate(R.layout.view_toast, null)
        view.findViewById<TextView>(R.id.toastMessage).text = text

        return Toast(appContext).apply {
            this.duration = duration
            this.view = view
            setGravity(
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
                0,
                appContext.resources.getDimensionPixelSize(R.dimen.toast_bottom_offset),
            )
        }
    }

    private fun isAppInForeground(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }
}
