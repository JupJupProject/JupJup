package com.jupjup.app

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/** 공용 하단 내비(view_bottom_nav.xml)의 선택 상태를 칠한다. */
object BottomNav {
    enum class Tab { MAP, ALBUM, GROUP }

    fun select(nav: View, tab: Tab) {
        val items = listOf(
            Triple(Tab.MAP, R.id.navMapButton, Triple(R.id.navMapIndicator, R.id.navMapIcon, R.id.navMapLabel)),
            Triple(Tab.ALBUM, R.id.navAlbumButton, Triple(R.id.navAlbumIndicator, R.id.navAlbumIcon, R.id.navAlbumLabel)),
            Triple(Tab.GROUP, R.id.navGroupButton, Triple(R.id.navGroupIndicator, R.id.navGroupIcon, R.id.navGroupLabel)),
        )
        val context = nav.context
        val ink = ContextCompat.getColor(context, R.color.ink)
        val inkSecondary = ContextCompat.getColor(context, R.color.ink_secondary)
        for ((itemTab, buttonId, ids) in items) {
            val selected = itemTab == tab
            val (indicatorId, iconId, labelId) = ids
            nav.findViewById<View>(indicatorId)
                .setBackgroundResource(if (selected) R.drawable.bg_pill_peach else 0)
            nav.findViewById<ImageView>(iconId).imageTintList =
                ColorStateList.valueOf(if (selected) ink else inkSecondary)
            nav.findViewById<TextView>(labelId).apply {
                setTextColor(if (selected) ink else inkSecondary)
                setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            }
            nav.findViewById<View>(buttonId).isSelected = selected
        }
    }

    /** 제스처 내비 영역만큼 아래 여백을 더한다(edge-to-edge 화면용). */
    fun applyBottomInset(nav: View) {
        val baseBottom = nav.paddingBottom
        val baseHeight = nav.layoutParams.height
        ViewCompat.setOnApplyWindowInsetsListener(nav) { v, insets ->
            val bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.updatePadding(bottom = baseBottom + bottom)
            v.layoutParams = v.layoutParams.apply { height = baseHeight + bottom }
            insets
        }
    }
}
