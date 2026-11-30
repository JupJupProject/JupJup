package com.jupjup.app.postcard

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.jupjup.app.R

/**
 * 엽서 보내기 (기획서 4-4). 개인 전송 / 그룹 전체 전송 / 수량 부족을 한 화면의 상태로 처리한다.
 *
 * 진입: A의 '보유 엽서 상세' 화면에서 `startActivity(SendPostcardActivity.intent(this, placeId))`
 */
class SendPostcardActivity : AppCompatActivity() {

    private val repository = PostcardRepository.instance
    private val fromAlbum: Boolean
        get() = intent.getBooleanExtra(EXTRA_FROM_ALBUM, false)
    private lateinit var placeNameText: TextView
    private lateinit var ownedCountText: TextView
    private lateinit var groupSpinner: Spinner
    private lateinit var targetRadioGroup: RadioGroup
    private lateinit var memberSpinner: Spinner
    private lateinit var messageInput: EditText
    private lateinit var requiredCountText: TextView
    private lateinit var noticeText: TextView
    private lateinit var sendButton: Button

    private var owned: OwnedPostcard? = null
    private var groups: List<PostcardGroup> = emptyList()

    /** 선택한 그룹에서 나를 뺀 구성원 = 개인 전송 수신자 후보 */
    private var selectableMembers: List<GroupMember> = emptyList()
    private var isSending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_send_postcard)
        setupPostcardScreen()

        placeNameText = findViewById(R.id.sendPlaceName)
        ownedCountText = findViewById(R.id.sendOwnedCount)
        groupSpinner = findViewById(R.id.sendGroupSpinner)
        targetRadioGroup = findViewById(R.id.sendTargetGroup)
        memberSpinner = findViewById(R.id.sendMemberSpinner)
        messageInput = findViewById(R.id.sendMessageInput)
        requiredCountText = findViewById(R.id.sendRequiredCount)
        noticeText = findViewById(R.id.sendNotice)
        sendButton = findViewById(R.id.sendButton)
        sendButton.isEnabled = false

        val placeId = intent.getStringExtra(EXTRA_PLACE_ID)
        if (placeId == null) {
            closeWithNotFound()
            return
        }

        groupSpinner.onItemSelectedListener = onSelected { onGroupSelected() }
        memberSpinner.onItemSelectedListener = onSelected { updateState() }
        targetRadioGroup.setOnCheckedChangeListener { _, _ -> updateState() }
        messageInput.doAfterTextChanged { updateState() }
        sendButton.setOnClickListener { send() }

        loadOwned(placeId) { loadGroups() }
    }

    private fun loadOwned(placeId: String, onLoaded: () -> Unit = {}) {
        if (fromAlbum) {
            OwnedPostcardRepository.loadOwnedPostcards()
                .addOnSuccessListener { postcards ->
                    if (isFinishing || isDestroyed) return@addOnSuccessListener

                    val postcard = postcards.firstOrNull { it.placeId == placeId }
                    if (postcard == null) {
                        closeWithNotFound()
                        return@addOnSuccessListener
                    }

                    owned = postcard
                    placeNameText.text = postcard.placeName
                    updateState()
                    onLoaded()
                }
                .addOnFailureListener {
                    if (isFinishing || isDestroyed) return@addOnFailureListener
                    Toast.makeText(this, "보유 엽서를 불러오지 못했어요.", Toast.LENGTH_SHORT).show()
                    finish()
                }
            return
        }
        repository.loadOwnedPostcard(placeId) { result ->
            if (isDestroyed) return@loadOwnedPostcard
            result
                .onSuccess { postcard ->
                    if (postcard == null) {
                        closeWithNotFound()
                    } else {
                        owned = postcard
                        placeNameText.text = postcard.placeName
                        updateState()
                        onLoaded()
                    }
                }
                .onFailure {
                    showPostcardError(R.string.postcard_not_found, it)
                    finish()
                }
        }
    }

    private fun loadGroups() {
        repository.loadGroups { result ->
            if (isDestroyed) return@loadGroups
            result
                .onSuccess { list ->
                    groups = list
                    groupSpinner.adapter = spinnerAdapter(list.map { it.name })
                    // 그룹 방에서 들어오면 그 그룹을 미리 선택
                    val preselected = list.indexOfFirst { it.id == intent.getStringExtra(EXTRA_GROUP_ID) }
                    if (preselected >= 0) groupSpinner.setSelection(preselected, false)
                    onGroupSelected()
                }
                .onFailure { showPostcardError(R.string.postcard_no_group, it) }
        }
    }

    private fun onGroupSelected() {
        val group = groups.getOrNull(groupSpinner.selectedItemPosition)
        selectableMembers = group?.members?.filter { it.uid != repository.currentUid }.orEmpty()
        memberSpinner.adapter = spinnerAdapter(selectableMembers.map { it.nickname })
        updateState()
    }

    private fun selectedTargetType(): TargetType =
        if (targetRadioGroup.checkedRadioButtonId == R.id.sendTargetWholeGroup) TargetType.GROUP
        else TargetType.INDIVIDUAL

    private fun currentReceivers(): List<GroupMember> {
        val group = groups.getOrNull(groupSpinner.selectedItemPosition) ?: return emptyList()
        val selectedUid = selectableMembers.getOrNull(memberSpinner.selectedItemPosition)?.uid
        return PostcardSendRule.receivers(group, repository.currentUid, selectedTargetType(), selectedUid)
    }

    /** 입력이 바뀔 때마다 필요 수량 · 안내 문구 · 보내기 버튼 활성화를 다시 계산 */
    private fun updateState() {
        val postcard = owned ?: return

        memberSpinner.isVisible = selectedTargetType() == TargetType.INDIVIDUAL
        ownedCountText.text = getString(R.string.postcard_owned_count, postcard.count)

        val receivers = currentReceivers()
        requiredCountText.text =
            getString(R.string.postcard_required_count, receivers.size, postcard.count)

        val reason = PostcardSendRule.blockReason(postcard.count, receivers, messageInput.text.toString())
        val notice = when {
            groups.isEmpty() -> getString(R.string.postcard_no_group)
            reason == SendBlockReason.NO_RECEIVER -> getString(R.string.postcard_no_receiver)
            reason == SendBlockReason.MESSAGE_TOO_LONG ->
                getString(R.string.postcard_message_too_long, PostcardSendRule.MESSAGE_MAX_LENGTH)
            reason == SendBlockReason.SHORTAGE -> getString(
                R.string.postcard_shortage,
                PostcardSendRule.shortage(postcard.count, receivers.size),
            )
            else -> null
        }
        noticeText.text = notice
        noticeText.isVisible = notice != null

        sendButton.isEnabled = reason == null && !isSending
    }

    private fun send() {
        val postcard = owned ?: return
        val group = groups.getOrNull(groupSpinner.selectedItemPosition) ?: return
        val receivers = currentReceivers()
        val message = messageInput.text.toString().trim()
        if (PostcardSendRule.blockReason(postcard.count, receivers, message) != null) return

        isSending = true
        updateState()

        val request = SendRequest(
            placeId = postcard.placeId,
            group = group,
            receivers = receivers,
            targetType = selectedTargetType(),
            message = message,
        )
        repository.send(request) { result ->
            if (isDestroyed) return@send
            isSending = false
            result
                .onSuccess {
                    Toast.makeText(this, R.string.postcard_send_done, Toast.LENGTH_SHORT).show()
                    setResult(RESULT_OK)
                    finish()
                }
                .onFailure {
                    showPostcardError(R.string.postcard_send_failed, it)
                    // 다른 기기에서 수량이 바뀌었을 수 있으므로 보유 수량을 다시 읽는다.
                    loadOwned(postcard.placeId)
                }
        }
    }

    private fun spinnerAdapter(items: List<String>): ArrayAdapter<String> =
        ArrayAdapter(this, android.R.layout.simple_spinner_item, items).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }

    private fun onSelected(action: () -> Unit) = object : AdapterView.OnItemSelectedListener {
        override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = action()
        override fun onNothingSelected(parent: AdapterView<*>?) = action()
    }

    private fun closeWithNotFound() {
        Toast.makeText(this, R.string.postcard_not_found, Toast.LENGTH_SHORT).show()
        finish()
    }

    companion object {
        /** A 화면에서 넘겨줄 장소(엽서) ID */
        const val EXTRA_PLACE_ID = "placeId"
        const val EXTRA_FROM_ALBUM = "fromAlbum"

        /** 그룹 방에서 넘겨줄 그룹 ID(초대 코드). 전송 화면에서 이 그룹을 미리 선택 */
        const val EXTRA_GROUP_ID = "groupId"
        fun intent(context: Context, placeId: String): Intent =
            Intent(context, SendPostcardActivity::class.java).putExtra(EXTRA_PLACE_ID, placeId)
    }
}
