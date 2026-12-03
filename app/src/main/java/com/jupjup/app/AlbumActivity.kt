package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import com.google.android.material.tabs.TabLayout
import com.jupjup.app.databinding.ActivityAlbumBinding
import com.jupjup.app.databinding.TabAlbumAcquiredBinding
import com.jupjup.app.postcard.OwnedPostcardRepository
import com.jupjup.app.postcard.PostcardAlbumTabs


class AlbumActivity : AppCompatActivity() {
    private lateinit var binding: ActivityAlbumBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityAlbumBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val acquiredBinding = TabAlbumAcquiredBinding.bind(binding.albumPages.getChildAt(0))
        PostcardAlbumTabs.attach(this, acquiredBinding) // 받은·보낸 엽서 탭 (B)
        BottomNav.select(binding.bottomNav.root, BottomNav.Tab.ALBUM)
        binding.bottomNav.navMapButton.setOnClickListener{ finish()}
        binding.bottomNav.navGroupButton.setOnClickListener {
            startActivity(Intent(this, GroupActivity::class.java))
            finish()
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        binding.albumTabs.addOnTabSelectedListener(
            object : TabLayout.OnTabSelectedListener{
                override fun onTabSelected(tab: TabLayout.Tab){
                    binding.albumPages.displayedChild = tab.position
                    binding.albumProgressCard.isVisible = tab.position == 0 && hasProgress
                }

                override fun onTabUnselected(tab: TabLayout.Tab) {

                }

                override fun onTabReselected(tab: TabLayout.Tab) {

                }
            }
        )
    }

    private var hasProgress = false

    override fun onResume() {
        super.onResume()
        loadProgress()
    }

    /** 서대문구 10곳 중 모은 곳 수. 칸 10개를 잉크/움푹 색으로 칠한다. */
    private fun loadProgress() {
        OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener(this) { owned ->
                val count = owned.size.coerceAtMost(TOTAL_PLACES)
                binding.albumProgressCount.text = "$count / $TOTAL_PLACES"
                binding.albumProgressCard.contentDescription =
                    "서대문구 엽서 모으기, ${TOTAL_PLACES}곳 중 ${count}곳"
                val slots = binding.albumProgressSlots
                slots.removeAllViews()
                val gap = resources.getDimensionPixelSize(R.dimen.space_1) / 2
                repeat(TOTAL_PLACES) { i ->
                    slots.addView(View(this).apply {
                        setBackgroundResource(if (i < count) R.drawable.bg_pill_ink else R.drawable.bg_pill_sunken)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                            .apply { setMargins(gap, 0, gap, 0) }
                    })
                }
                hasProgress = true
                binding.albumProgressCard.isVisible = binding.albumTabs.selectedTabPosition == 0
            }
    }

    private companion object {
        const val TOTAL_PLACES = 10
    }
}
