package com.jupjup.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.tabs.TabLayout
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.jupjup.app.databinding.ActivityAlbumBinding
import com.jupjup.app.databinding.TabAlbumAcquiredBinding
import com.jupjup.app.postcard.OwnedPostcardRepository
import com.jupjup.app.postcard.PostcardAlbumTabs
import com.jupjup.app.postcard.PostcardRepository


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
        binding.albumSettingsButton.setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java))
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

    private var collectedCount: Int? = null
    private var sentCount: Int? = null

    override fun onStart() {
        super.onStart()
        com.jupjup.app.postcard.IncomingPostcardNotifier.start(this)
    }

    override fun onResume() {
        super.onResume()
        updateStats()
        loadCollectedCount()
        loadProfile()
    }

    /** 프로필 줄: 닉네임·아바타 글자 + 보낸 엽서 수 (모은 엽서 수는 loadCollectedCount에서) */
    private fun loadProfile() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        FirebaseFirestore.getInstance().collection("users").document(user.uid).get()
            .addOnSuccessListener(this) { profile ->
                val nickname = profile.getString("nickname")?.trim()
                binding.albumNickname.text = nickname ?: "닉네임 정보 없음"
                binding.albumAvatar.text = nickname?.firstOrNull()?.toString() ?: "줍"
                updateProfileDescription()
            }
            .addOnFailureListener(this) {
                binding.albumNickname.text = "정보를 불러오지 못했어요"
            }
        PostcardRepository.instance.loadSent { result ->
            if (isDestroyed) return@loadSent
            result.onSuccess {
                sentCount = it.size
                updateStats()
            }
        }
    }

    private fun updateStats() {
        val collected = collectedCount?.toString() ?: "–"
        val sent = sentCount?.toString() ?: "–"
        binding.albumStats.text = "모은 엽서 ${collected}장 · 보낸 엽서 ${sent}장"
        updateProfileDescription()
    }

    private fun updateProfileDescription() {
        binding.albumProfileRow.contentDescription =
            "${binding.albumNickname.text}, ${binding.albumStats.text}"
    }

    /** 모은 엽서 장수(장소별 보유 수량 합). 프로필 줄에 쓴다. */
    private fun loadCollectedCount() {
        OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener(this) { owned ->
                collectedCount = owned.sumOf { it.count }
                updateStats()
            }
    }
}
