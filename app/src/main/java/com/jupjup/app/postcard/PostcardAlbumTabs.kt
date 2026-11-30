package com.jupjup.app.postcard

import android.content.Intent
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jupjup.app.databinding.TabAlbumAcquiredBinding
import com.jupjup.app.R


/**
 * 앨범 화면(AlbumActivity)의 '받은 엽서' / '보낸 엽서' 탭을 채운다.
 *
 * AlbumActivity.onCreate에서 setContentView 다음에 한 줄만 호출하면 된다.
 *     PostcardAlbumTabs.attach(this)
 *
 * 화면이 다시 보일 때마다(onResume) 목록을 다시 읽으므로,
 * 엽서를 보내고 돌아오면 '보낸 엽서' 탭에 바로 반영된다.
 */
class PostcardAlbumTabs private constructor(
    private val activity: AppCompatActivity,
    private val acquiredBinding: TabAlbumAcquiredBinding
) : DefaultLifecycleObserver {

    private val repository = PostcardRepository.instance
    private val acquiredAdapter = OwnedPostcardAdapter { postcard ->
        activity.startActivity(
            OwnedPostcardDetailActivity.intent(activity, postcard.placeId)
        )
    }

    private val acquiredList get() = acquiredBinding.acquiredList
    private val acquiredStatus get() = acquiredBinding.acquiredStatus

    private val receivedAdapter = PostcardAdapter(PostcardListMode.RECEIVED) {
        openDetail(ReceivedPostcardDetailActivity::class.java, it)
    }
    private val sentAdapter = PostcardAdapter(PostcardListMode.SENT) {
        openDetail(SentPostcardDetailActivity::class.java, it)
    }

    private val receivedEmpty: TextView = activity.findViewById(R.id.albumReceivedEmpty)
    private val sentEmpty: TextView = activity.findViewById(R.id.albumSentEmpty)

    init {
        acquiredList.layoutManager = GridLayoutManager(activity, 2)
        acquiredList.adapter = acquiredAdapter
        activity.findViewById<RecyclerView>(R.id.albumReceivedList).adapter = receivedAdapter
        activity.findViewById<RecyclerView>(R.id.albumSentList).adapter = sentAdapter
    }

    override fun onResume(owner: LifecycleOwner) {
        loadAcquired()
        repository.loadReceived { show(it, receivedAdapter, receivedEmpty) }
        repository.loadSent { show(it, sentAdapter, sentEmpty) }
    }

    private fun loadAcquired() {
        acquiredList.isVisible = false
        acquiredStatus.isVisible = true
        acquiredStatus.text = "엽서를 불러오는 중이에요."

        OwnedPostcardRepository.loadOwnedPostcards()
            .addOnSuccessListener(activity) { postcards ->
                acquiredAdapter.submitList(postcards)
                acquiredList.isVisible = postcards.isNotEmpty()
                acquiredStatus.isVisible = postcards.isEmpty()
                acquiredStatus.text = "아직 획득한 엽서가 없습니다."
            }
            .addOnFailureListener(activity) {
                acquiredStatus.text = "획득한 엽서를 불러오지 못했어요."
            }
    }
    private fun show(result: Result<List<SentPostcard>>, adapter: PostcardAdapter, emptyText: TextView) {
        if (activity.isDestroyed) return
        result
            .onSuccess { list ->
                adapter.submit(list)
                emptyText.isVisible = list.isEmpty()
            }
            .onFailure { activity.showPostcardError(R.string.postcard_not_found, it) }
    }

    private fun openDetail(target: Class<*>, postcard: SentPostcard) {
        activity.startActivity(Intent(activity, target).putExtra(EXTRA_TRANSFER_ID, postcard.id))
    }

    companion object {
        /** setContentView 다음에 호출 */
        fun attach(activity: AppCompatActivity, acquiredBinding: TabAlbumAcquiredBinding) {
            activity.lifecycle.addObserver(PostcardAlbumTabs(activity, acquiredBinding))
        }
    }
}
