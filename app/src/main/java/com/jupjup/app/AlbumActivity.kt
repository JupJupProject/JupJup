package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.tabs.TabLayout
import com.jupjup.app.databinding.ActivityAlbumBinding
import com.jupjup.app.databinding.TabAlbumAcquiredBinding
import com.jupjup.app.postcard.PostcardAlbumTabs


class AlbumActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val binding = ActivityAlbumBinding.inflate(layoutInflater)
        setContentView(binding.root)
        val acquiredBinding = TabAlbumAcquiredBinding.bind(binding.albumPages.getChildAt(0))
        PostcardAlbumTabs.attach(this, acquiredBinding) // 받은·보낸 엽서 탭 (B)
        binding.navMapButton.setOnClickListener{ finish()}
        binding.navGroupButton.setOnClickListener {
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
                }

                override fun onTabUnselected(tab: TabLayout.Tab) {

                }

                override fun onTabReselected(tab: TabLayout.Tab) {

                }
            }
        )
    }
}