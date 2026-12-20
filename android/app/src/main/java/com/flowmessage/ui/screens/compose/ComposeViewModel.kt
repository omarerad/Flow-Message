package com.flowmessage.ui.screens.compose

import android.content.Context
import androidx.annotation.StringRes
import com.flowmessage.R
import com.flowmessage.system.AppLocales
import dagger.hilt.android.qualifiers.ApplicationContext
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.DeviceContact
import com.flowmessage.data.model.LinkPreviewData
import com.flowmessage.data.model.PendingAttachment
import com.flowmessage.data.model.ProfileField
import com.flowmessage.data.model.ProfileMessageFormat
import com.flowmessage.data.model.sharingMessage
import com.flowmessage.data.model.SimCardInfo
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.SmsFeedbackBatch
import com.flowmessage.data.model.attachmentFeedback
import com.flowmessage.data.repository.LinkPreviewRepository
import com.flowmessage.data.repository.ScheduledSmsRepository
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.AttachmentStager
import com.flowmessage.system.MmsCapabilities
import com.flowmessage.system.SharedContact
import com.flowmessage.ui.navigation.Route
import com.flowmessage.util.BlocklistUtils
import com.flowmessage.util.DateFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

data class RecipientItem(
    val id: String,
    val name: String? = null,
    val phoneNumber: String,
    val normalizedPhone: String,
    val photoUri: String? = null,
    val avatarBg: String? = null
)

data class RecipientSuggestion(
    val id: String,
    val title: String,
    val subtitle: String,
    val photoUri: String? = null,
    val avatarBg: String? = null
)

enum class ComposeToastKind {
    INFO,
    SEND,
    CLOCK,
    WARNING,
    ERROR
}

sealed interface ComposeUiEvent {
    data class ShowToast(val message: String, val kind: ComposeToastKind = ComposeToastKind.INFO) : ComposeUiEvent
    data class NavigateToChat(val threadId: String, val sentMessageId: String? = null) : ComposeUiEvent
    data object NavigateBack : ComposeUiEvent
}

data class ComposeUiState(
    val recipients: List<RecipientItem> = emptyList(),
    val recipientInput: String = "",
    val inputText: String = "",
    val suggestions: List<RecipientSuggestion> = emptyList(),
    val typingLinkPreview: LinkPreviewData? = null,
    val simCards: List<SimCardInfo> = emptyList(),
    val activeSim: Int = 1,
    val isSending: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val pendingAttachments: List<PendingAttachment> = emptyList(),
    val subjectText: String = "",
    val isSubjectExpanded: Boolean = false,
    val isStagingMedia: Boolean = false,
    val mmsCapabilities: MmsCapabilities = MmsCapabilities(isSupported = true)
) {
    val totalRecipientsCount: Int
        get() = recipients.size + if (recipientInput.trim().isNotEmpty()) 1 else 0

    val isMmsMode: Boolean
        get() = pendingAttachments.isNotEmpty() ||
            subjectText.isNotBlank() ||
            (totalRecipientsCount > 1 && settings.mmsGroupMessaging)

    val effectiveMmsSizeLimitBytes: Int
        get() {
            val carrier = mmsCapabilities.maxMessageSizeBytes.coerceAtLeast(100_000)
            return if (settings.mmsMaxSizeKb > 0) minOf(settings.mmsMaxSizeKb * 1024, carrier) else carrier
        }

    val totalPendingMmsBytes: Long
        get() = pendingAttachments.sumOf { it.sizeBytes } +
            inputText.trim().toByteArray().size +
            subjectText.trim().toByteArray().size

    val isSendEnabled: Boolean
        get() = !isSending && !isStagingMedia && totalRecipientsCount > 0 &&
            (inputText.trim().isNotEmpty() || pendingAttachments.isNotEmpty() || subjectText.trim().isNotEmpty())
}

private data class ComposeInputs(
    val recipients: List<RecipientItem>,
    val recipientInput: String,
    val inputText: String,
    val activeSim: Int,
    val isSending: Boolean,
    val deviceContacts: List<DeviceContact>,
    val simCards: List<SimCardInfo>,
    val typingLinkPreview: LinkPreviewData?,
    val pendingAttachments: List<PendingAttachment>,
    val subjectText: String,
    val isSubjectExpanded: Boolean?,
    val isStagingMedia: Boolean,
    val mmsCapabilities: MmsCapabilities
)

@OptIn(FlowPreview::class)
@HiltViewModel
class ComposeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    private val smsRepository: SmsRepository,
    private val scheduledSmsRepository: ScheduledSmsRepository,
    private val settingsRepository: SettingsRepository,
    private val linkPreviewRepository: LinkPreviewRepository,
    private val hapticController: HapticController,
    private val attachmentStager: AttachmentStager
) : ViewModel() {
    private fun localizedString(@StringRes id: Int, vararg args: Any): String =
        AppLocales.localizedContext(context).getString(id, *args)

    private val route = savedStateHandle.toRoute<Route.Compose>()

    private val recipients = MutableStateFlow<List<RecipientItem>>(emptyList())
    private val recipientInput = MutableStateFlow("")
    private val inputText = MutableStateFlow(route.prefillText.orEmpty())
    private val activeSim = MutableStateFlow(1)
    private val isSending = MutableStateFlow(false)
    private val deviceContacts = MutableStateFlow<List<DeviceContact>>(emptyList())
    private val simCards = MutableStateFlow<List<SimCardInfo>>(emptyList())
    private val typingLinkPreview = MutableStateFlow<LinkPreviewData?>(null)
    private val pendingAttachments = MutableStateFlow<List<PendingAttachment>>(emptyList())
    private val subjectText = MutableStateFlow("")
    private val isSubjectExpanded = MutableStateFlow<Boolean?>(null)
    private val isStagingMedia = MutableStateFlow(false)
    private val mmsCapabilities = MutableStateFlow(MmsCapabilities(isSupported = true))

    private val _events = MutableSharedFlow<ComposeUiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ComposeUiEvent> = _events.asSharedFlow()

    private val mmsInputsFlow = combine(
        pendingAttachments,
        subjectText,
        isSubjectExpanded,
        isStagingMedia,
        mmsCapabilities
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        arrayOf<Any?>(
            values[0] as List<PendingAttachment>,
            values[1] as String,
            values[2] as Boolean?,
            values[3] as Boolean,
            values[4] as MmsCapabilities
        )
    }

    private val inputsFlow = combine(
        combine(recipients, recipientInput, inputText, activeSim, isSending) { rec, recIn, txt, sim, sending ->
            arrayOf<Any?>(rec, recIn, txt, sim, sending)
        },
        combine(deviceContacts, simCards, typingLinkPreview) { contacts, sims, preview ->
            arrayOf<Any?>(contacts, sims, preview)
        },
        mmsInputsFlow
    ) { left, right, mms ->
        @Suppress("UNCHECKED_CAST")
        ComposeInputs(
            recipients = left[0] as List<RecipientItem>,
            recipientInput = left[1] as String,
            inputText = left[2] as String,
            activeSim = left[3] as Int,
            isSending = left[4] as Boolean,
            deviceContacts = right[0] as List<DeviceContact>,
            simCards = right[1] as List<SimCardInfo>,
            typingLinkPreview = right[2] as LinkPreviewData?,
            pendingAttachments = mms[0] as List<PendingAttachment>,
            subjectText = mms[1] as String,
            isSubjectExpanded = mms[2] as Boolean?,
            isStagingMedia = mms[3] as Boolean,
            mmsCapabilities = mms[4] as MmsCapabilities
        )
    }

    val uiState: StateFlow<ComposeUiState> = combine(
        smsRepository.observeConversations(),
        settingsRepository.settings,
        inputsFlow
    ) { conversations, settings, inputs ->
        val suggestions = buildSuggestions(
            query = inputs.recipientInput.trim(),
            selectedRecipients = inputs.recipients,
            deviceContacts = inputs.deviceContacts,
            conversations = conversations
        )
        ComposeUiState(
            recipients = inputs.recipients,
            recipientInput = inputs.recipientInput,
            inputText = inputs.inputText,
            suggestions = suggestions,
            typingLinkPreview = if (settings.showLinkPreviews) inputs.typingLinkPreview else null,
            simCards = inputs.simCards,
            activeSim = inputs.activeSim,
            isSending = inputs.isSending,
            settings = settings,
            pendingAttachments = inputs.pendingAttachments,
            subjectText = if (inputs.isSubjectExpanded == false) "" else inputs.subjectText,
            isSubjectExpanded = inputs.isSubjectExpanded ?: settings.mmsShowSubjectField,
            isStagingMedia = inputs.isStagingMedia,
            mmsCapabilities = inputs.mmsCapabilities
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ComposeUiState(inputText = route.prefillText.orEmpty())
    )

    init {
        viewModelScope.launch {
            val contacts = runCatching { smsRepository.getDeviceContacts() }.getOrDefault(emptyList())
            deviceContacts.value = contacts
            val sims = runCatching { smsRepository.getSimCards() }.getOrDefault(emptyList())
            simCards.value = sims
            val subId = sims.firstOrNull { (it.slotIndex + 1) == activeSim.value }?.subId ?: -1
            mmsCapabilities.value = runCatching { smsRepository.getMmsCapabilities(subId) }
                .getOrDefault(MmsCapabilities(isSupported = true))

            val prefillRecipient = route.prefillRecipient?.trim()
            if (!prefillRecipient.isNullOrEmpty()) {
                addRecipientInternal(
                    nameOrPhone = prefillRecipient,
                    explicitPhone = null,
                    photoUri = null,
                    avatarBg = null,
                    contacts = contacts,
                    emitFeedback = false
                )
            }
        }

        viewModelScope.launch {
            inputText
                .map { text -> linkPreviewRepository.extractUrls(text).firstOrNull() }
                .distinctUntilChanged()
                .debounce(250L)
                .collect { url ->
                    if (url != null && uiState.value.settings.showLinkPreviews) {
                        typingLinkPreview.value = runCatching { linkPreviewRepository.getLinkPreview(url) }.getOrNull()
                    } else {
                        typingLinkPreview.value = null
                    }
                }
        }
    }

    private fun buildSuggestions(
        query: String,
        selectedRecipients: List<RecipientItem>,
        deviceContacts: List<DeviceContact>,
        conversations: List<Conversation>
    ): List<RecipientSuggestion> {
        if (query.isEmpty()) return emptyList()
        val selectedNorms = selectedRecipients.mapTo(HashSet()) { it.normalizedPhone.lowercase(Locale.US) }

        val fromContacts = deviceContacts.mapNotNull { dc ->
            val phone = dc.phoneNumber?.trim().orEmpty()
            if (phone.isEmpty()) return@mapNotNull null
            val matches = dc.name.contains(query, ignoreCase = true) || phone.contains(query, ignoreCase = true)
            if (!matches) return@mapNotNull null
            val norm = BlocklistUtils.normalizePhoneNumber(phone).lowercase(Locale.US)
            if (norm in selectedNorms) return@mapNotNull null
            RecipientSuggestion(
                id = "dev-${dc.id}",
                title = dc.name.ifBlank { phone },
                subtitle = phone,
                photoUri = dc.photoUri,
                avatarBg = "#3B82F6"
            )
        }

        val fromConversations = conversations.mapNotNull { c ->
            val phone = (c.phoneNumber ?: c.subtitle ?: c.title).trim()
            val matches = c.title.contains(query, ignoreCase = true) ||
                phone.contains(query, ignoreCase = true)
            if (!matches || phone.isEmpty()) return@mapNotNull null
            val norm = BlocklistUtils.normalizePhoneNumber(phone).lowercase(Locale.US)
            if (norm in selectedNorms) return@mapNotNull null
            RecipientSuggestion(
                id = "conv-${c.id}",
                title = c.title.ifBlank { phone },
                subtitle = phone,
                photoUri = c.photoUri,
                avatarBg = c.avatarBg ?: "#10B981"
            )
        }

        val seenTitles = HashSet<String>()
        return (fromContacts + fromConversations).filter { suggestion ->
            seenTitles.add(suggestion.title.lowercase(Locale.US))
        }
    }

    fun onInputTextChange(text: String) {
        inputText.value = text
    }

    fun onRecipientTextChange(text: String) {
        if (text.contains(',') || text.contains(';') || text.contains('\n')) {
            val parts = text.split(',', ';', '\n')
            parts.forEach { part ->
                val trimmed = part.trim()
                if (trimmed.isNotEmpty()) {
                    addRecipient(trimmed)
                }
            }
            recipientInput.value = ""
        } else {
            recipientInput.value = text
        }
    }

    fun commitRecipientInput() {
        val trimmed = recipientInput.value.trim()
        if (trimmed.isNotEmpty()) {
            addRecipient(trimmed)
        }
    }

    fun removeLastRecipientIfInputEmpty() {
        if (recipientInput.value.isEmpty() && recipients.value.isNotEmpty()) {
            removeRecipient(recipients.value.last().id)
        }
    }

    fun addRecipient(
        nameOrPhone: String,
        explicitPhone: String? = null,
        photoUri: String? = null,
        avatarBg: String? = null
    ): Boolean {
        return addRecipientInternal(
            nameOrPhone = nameOrPhone,
            explicitPhone = explicitPhone,
            photoUri = photoUri,
            avatarBg = avatarBg,
            contacts = deviceContacts.value,
            emitFeedback = true
        )
    }

    private fun addRecipientInternal(
        nameOrPhone: String,
        explicitPhone: String?,
        photoUri: String?,
        avatarBg: String?,
        contacts: List<DeviceContact>,
        emitFeedback: Boolean
    ): Boolean {
        val cleanPhone = (explicitPhone ?: nameOrPhone).trim()
        val norm = BlocklistUtils.normalizePhoneNumber(cleanPhone)
        if (norm.length < 3) {
            if (emitFeedback) {
                hapticController.feedback(HapticAction.INVALID_PHONE)
                _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.feedback_recipient_invalid), ComposeToastKind.ERROR))
            }
            return false
        }

        val alreadyExists = recipients.value.any {
            it.normalizedPhone.equals(norm, ignoreCase = true)
        }
        if (alreadyExists) {
            if (emitFeedback) {
                hapticController.error()
                _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.feedback_recipient_already_added, nameOrPhone), ComposeToastKind.INFO))
            }
            return false
        }

        var matchedName = if (!explicitPhone.isNullOrBlank()) nameOrPhone else null
        var matchedPhoto = photoUri
        if (matchedName == null) {
            val contactMatch = contacts.firstOrNull {
                !it.phoneNumber.isNullOrBlank() && BlocklistUtils.normalizePhoneNumber(it.phoneNumber) == norm
            }
            if (contactMatch != null) {
                matchedName = contactMatch.name
                matchedPhoto = matchedPhoto ?: contactMatch.photoUri
            }
        }

        val newItem = RecipientItem(
            id = "rec-${UUID.randomUUID()}",
            name = matchedName,
            phoneNumber = cleanPhone,
            normalizedPhone = norm,
            photoUri = matchedPhoto,
            avatarBg = avatarBg ?: "#3B82F6"
        )
        if (emitFeedback) hapticController.tick()
        recipients.update { it + newItem }
        recipientInput.value = ""
        return true
    }

    fun removeRecipient(id: String) {
        hapticController.tick()
        recipients.update { list -> list.filterNot { it.id == id } }
    }

    fun selectSim(slot: Int) {
        activeSim.value = slot
        hapticController.feedback(HapticAction.RADIO_SELECTION)
        viewModelScope.launch {
            val subId = simCards.value.firstOrNull { (it.slotIndex + 1) == slot }?.subId ?: -1
            mmsCapabilities.value = runCatching { smsRepository.getMmsCapabilities(subId) }
                .getOrDefault(MmsCapabilities(isSupported = true))
        }
        _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.feedback_switched_sim, slot), ComposeToastKind.INFO))
    }

    fun createCameraCaptureUri(): Uri = attachmentStager.createCameraCaptureTarget().first

    fun addAttachments(uris: List<Uri>, action: HapticAction? = null) {
        if (uris.isEmpty() || isStagingMedia.value) return
        val slot = activeSim.value
        val subId = simCards.value.firstOrNull { (it.slotIndex + 1) == slot }?.subId ?: -1
        val settings = uiState.value.settings
        isStagingMedia.value = true
        viewModelScope.launch {
            val res = attachmentStager.stageUris(
                uris = uris,
                existingAttachments = pendingAttachments.value,
                subId = subId,
                settings = settings
            )
            isStagingMedia.value = false
            res.onSuccess { staged ->
                pendingAttachments.update { it + staged.map { s -> s.attachment } }
                hapticController.feedback(action ?: attachmentFeedback(staged.map { it.attachment }))
                val warning = staged.firstNotNullOfOrNull { it.warning }
                if (warning != null) {
                    _events.tryEmit(ComposeUiEvent.ShowToast(warning, ComposeToastKind.WARNING))
                }
            }.onFailure { err ->
                hapticController.feedback(HapticAction.UNSUPPORTED_FILE)
                _events.tryEmit(ComposeUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_attach_media_failed), ComposeToastKind.ERROR))
            }
        }
    }

    suspend fun loadShareContacts() = smsRepository.getDeviceContacts(includeAllNumbers = true)

    suspend fun saveProfileMessageFormat(format: ProfileMessageFormat) {
        settingsRepository.updateSettings { it.copy(profileMessageFormat = format) }
    }

    suspend fun insertProfileInfo(fields: Set<ProfileField>, basicOnly: Boolean): String? {
        val settings = settingsRepository.getSettings()
        val profile = settings.userProfile
        val available = if (basicOnly) ProfileField.basic else ProfileField.entries.toSet()
        if (available.none { it.value(profile).isNotBlank() }) {
            return "No information added yet. Add your details to your Profile first."
        }
        val message = profile.sharingMessage(settings.profileMessageFormat, fields)
        if (message.isEmpty()) return "Please select at least one detail to share."
        return if (appendSharedText(message)) null else "Shorten the draft before adding your info"
    }

    fun appendSharedText(text: String): Boolean {
        val draft = listOf(inputText.value.trimEnd(), text).filter(String::isNotEmpty).joinToString("\n\n")
        if (draft.length > 1000) return false
        onInputTextChange(draft)
        return true
    }

    fun addContactVCard(contact: SharedContact): Boolean {
        if (isStagingMedia.value || !mmsCapabilities.value.isSupported) return false
        isStagingMedia.value = true
        viewModelScope.launch {
            try {
                attachmentStager.stageContactVCard(contact).onSuccess { vcard ->
                    pendingAttachments.update { it + vcard }
                    hapticController.feedback(HapticAction.GENERATE_VCARD)
                }.onFailure { err ->
                    hapticController.error()
                    _events.tryEmit(ComposeUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_attach_contact_failed), ComposeToastKind.ERROR))
                }
            } finally {
                isStagingMedia.value = false
            }
        }
        return true
    }

    fun replaceContactWithText(attachmentId: String) {
        val text = pendingAttachments.value.firstOrNull { it.id == attachmentId }?.contactText ?: return
        if (appendSharedText(text)) {
            removeAttachment(attachmentId)
        } else {
            _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.feedback_shorten_to_add_contact)))
        }
    }

    fun removeAttachment(id: String) {
        hapticController.feedback(HapticAction.REMOVE_ATTACHMENT)
        val target = pendingAttachments.value.firstOrNull { it.id == id }
        pendingAttachments.update { list -> list.filterNot { it.id == id } }
        if (target != null) {
            attachmentStager.removeStagedAttachment(target)
        }
    }

    fun onSubjectTextChange(text: String) {
        subjectText.value = text
    }

    fun toggleSubjectExpanded() {
        hapticController.tick()
        isSubjectExpanded.value = !uiState.value.isSubjectExpanded
    }

    private fun collectTargetRecipients(): List<RecipientItem> {
        val list = recipients.value.toMutableList()
        val pending = recipientInput.value.trim()
        if (pending.isNotEmpty()) {
            val norm = BlocklistUtils.normalizePhoneNumber(pending)
            if (norm.length >= 3 && list.none { it.normalizedPhone.equals(norm, ignoreCase = true) }) {
                list.add(
                    RecipientItem(
                        id = "pending-${System.currentTimeMillis()}",
                        phoneNumber = pending,
                        normalizedPhone = norm
                    )
                )
            }
        }
        return list
    }

    fun sendMessages() {
        if (isSending.value) return
        val targets = collectTargetRecipients()
        val body = inputText.value.trim()
        val attachments = pendingAttachments.value
        val subject = subjectText.value.takeUnless { isSubjectExpanded.value == false }.orEmpty().trim()
        val settings = uiState.value.settings
        val useGroupMms = targets.size > 1 && settings.mmsGroupMessaging
        val shouldSendMms = attachments.isNotEmpty() || subject.isNotEmpty() || useGroupMms

        if (targets.isEmpty() || (body.isEmpty() && !shouldSendMms)) return
        if (shouldSendMms && body.isEmpty() && attachments.isEmpty() && subject.isEmpty()) return

        val slot = activeSim.value
        val subId = simCards.value.firstOrNull { (it.slotIndex + 1) == slot }?.subId ?: -1

        isSending.value = true
        hapticController.feedback(HapticAction.SEND_PRESS)

        viewModelScope.launch {
            if (shouldSendMms) {
                val recipientAddrs = targets.map { it.phoneNumber.ifBlank { it.name.orEmpty() } }
                val res = smsRepository.sendMms(
                    recipients = recipientAddrs,
                    body = body.ifEmpty { null },
                    attachments = attachments,
                    subject = subject.ifEmpty { null },
                    simSlot = slot,
                    subId = subId,
                    threadId = null
                )
                res.onSuccess { sent ->
                    pendingAttachments.value = emptyList()
                    subjectText.value = ""
                    inputText.value = ""
                    if (targets.size == 1) {
                        val singleTid = runCatching {
                            smsRepository.createOrGetThreadId(recipientAddrs.first())
                        }.getOrNull()
                        if (!singleTid.isNullOrBlank()) {
                            _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.feedback_mms_sending), ComposeToastKind.SEND))
                            _events.tryEmit(ComposeUiEvent.NavigateToChat(singleTid, sent.id))
                            return@onSuccess
                        }
                    }
                    _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.feedback_mms_sending), ComposeToastKind.SEND))
                    _events.tryEmit(ComposeUiEvent.NavigateBack)
                }.onFailure { err ->
                    isSending.value = false
                    hapticController.feedback(HapticAction.MESSAGE_SEND_FAILED)
                    _events.tryEmit(ComposeUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_mms_send_failed), ComposeToastKind.ERROR))
                }
                return@launch
            }

            var successCount = 0
            var failCount = 0
            var singleThreadId: String? = null
            var sentMessageId: String? = null

            val batchId = UUID.randomUUID().toString()
            for ((index, target) in targets.withIndex()) {
                val dest = target.phoneNumber.ifBlank { target.name.orEmpty() }
                val threadId = runCatching { smsRepository.createOrGetThreadId(dest) }.getOrNull()
                val sendRes = smsRepository.sendSms(
                    recipientAddress = dest,
                    body = body,
                    simSlot = slot,
                    subId = subId,
                    threadId = threadId,
                    feedbackBatch = SmsFeedbackBatch(batchId, index, targets.size)
                )
                if (sendRes.isSuccess) {
                    successCount++
                    if (threadId != null) singleThreadId = threadId
                    if (targets.size == 1) sentMessageId = sendRes.getOrNull()?.id
                } else {
                    failCount++
                }
            }

            if (successCount > 0 && failCount == 0) {
                if (targets.size == 1 && !singleThreadId.isNullOrBlank()) {
                    _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.feedback_message_sent), ComposeToastKind.SEND))
                    _events.tryEmit(ComposeUiEvent.NavigateToChat(singleThreadId, sentMessageId))
                } else {
                    _events.tryEmit(
                        ComposeUiEvent.ShowToast(localizedString(R.string.feedback_messages_sent, successCount), ComposeToastKind.SEND)
                    )
                    _events.tryEmit(ComposeUiEvent.NavigateBack)
                }
            } else if (successCount > 0) {
                _events.tryEmit(
                    ComposeUiEvent.ShowToast(localizedString(R.string.feedback_messages_partially_sent, successCount, targets.size), ComposeToastKind.WARNING)
                )
                _events.tryEmit(ComposeUiEvent.NavigateBack)
            } else {
                isSending.value = false
                _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.feedback_messages_send_failed), ComposeToastKind.ERROR))
            }
        }
    }

    fun scheduleMessages(scheduledTimeMs: Long) {
        if (isSending.value) return
        val targets = collectTargetRecipients()
        val body = inputText.value.trim()
        if (targets.isEmpty() || body.isEmpty()) return

        val slot = activeSim.value
        val subId = simCards.value.firstOrNull { it.slotIndex + 1 == slot }?.subId ?: -1

        isSending.value = true
        hapticController.click()

        viewModelScope.launch {
            var scheduledCount = 0
            var singleThreadId: String? = null

            val batchId = UUID.randomUUID().toString()
            for ((index, target) in targets.withIndex()) {
                val dest = target.phoneNumber.ifBlank { target.name.orEmpty() }
                val threadId = runCatching { smsRepository.createOrGetThreadId(dest) }
                    .getOrDefault("thread_${System.currentTimeMillis()}")
                val res = scheduledSmsRepository.scheduleSms(
                    conversationId = threadId,
                    recipientAddress = dest,
                    recipientName = target.name,
                    body = body,
                    scheduledTimeMs = scheduledTimeMs,
                    simSlot = slot,
                    subId = subId
                )
                if (res.isSuccess) {
                    scheduledCount++
                    singleThreadId = threadId
                }
            }

            val timeStr = DateFormatter.formatTime(scheduledTimeMs, uiState.value.settings.use24HourTime)
            if (scheduledCount > 0) {
                hapticController.success()
                if (targets.size == 1 && !singleThreadId.isNullOrBlank()) {
                    _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.chat_message_scheduled_for, timeStr), ComposeToastKind.CLOCK))
                    _events.tryEmit(ComposeUiEvent.NavigateToChat(singleThreadId))
                } else {
                    _events.tryEmit(
                        ComposeUiEvent.ShowToast(localizedString(R.string.feedback_scheduled_for_recipients, timeStr, scheduledCount), ComposeToastKind.CLOCK)
                    )
                    _events.tryEmit(ComposeUiEvent.NavigateBack)
                }
            } else {
                isSending.value = false
                hapticController.error()
                _events.tryEmit(ComposeUiEvent.ShowToast(localizedString(R.string.feedback_schedule_failed), ComposeToastKind.ERROR))
            }
        }
    }
}
