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
import android.net.Uri
import com.jupjup.app.databinding.ActivitySendPostcardBinding
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.ImageView
import com.jupjup.app.GroupDetailActivity.Companion.EXTRA_GROUP_ID
import com.jupjup.app.databinding.ViewPostcardTicketBinding
import com.jupjup.app.databinding.ViewPostcardScrapBinding
import com.jupjup.app.databinding.ViewPostcardPosterBinding
/**
 * 엽서 보내기 (기획서 4-4). 개인 전송 / 그룹 전체 전송 / 수량 부족을 한 화면의 상태로 처리한다.
 *
 * 진입: A의 '보유 엽서 상세' 화면에서 `startActivity(SendPostcardActivity.intent(this, placeId))`
 */
class SendPostcardActivity : AppCompatActivity() {

    private val repository = PostcardRepository.instance
    private val fromAlbum: Boolean
        get() = intent.getBooleanExtra(EXTRA_FROM_ALBUM, false)
    private val fixedGroupId: String?
        get() = intent.getStringExtra(EXTRA_GROUP_ID)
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
    private lateinit var binding: ActivitySendPostcardBinding
    private var selectedPhotoUri: Uri? = null

    private var selectedDesignId = "ticket"
    private lateinit var previewPhoto: ImageView
    private lateinit var previewMessage: TextView

    private val pickPhoto = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri
            updatePreviewPhoto()
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySendPostcardBinding.inflate(layoutInflater)
        setContentView(binding.root)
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

        showPostcardDesign("ticket")

        binding.designGroup.setOnCheckedChangeListener { _, checkedId ->
            val designId = when (checkedId) {
                binding.designScrap.id -> "scrap"
                binding.designPoster.id -> "poster"
                else -> "ticket"
            }
            showPostcardDesign(designId)
        }

        binding.sendMessageInput.doAfterTextChanged { text ->
            previewMessage.text = text?.toString().orEmpty()
            updateState()
        }

        binding.pickPhotoButton.setOnClickListener {
            pickPhoto.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        val placeId = intent.getStringExtra(EXTRA_PLACE_ID)
        if (placeId == null) {
            closeWithNotFound()
            return
        }

        groupSpinner.onItemSelectedListener = onSelected { onGroupSelected() }
        memberSpinner.onItemSelectedListener = onSelected { updateState() }
        targetRadioGroup.setOnCheckedChangeListener { _, _ -> updateState() }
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
                    binding.sendPlaceThumbnail.setImageResource(
                        PostcardImages.forPlace(postcard.placeId) ?: R.drawable.postcard_placeholder
                    )
                    showPostcardDesign(selectedDesignId)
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
                        binding.sendPlaceThumbnail.setImageResource(
                            PostcardImages.forPlace(postcard.placeId) ?: R.drawable.postcard_placeholder
                        )
                        showPostcardDesign(selectedDesignId)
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
        val groupId = fixedGroupId
        groupSpinner.isEnabled = groupId == null
        repository.loadGroups { result ->
            if (isDestroyed || isFinishing) return@loadGroups
            result
                .onSuccess { list ->
                    groups = if(groupId == null)
                        list
                    else
                        list.filter { it.id == groupId}
                    if(groupId != null && groups.isEmpty()){
                        Toast.makeText(this,"이 그룹에 엽서를 보낼 수 없어요. 그룹 목록을 다시 확인해 주세요.", Toast.LENGTH_SHORT).show()
                        finish()
                        return@onSuccess
                    }
                    groupSpinner.adapter = spinnerAdapter(groups.map { it.name })
                    if(groups.isNotEmpty()){
                        groupSpinner.setSelection(0,false)
                    }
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
            designId = selectedDesignId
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
        const val EXTRA_FIXED_GROUP_ID = "fixedGroupId"

        /** 그룹 방에서 넘겨줄 그룹 ID(초대 코드). 전송 화면에서 이 그룹을 미리 선택 */
        const val EXTRA_GROUP_ID = "groupId"
        fun intent(context: Context, placeId: String): Intent =
            Intent(context, SendPostcardActivity::class.java).putExtra(EXTRA_PLACE_ID, placeId)
    }

    private fun updatePreviewPhoto() {
        if (!::previewPhoto.isInitialized) return

        val customPhoto = selectedPhotoUri
        val defaultPhoto = owned?.let { PostcardImages.forPlace(it.placeId) }

        when {
            customPhoto != null -> previewPhoto.setImageURI(customPhoto)
            defaultPhoto != null -> previewPhoto.setImageResource(defaultPhoto)
            else -> previewPhoto.setImageResource(R.drawable.postcard_placeholder)
        }
    }
    private fun showPostcardDesign(designId: String) {
        selectedDesignId = designId

        val container = binding.designPreviewContainer
        container.removeAllViews()

        val placeName = owned?.placeName.orEmpty()

        when (designId) {
            "scrap" -> {
                val card = ViewPostcardScrapBinding.inflate(layoutInflater, container, true)
                card.postcardPlace.text = placeName
                previewPhoto = card.postcardPhoto
                previewMessage = card.postcardMessage
            }

            "poster" -> {
                val card = ViewPostcardPosterBinding.inflate(layoutInflater, container, true)
                card.postcardPlace.text = placeName
                previewPhoto = card.postcardPhoto
                previewMessage = card.postcardMessage
            }

            else -> {
                val card = ViewPostcardTicketBinding.inflate(layoutInflater, container, true)
                card.postcardPlace.text = placeName
                previewPhoto = card.postcardPhoto
                previewMessage = card.postcardMessage
            }
        }

        previewMessage.text = binding.sendMessageInput.text.toString()
        updatePreviewPhoto()
    }
}
