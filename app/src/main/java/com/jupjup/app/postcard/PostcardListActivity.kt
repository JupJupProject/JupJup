package com.jupjup.app.postcard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.jupjup.app.R

/** 받은 엽서 목록 / 보낸 엽서 목록 (기획서 4-5). EXTRA_MODE로 구분한다. */
class PostcardListActivity : AppCompatActivity() {

    private val repository = PostcardRepository.instance

    private lateinit var mode: PostcardListMode
    private lateinit var adapter: PostcardAdapter
    private lateinit var emptyText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_postcard_list)
        val toolbar = setupPostcardScreen()

        mode = PostcardListMode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) }
            ?: PostcardListMode.RECEIVED

        emptyText = findViewById(R.id.postcardEmptyText)
        when (mode) {
            PostcardListMode.RECEIVED -> {
                toolbar.setTitle(R.string.postcard_received_title)
                emptyText.setText(R.string.postcard_received_empty)
            }
            PostcardListMode.SENT -> {
                toolbar.setTitle(R.string.postcard_sent_title)
                emptyText.setText(R.string.postcard_sent_empty)
            }
        }

        adapter = PostcardAdapter(mode) { openDetail(it) }
        findViewById<RecyclerView>(R.id.postcardList).adapter = adapter
    }

    // 전송 후 돌아왔을 때도 최신 목록을 보이도록 onResume에서 조회
    override fun onResume() {
        super.onResume()
        when (mode) {
            PostcardListMode.RECEIVED -> repository.loadReceived(::showList)
            PostcardListMode.SENT -> repository.loadSent(::showList)
        }
    }

    private fun showList(result: Result<List<SentPostcard>>) {
        if (isDestroyed) return
        result
            .onSuccess { list ->
                adapter.submit(list)
                emptyText.isVisible = list.isEmpty()
            }
            .onFailure { showPostcardError(R.string.postcard_not_found, it) }
    }

    private fun openDetail(postcard: SentPostcard) {
        val target = when (mode) {
            PostcardListMode.RECEIVED -> ReceivedPostcardDetailActivity::class.java
            PostcardListMode.SENT -> SentPostcardDetailActivity::class.java
        }
        startActivity(Intent(this, target).putExtra(EXTRA_TRANSFER_ID, postcard.id))
    }

    companion object {
        private const val EXTRA_MODE = "listMode"

        fun intent(context: Context, mode: PostcardListMode): Intent =
            Intent(context, PostcardListActivity::class.java).putExtra(EXTRA_MODE, mode.name)
    }
}
