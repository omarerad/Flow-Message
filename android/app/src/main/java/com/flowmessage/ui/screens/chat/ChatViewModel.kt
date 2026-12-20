package com.flowmessage.ui.screens.chat

import android.content.Context
import androidx.annotation.StringRes
import com.flowmessage.R
import com.flowmessage.system.AppLocales
import dagger.hilt.android.qualifiers.ApplicationContext
import com.flowmessage.system.withAllowedSenders
import com.flowmessage.util.SearchText

import com.flowmessage.data.model.findConversationForRoute

import com.flowmessage.data.model.ProfileField
import com.flowmessage.data.model.ProfileMessageFormat
import com.flowmessage.data.model.sharingMessage

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.flowmessage.data.model.QuickMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.LinkPreviewData
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.data.model.Note
import com.flowmessage.data.model.PendingAttachment
import com.flowmessage.data.model.ReadOutLoudOption
import com.flowmessage.data.model.ScheduledMessage
import com.flowmessage.data.model.ScheduledMessageStatus
import com.flowmessage.data.model.SimCardInfo
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.attachmentFeedback
import com.flowmessage.data.repository.LinkPreviewRepository
import com.flowmessage.data.repository.NotesRepository
import com.flowmessage.data.repository.ScheduledSmsRepository
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.data.repository.TtsController
import com.flowmessage.system.AttachmentStager
import com.flowmessage.system.MmsCapabilities
import com.flowmessage.system.MmsCapabilityChecker
import com.flowmessage.system.ReplyCapabilityStore
import com.flowmessage.system.ReplyComposerState
import com.flowmessage.system.ReplyEvidenceMessage
import com.flowmessage.system.SharedContact
import com.flowmessage.system.SharedLocation
import com.flowmessage.system.SystemNavigator
import com.flowmessage.ui.navigation.Route
import com.flowmessage.util.BlocklistUtils
import com.flowmessage.util.DateFormatter
import com.flowmessage.util.RecipientAnalysis
import com.flowmessage.util.RecipientUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class ChatToastKind {
    INFO,
    SEND,
    DELETE,
    CLOCK,
    COPY,
    NOTE,
    ERROR
}

sealed interface ChatUiEvent {
    data class ShowToast(val message: String, val kind: ChatToastKind = ChatToastKind.INFO) : ChatUiEvent
    data object NavigateBackAfterDelete : ChatUiEvent
    data class ScrollToBottom(val localSendId: String? = null) : ChatUiEvent
    data object TtsSpeakFailed : ChatUiEvent
}

data class ChatUiState(
    val threadId: String = "",
    val fromCompose: Boolean = false,
    val conversation: Conversation? = null,
    val recipientAnalysis: RecipientAnalysis? = null,
    val invertedMessages: List<Message> = emptyList(),
    val totalMessageCount: Int = 0,
    val hasOtp: Boolean = false,
    val favoriteMessageIds: Set<String> = emptySet(),
    val simCards: List<SimCardInfo> = emptyList(),
    val activeSim: Int = 1,
    val inputText: String = "",
    val typingLinkPreview: LinkPreviewData? = null,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val isSelectionMode: Boolean = false,
    val selectedMessageIds: Set<String> = emptySet(),
    val isSpeakingTts: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val isLoaded: Boolean = false,
    val pendingAttachments: List<PendingAttachment> = emptyList(),
    val subjectText: String = "",
    val isSubjectExpanded: Boolean = false,
    val isSendingMms: Boolean = false,
    val isStagingMedia: Boolean = false,
    val mmsCapabilities: MmsCapabilities = MmsCapabilities(isSupported = true),
    val replyComposer: ReplyComposerState = ReplyComposerState()
) {
    val effectiveMmsSizeLimitBytes: Int
        get() {
            val carrier = mmsCapabilities.maxMessageSizeBytes.coerceAtLeast(100_000)
            return if (settings.mmsMaxSizeKb > 0) {
                minOf(settings.mmsMaxSizeKb * 1024, carrier)
            } else {
                carrier
            }
        }

    val totalPendingMmsBytes: Long
        get() = pendingAttachments.sumOf { it.sizeBytes } +
            inputText.trim().toByteArray().size +
            subjectText.trim().toByteArray().size

    val isMmsMode: Boolean
        get() = pendingAttachments.isNotEmpty() || subjectText.isNotBlank()
}

private data class ChatInputs(
    val inputText: String,
    val isSearchActive: Boolean,
    val searchQuery: String,
    val selectedMessageIds: Set<String>,
    val isSelectionMode: Boolean,
    val selectedSimOverride: Int?,
    val favoriteMessageIds: Set<String>,
    val simCards: List<SimCardInfo>,
    val typingLinkPreview: LinkPreviewData?,
    val isLoaded: Boolean,
    val pendingAttachments: List<PendingAttachment>,
    val subjectText: String,
    val isSubjectExpanded: Boolean?,
    val isSendingMms: Boolean,
    val isStagingMedia: Boolean,
    val mmsCapabilities: MmsCapabilities
)

@OptIn(FlowPreview::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val savedStateHandle: SavedStateHandle,
    private val smsRepository: SmsRepository,
    private val scheduledSmsRepository: ScheduledSmsRepository,
    private val notesRepository: NotesRepository,
    private val settingsRepository: SettingsRepository,
    private val linkPreviewRepository: LinkPreviewRepository,
    private val ttsController: TtsController,
    private val hapticController: HapticController,
    private val smsEventBus: SmsEventBus,
    private val systemNavigator: SystemNavigator,
    private val attachmentStager: AttachmentStager,
    drafts: ChatDrafts,
    private val mmsCapabilityChecker: MmsCapabilityChecker,
    private val replyCapabilityStore: ReplyCapabilityStore,
    val reminders: com.flowmessage.system.MessageReminderManager,
    private val spamDao: com.flowmessage.data.local.SpamMetadataDao,
    private val spamProtection: com.flowmessage.system.SpamProtection
) : ViewModel() {
    private fun localizedString(@StringRes id: Int, vararg args: Any): String =
        AppLocales.localizedContext(context).getString(id, *args)

    private val route = savedStateHandle.toRoute<Route.Chat>()
    private var entrySendId = savedStateHandle.remove<String>("sentMessageId")
    internal fun takeEntrySendId(): String? = entrySendId.also { entrySendId = null }

    val initialThreadId: String = route.threadId
    internal fun spamMetadata(threadId: String) = spamDao.observeThread(threadId)

    internal suspend fun alwaysAllowSender(sender: String, region: String?) {
        settingsRepository.updateSettings { it.withAllowedSenders(listOf(sender), null, region) }
    }

    internal suspend fun reviewSpam(threadId: String, message: Message, address: String?, report: Boolean) {
        if (message.sender != MessageSender.ME && message.dateTimestamp > 0) {
            spamProtection.feedback(message.id, message.dateTimestamp, threadId,
                message.senderAddress ?: address.orEmpty(), report)
        }
    }
    val fromCompose: Boolean = route.fromCompose
    val focusedMessageId: String? = route.focusMessageId ?: route.reminderMessageId
    val focusedMessageTime: Long? = route.focusMessageTime ?: route.reminderMessageTime
    val openedFromReminder = route.reminderMessageId != null

    private val initialCachedConversation = smsRepository.getCachedConversation(initialThreadId)
    private val initialCachedMessages = smsRepository.getCachedMessagesForThread(initialThreadId)
    private val initialCachedFavorites = smsRepository.getCachedFavoriteMessageIds(initialThreadId)
    private val initialCachedSimCards = smsRepository.getCachedSimCards()
    private val initialSettings = settingsRepository.getInitialSettings()
    private val regularMessages = MutableStateFlow(initialCachedMessages.orEmpty())
    private val draft = run {
        val text = savedStateHandle.get<String>("chatDraftText").orEmpty()
        val cursor = savedStateHandle.get<IntArray>("chatDraftSelection")
        val selection = TextRange(
            cursor?.getOrNull(0)?.coerceIn(0, text.length) ?: text.length,
            cursor?.getOrNull(1)?.coerceIn(0, text.length) ?: text.length
        )
        drafts.forThread(initialThreadId, TextFieldValue(text, selection))
    }
    private val inputText = draft.editor
    internal val editorValue = inputText.asStateFlow()
    private var expansionUndo by mutableStateOf<QuickMessageExpansion?>(null)
    internal val isTranslationUndo get() = expansionUndo?.translation == true
    internal fun clearTranslationUndo() {
        if (isTranslationUndo) expansionUndo = null
    }
    internal val canUndoQuickMessage: Boolean get() = expansionUndo != null
    private val isSearchActive = MutableStateFlow(false)
    private val searchQuery = MutableStateFlow("")
    private val isSelectionMode = MutableStateFlow(false)
    private val selectedMessageIds = MutableStateFlow<Set<String>>(emptySet())
    private val selectedSimOverride = MutableStateFlow<Int?>(null)
    private val favoriteMessageIds = MutableStateFlow(initialCachedFavorites.orEmpty())
    private val simCards = MutableStateFlow(initialCachedSimCards.orEmpty())
    private val typingLinkPreview = MutableStateFlow<LinkPreviewData?>(null)
    private val isLoaded = MutableStateFlow(initialCachedMessages != null)
    private val pendingAttachments = draft.attachments
    private val subjectText = draft.subject
    private val isSubjectExpanded = draft.subjectExpanded
    private val isSendingMms = MutableStateFlow(false)
    private val isStagingMedia = MutableStateFlow(false)
    private val mmsCapabilities = MutableStateFlow(MmsCapabilities(isSupported = true))

    private val _events = MutableSharedFlow<ChatUiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ChatUiEvent> = _events.asSharedFlow()

    private val conversationFlow = smsRepository.observeConversations().map { conversations ->
        conversations.findConversationForRoute(initialThreadId)
    }

    private val mmsInputsFlow = combine(
        pendingAttachments,
        subjectText,
        isSubjectExpanded,
        isSendingMms,
        isStagingMedia,
        mmsCapabilities
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        arrayOf<Any?>(
            values[0] as List<PendingAttachment>,
            values[1] as String,
            values[2] as Boolean?,
            values[3] as Boolean,
            values[4] as Boolean,
            values[5] as MmsCapabilities
        )
    }

    private val inputsFlow = combine(
        combine(inputText.map { it.text }.distinctUntilChanged(), isSearchActive, searchQuery, isSelectionMode, selectedMessageIds) { text, search, q, selMode, selIds ->
            arrayOf<Any?>(text, search, q, selMode, selIds)
        },
        combine(selectedSimOverride, favoriteMessageIds, simCards, typingLinkPreview, isLoaded) { sim, favorites, cards, preview, loaded ->
            arrayOf<Any?>(sim, favorites, cards, preview, loaded)
        },
        mmsInputsFlow
    ) { left, right, mms ->
        @Suppress("UNCHECKED_CAST")
        ChatInputs(
            inputText = left[0] as String,
            isSearchActive = left[1] as Boolean,
            searchQuery = left[2] as String,
            isSelectionMode = left[3] as Boolean,
            selectedMessageIds = left[4] as Set<String>,
            selectedSimOverride = right[0] as Int?,
            favoriteMessageIds = right[1] as Set<String>,
            simCards = right[2] as List<SimCardInfo>,
            typingLinkPreview = right[3] as LinkPreviewData?,
            isLoaded = right[4] as Boolean,
            pendingAttachments = mms[0] as List<PendingAttachment>,
            subjectText = mms[1] as String,
            isSubjectExpanded = mms[2] as Boolean?,
            isSendingMms = mms[3] as Boolean,
            isStagingMedia = mms[4] as Boolean,
            mmsCapabilities = mms[5] as MmsCapabilities
        )
    }

    private data class ReplyLookup(val threadId: String, val address: String?, val message: ReplyEvidenceMessage?)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val replyComposer = combine(conversationFlow, regularMessages) { current, messages ->
        val conversation = current ?: initialCachedConversation
        val sms = messages.lastOrNull { it.sender == MessageSender.THEM && !it.isMms }
        val group = sms != null && messages.any { it.groupRecipients.size > 1 }
        ReplyLookup(
            conversation?.id ?: initialThreadId,
            conversation?.phoneNumber,
            sms?.takeUnless { group }?.let { ReplyEvidenceMessage(it.id, it.dateTimestamp, it.text) }
        )
    }.distinctUntilChanged().flowOn(Dispatchers.Default)
        .flatMapLatest { replyCapabilityStore.observe(it.threadId, it.address, it.message) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ReplyComposerState())

    fun setManualReplyOverride(enabled: Boolean) {
        val state = uiState.value
        viewModelScope.launch {
            try {
                replyCapabilityStore.setManualOverride(state.threadId, state.conversation?.phoneNumber, enabled)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_reply_preferences_failed), ChatToastKind.ERROR))
            }
        }
    }

    private val chronologicalTimeline = combine(
        conversationFlow,
        regularMessages,
        scheduledSmsRepository.observeForConversation(initialThreadId),
        settingsRepository.settings
    ) { conversation, loadedMsgs, scheduledList, settings ->
        val baseMsgs = loadedMsgs.ifEmpty { (conversation ?: initialCachedConversation)?.messages.orEmpty() }
        val pendingScheduled = scheduledList
            .filter {
                it.status != ScheduledMessageStatus.SENT &&
                    it.status != ScheduledMessageStatus.DELIVERED &&
                    it.status != ScheduledMessageStatus.CANCELLED
            }
            .map { s -> mapScheduledToMessage(s, settings) }

        (baseMsgs + pendingScheduled).sortedBy { it.dateTimestamp }
    }

    private data class ChatTimeline(val messages: List<Message>, val totalCount: Int, val hasOtp: Boolean)

    private val timeline = combine(chronologicalTimeline, searchQuery.map(String::trim).distinctUntilChanged()) { messages, q ->
        val filtered = if (q.isNotEmpty()) {
            val query = SearchText(q)
            messages.filter { query.matches(it.text) }
        } else {
            messages
        }
        ChatTimeline(filtered.asReversed(), messages.size, messages.any { it.isOtp })
    }

    val uiState: StateFlow<ChatUiState> = combine(
        conversationFlow,
        timeline,
        settingsRepository.settings,
        ttsController.isSpeaking,
        inputsFlow,
        replyComposer
    ) { values ->
        val conversation = (values[0] as Conversation?) ?: initialCachedConversation
        val timeline = values[1] as ChatTimeline
        val settings = values[2] as AppSettings
        val speaking = values[3] as Boolean
        val inputs = values[4] as ChatInputs
        val resolvedAnalysis = conversation?.let { RecipientUtils.resolveRecipientDetails(it) }
            ?: RecipientUtils.resolveRecipientDetails(initialThreadId)

        ChatUiState(
            threadId = conversation?.id ?: initialThreadId,
            fromCompose = fromCompose,
            conversation = conversation,
            recipientAnalysis = resolvedAnalysis,
            invertedMessages = timeline.messages,
            totalMessageCount = timeline.totalCount,
            hasOtp = timeline.hasOtp,
            favoriteMessageIds = inputs.favoriteMessageIds,
            simCards = inputs.simCards,
            activeSim = inputs.selectedSimOverride ?: conversation?.simSlot ?: 1,
            inputText = inputs.inputText,
            typingLinkPreview = if (settings.showLinkPreviews) inputs.typingLinkPreview else null,
            isSearchActive = inputs.isSearchActive,
            searchQuery = inputs.searchQuery,
            isSelectionMode = inputs.isSelectionMode,
            selectedMessageIds = inputs.selectedMessageIds,
            isSpeakingTts = speaking,
            settings = settings,
            isLoaded = inputs.isLoaded,
            pendingAttachments = inputs.pendingAttachments,
            subjectText = if (inputs.isSubjectExpanded == false) "" else inputs.subjectText,
            isSubjectExpanded = inputs.isSubjectExpanded ?: settings.mmsShowSubjectField,
            isSendingMms = inputs.isSendingMms,
            isStagingMedia = inputs.isStagingMedia,
            mmsCapabilities = inputs.mmsCapabilities,
            replyComposer = values[5] as ReplyComposerState
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = run {
            val cachedMsgs = initialCachedMessages.orEmpty()
            val conv = initialCachedConversation
            val analysis = conv?.let { RecipientUtils.resolveRecipientDetails(it) }
                ?: RecipientUtils.resolveRecipientDetails(initialThreadId)
            ChatUiState(
                threadId = conv?.id ?: initialThreadId,
                fromCompose = fromCompose,
                conversation = conv,
                recipientAnalysis = analysis,
                invertedMessages = cachedMsgs.asReversed(),
                totalMessageCount = cachedMsgs.size,
                hasOtp = cachedMsgs.any { it.isOtp },
                favoriteMessageIds = initialCachedFavorites.orEmpty(),
                simCards = initialCachedSimCards.orEmpty(),
                activeSim = conv?.simSlot ?: 1,
                settings = initialSettings,
                isLoaded = initialCachedMessages != null
            )
        }
    )

    init {
        viewModelScope.launch {
            if (initialCachedMessages == null) {
                loadMessages(forceRefresh = false)
            }
        }

        viewModelScope.launch {
            smsRepository.setActiveConversation(initialThreadId)
            smsRepository.markConversationRead(initialThreadId)
        }
        viewModelScope.launch {
            if (initialCachedSimCards == null) {
                simCards.value = runCatching { smsRepository.getSimCards() }.getOrDefault(emptyList())
            }
            if (initialCachedFavorites == null) {
                favoriteMessageIds.value = runCatching { smsRepository.getFavoriteMessageIds(initialThreadId) }.getOrDefault(emptySet())
            }
            refreshMmsCapabilities()
        }

        viewModelScope.launch {
            inputText
                .map { it.text }
                .distinctUntilChanged()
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

        viewModelScope.launch {
            smsEventBus.events.collect { event ->
                val activeId = uiState.value.threadId
                when (event) {
                    is SmsEvent.IncomingSms -> {
                        if (event.threadId == activeId || event.threadId == initialThreadId) {
                            loadMessages(forceRefresh = true)
                            smsRepository.markConversationRead(activeId)
                        }
                    }
                    is SmsEvent.IncomingMms -> {
                        if (event.threadId == activeId || event.threadId == initialThreadId || event.threadId.isBlank()) {
                            loadMessages(forceRefresh = true)
                            if (event.retrievalStatus == MmsRetrievalStatus.SUCCESS) {
                                smsRepository.markConversationRead(activeId)
                            } else if (event.retrievalStatus == MmsRetrievalStatus.FAILED && !event.errorReason.isNullOrBlank()) {
                                _events.tryEmit(ChatUiEvent.ShowToast(event.errorReason, ChatToastKind.ERROR))
                            }
                        }
                    }
                    is SmsEvent.MessageStatusChanged -> {
                        regularMessages.update { list ->
                            list.map { msg ->
                                if (msg.id == event.id || (event.nativeId != null && msg.id == event.nativeId)) {
                                    msg.copy(status = event.status)
                                } else {
                                    msg
                                }
                            }
                        }
                    }
                    is SmsEvent.ScheduledMessageSent -> {
                        if (event.item.conversationId == activeId || event.item.conversationId == initialThreadId) {
                            loadMessages(forceRefresh = true)
                        }
                    }
                    is SmsEvent.MessageDeletedFromNotification -> {
                        if (event.threadId == activeId || event.threadId == initialThreadId) {
                            regularMessages.update { list -> list.filterNot { it.id == event.msgId } }
                        }
                    }
                    is SmsEvent.MessagesMovedToTrash -> {
                        if (event.threadId == activeId || event.threadId == initialThreadId) {
                            regularMessages.update { list -> list.filterNot { it.id in event.messageIds } }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun onScreenResumed() {
        viewModelScope.launch {
            smsRepository.setActiveConversation(uiState.value.threadId)
            smsRepository.markConversationRead(uiState.value.threadId)
        }
    }

    fun onScreenPaused() {
        viewModelScope.launch {
            smsRepository.setActiveConversation(null)
        }
    }

    private suspend fun loadMessages(forceRefresh: Boolean = false) {
        val beforeLoad = regularMessages.value.associateBy { it.id }
        val loaded = try {
            smsRepository.getMessagesForThread(initialThreadId, forceRefresh = forceRefresh)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            regularMessages.value
        }
        regularMessages.update { previous ->
            val local = previous.filter { it.localSendId != null }.associateBy { it.id }
            if (local.isEmpty()) return@update loaded
            val loadedIds = loaded.mapTo(HashSet()) { it.id }
            loaded.map { message ->
                local[message.id]?.let {
                    val current = if (beforeLoad[message.id]?.status != it.status) it else message
                    current.copy(localSendId = it.localSendId, localContactText = it.localContactText)
                } ?: message
            } + local.values.filter {
                it.id !in loadedIds && (it.id.startsWith("pending-") || beforeLoad[it.id] != it)
            }
        }
        isLoaded.value = true
    }

    internal fun messagePreviewUrl(text: String): String? =
        if (SharedLocation.fromMessage(text) == null) linkPreviewRepository.extractUrls(text).firstOrNull()
        else null

    internal fun cachedMessageLinkPreview(url: String): LinkPreviewData? =
        linkPreviewRepository.getCachedLinkPreview(url)

    internal suspend fun loadMessageLinkPreview(url: String): LinkPreviewData? =
        try {
            linkPreviewRepository.getLinkPreview(url)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }

    private fun mapScheduledToMessage(s: ScheduledMessage, settings: AppSettings): Message {
        val timeStr = DateFormatter.formatTime(s.scheduledTime, settings.use24HourTime)
        val dateStr = DateFormatter.formatDate(s.scheduledTime, settings.dateFormat)
        val mappedStatus = when (s.status) {
            ScheduledMessageStatus.SENDING -> MessageStatus.SENDING
            ScheduledMessageStatus.FAILED -> MessageStatus.FAILED
            ScheduledMessageStatus.MISSED -> MessageStatus.MISSED
            else -> MessageStatus.SCHEDULED
        }
        return Message(
            id = s.id,
            sender = MessageSender.ME,
            text = s.messageBody,
            timestamp = timeStr,
            dateTimestamp = s.scheduledTime,
            dateLabel = "SCHEDULED: $dateStr, $timeStr",
            simSlot = s.simSlot,
            status = mappedStatus,
            isScheduled = true,
            scheduledTime = s.scheduledTime,
            scheduledId = s.id,
            scheduledStatus = s.status,
            lastError = s.lastError,
            attemptCount = s.attemptCount
        )
    }

    private fun onInputTextChange(text: String) {
        updateEditorValue(TextFieldValue(text, TextRange(text.length)))
    }

    internal fun updateTranslation(change: (com.flowmessage.data.model.TranslationOptions) -> com.flowmessage.data.model.TranslationOptions) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(translation = change(it.translation)) } }
    }

    internal fun replaceTranslation(original: String, translated: String) {
        if (inputText.value.text != original || translated.isBlank()) return
        storeEditorValue(TextFieldValue(translated, TextRange(translated.length)))
        expansionUndo = QuickMessageExpansion(0, translated, original, translation = true)
    }

    internal fun updateEditorValue(value: TextFieldValue) {
        expansionUndo = expansionUndo?.afterEdit(inputText.value.text, value.text)
        storeEditorValue(value)
    }

    private fun storeEditorValue(value: TextFieldValue) {
        inputText.value = value
        // Keep instance-state payload bounded. The live draft retains the complete editor value.
        savedStateHandle["chatDraftText"] = value.text.take(16_000)
        savedStateHandle["chatDraftSelection"] = intArrayOf(value.selection.start, value.selection.end)
    }

    internal fun commitQuickMessageSpace(): Boolean {
        val settings = uiState.value.settings
        if (!settings.textShortcutsEnabled || settings.quickMessages.isEmpty()) return false
        val (next, edit) = expandQuickMessage(inputText.value, settings.quickMessages) ?: return false
        storeEditorValue(next)
        expansionUndo = edit
        return true
    }

    internal fun insertSavedQuickMessage(message: QuickMessage) {
        if (message.message.isNotEmpty()) updateEditorValue(insertQuickMessage(inputText.value, message.message))
    }

    internal fun undoQuickMessage() {
        val edit = expansionUndo ?: return
        val value = edit.undo(inputText.value) ?: return
        expansionUndo = null
        storeEditorValue(value)
    }

    fun toggleSearch(active: Boolean) {
        isSearchActive.value = active
        if (!active) searchQuery.value = ""
    }

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun selectSim(slot: Int) {
        val threadId = uiState.value.threadId
        selectedSimOverride.value = slot
        hapticController.feedback(HapticAction.RADIO_SELECTION)
        viewModelScope.launch {
            smsRepository.setSimSlot(threadId, slot)
        }
        refreshMmsCapabilities()
        _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_switched_sim, slot), ChatToastKind.INFO))
    }

    private fun refreshMmsCapabilities() {
        viewModelScope.launch {
            val slot = selectedSimOverride.value ?: uiState.value.activeSim
            val subId = uiState.value.simCards.firstOrNull { (it.slotIndex + 1) == slot }?.subId ?: -1
            mmsCapabilities.value = runCatching { smsRepository.getMmsCapabilities(subId) }
                .getOrDefault(MmsCapabilities(isSupported = true))
        }
    }

    fun createCameraCaptureUri(): Uri = attachmentStager.createCameraCaptureTarget().first

    fun addAttachments(uris: List<Uri>, action: HapticAction? = null) {
        if (uris.isEmpty()) return
        val slot = selectedSimOverride.value ?: uiState.value.activeSim
        val subId = uiState.value.simCards.firstOrNull { (it.slotIndex + 1) == slot }?.subId ?: -1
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
            res.onSuccess { stagedList ->
                pendingAttachments.update { it + stagedList.map { s -> s.attachment } }
                hapticController.feedback(action ?: attachmentFeedback(stagedList.map { it.attachment }))
                val firstWarning = stagedList.firstNotNullOfOrNull { it.warning }
                if (firstWarning != null) {
                    _events.tryEmit(ChatUiEvent.ShowToast(firstWarning, ChatToastKind.INFO))
                }
            }.onFailure { err ->
                hapticController.feedback(HapticAction.UNSUPPORTED_FILE)
                _events.tryEmit(ChatUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_attach_file_failed), ChatToastKind.ERROR))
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

        val draft = inputText.value.text
        val separator = when {
            draft.isEmpty() || draft.endsWith("\n\n") -> ""
            draft.endsWith("\n") -> "\n"
            else -> "\n\n"
        }
        onInputTextChange(draft + separator + message)
        return null
    }

    fun addSharedContact(contact: SharedContact, asVCard: Boolean): Boolean {
        if (!asVCard) return appendContactText(contact.asText())
        if (isStagingMedia.value) return false
        isStagingMedia.value = true
        viewModelScope.launch {
            try {
                attachmentStager.stageContactVCard(contact).onSuccess { vcard ->
                    pendingAttachments.update { it + vcard }
                    hapticController.feedback(HapticAction.GENERATE_VCARD)
                }.onFailure { err ->
                    hapticController.error()
                    _events.tryEmit(ChatUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_attach_contact_failed), ChatToastKind.ERROR))
                }
            } finally {
                isStagingMedia.value = false
            }
        }
        return true
    }

    fun replaceContactWithText(attachmentId: String) {
        val contact = pendingAttachments.value.firstOrNull { it.id == attachmentId } ?: return
        val text = contact.contactText ?: return
        if (appendContactText(text)) removeAttachment(attachmentId)
    }

    fun addFailedContactAsText(message: Message) {
        message.localContactText?.let(::appendContactText)
    }

    private fun appendContactText(text: String): Boolean {
        val result = listOf(inputText.value.text.trimEnd(), text).filter(String::isNotEmpty).joinToString("\n\n")
        if (result.length > 1000) {
            _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_shorten_to_add_contact), ChatToastKind.INFO))
            return false
        }
        onInputTextChange(result)
        return true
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

    fun retryMmsDownload(mmsId: String) {
        hapticController.click()
        val slot = selectedSimOverride.value ?: uiState.value.activeSim
        val subId = uiState.value.simCards.firstOrNull { (it.slotIndex + 1) == slot }?.subId ?: -1
        viewModelScope.launch {
            smsRepository.retrieveMms(mmsId, subId)
                .onSuccess {
                    loadMessages(forceRefresh = true)
                    _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_mms_downloading), ChatToastKind.INFO))
                }
                .onFailure { err ->
                    hapticController.error()
                    _events.tryEmit(ChatUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_mms_download_failed), ChatToastKind.ERROR))
                }
        }
    }

    private val retries = mutableSetOf<String>()

    fun resendFailed(id: String) {
        if (isSelectionMode.value || id in retries) return
        val failed = regularMessages.value.firstOrNull { it.id == id } ?: return
        if (failed.sender != MessageSender.ME || failed.status != MessageStatus.FAILED || failed.isScheduled) return
        if (failed.outgoingRecipients.isEmpty() || failed.outgoingRecipients.any { it.isBlank() } ||
            failed.attachments.any { it.uri.isNullOrBlank() }) {
            _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.chat_message_failed), ChatToastKind.ERROR))
            return
        }
        retries.add(id)
        if (sendOutgoing(null, failed) == null) retries.remove(id)
    }

    private fun releaseRetry(retry: Message?) {
        if (retry == null) return
        viewModelScope.launch {
            kotlinx.coroutines.delay(600)
            retries.remove(retry.id)
        }
    }

    fun sendMessage(sharedText: String? = null): String? = sendOutgoing(sharedText, null)

    private fun sendOutgoing(sharedText: String?, retry: Message?): String? {
        if (replyComposer.value.disabled) return null
        val composerSend = sharedText == null && retry == null
        if (composerSend && isStagingMedia.value) return null
        val body = retry?.text ?: (sharedText ?: inputText.value.text).trim()
        val attachments = retry?.attachments?.map {
            PendingAttachment(it.id, Uri.parse(requireNotNull(it.uri)), it.mimeType,
                it.fileName ?: it.id, it.sizeBytes, it.width, it.height, it.durationMs)
        } ?: if (composerSend) pendingAttachments.value else emptyList()
        val subject = retry?.subject ?: if (composerSend) subjectText.value.takeUnless { isSubjectExpanded.value == false }.orEmpty().trim() else ""
        val groupRecips = retry?.outgoingRecipients ?: regularMessages.value
            .lastOrNull { it.isMms && it.groupRecipients.size > 1 }
            ?.groupRecipients
            .orEmpty()

        val shouldSendAsMms = retry?.isMms ?: (attachments.isNotEmpty() || subject.isNotEmpty() ||
            (groupRecips.size > 1 && uiState.value.settings.mmsGroupMessaging))

        if (body.isEmpty() && !shouldSendAsMms) return null
        if (shouldSendAsMms && body.isEmpty() && attachments.isEmpty() && subject.isEmpty()) return null

        val conv = uiState.value.conversation
        val recipient = retry?.outgoingRecipients?.first() ?: conv?.phoneNumber ?: conv?.subtitle ?: conv?.title ?: initialThreadId
        val slot = retry?.simSlot ?: selectedSimOverride.value ?: uiState.value.activeSim
        val subId = uiState.value.simCards.firstOrNull { (it.slotIndex + 1) == slot }?.subId ?: -1
        val now = System.currentTimeMillis()
        val tempId = retry?.id ?: "pending-${UUID.randomUUID()}"
        val timeStr = DateFormatter.formatTime(now, uiState.value.settings.use24HourTime)
        val optimisticMessage = Message(
            id = tempId,
            sender = MessageSender.ME,
            text = body,
            timestamp = timeStr,
            dateTimestamp = now,
            dateLabel = "TODAY, $timeStr",
            simSlot = slot,
            status = MessageStatus.SENDING,
            outgoingRecipients = listOf(recipient),
            localSendId = tempId,
            localContactText = attachments.mapNotNull { it.contactText }.joinToString("\n\n")
                .takeIf(String::isNotEmpty)
        )

        if (shouldSendAsMms) {
            if (isSendingMms.value) return null
            val caps = mmsCapabilities.value
            if (!caps.isSupported) {
                hapticController.error()
                _events.tryEmit(ChatUiEvent.ShowToast(caps.reasonIfUnsupported ?: localizedString(R.string.feedback_mms_unsupported), ChatToastKind.ERROR))
                return null
            }

            hapticController.feedback(HapticAction.SEND_PRESS)
            if (composerSend) {
                onInputTextChange("")
                subjectText.value = ""
                pendingAttachments.value = emptyList()
                typingLinkPreview.value = null
            }
            isSendingMms.value = true

            val recipients = retry?.outgoingRecipients ?: if (groupRecips.size > 1 && uiState.value.settings.mmsGroupMessaging) {
                groupRecips
            } else {
                listOf(recipient)
            }

            regularMessages.update { list ->
                if (retry != null) list.map { if (it.id == tempId) it.copy(status = MessageStatus.SENDING) else it }
                else list + optimisticMessage.copy(
                    isMms = true,
                    subject = subject.ifBlank { null },
                    outgoingRecipients = recipients,
                    groupRecipients = recipients,
                    attachments = attachments.map {
                        MmsAttachment(
                            id = it.id, mimeType = it.mimeType, uri = it.stagedUri.toString(),
                            fileName = it.displayName, sizeBytes = it.sizeBytes,
                            width = it.width, height = it.height, durationMs = it.durationMs
                        )
                    }
                )
            }
            if (retry == null) _events.tryEmit(ChatUiEvent.ScrollToBottom(tempId))
            viewModelScope.launch {
                val res = smsRepository.sendMms(
                    recipients = recipients,
                    body = body.ifEmpty { null },
                    attachments = attachments,
                    subject = subject.ifEmpty { null },
                    simSlot = slot,
                    subId = subId,
                    retry = retry,
                    threadId = uiState.value.threadId
                )
                isSendingMms.value = false
                releaseRetry(retry)
                res.onSuccess { sent ->
                    reconcileOutgoing(tempId, sent)
                }.onFailure { err ->
                    hapticController.feedback(HapticAction.MESSAGE_SEND_FAILED)
                    markFailed(tempId, err)
                    val canRestoreContact = attachments.any { it.contactText != null } &&
                        inputText.value.text.isBlank() && subjectText.value.isBlank() && pendingAttachments.value.isEmpty()
                    if (canRestoreContact) {
                        onInputTextChange(body)
                        subjectText.value = subject
                        pendingAttachments.value = attachments
                    }
                    val message = err.message ?: localizedString(R.string.feedback_mms_send_failed)
                    _events.tryEmit(ChatUiEvent.ShowToast(
                        if (canRestoreContact) "$message. You can use the contact as text." else message,
                        ChatToastKind.ERROR
                    ))
                }
            }
            return tempId
        }

        hapticController.feedback(HapticAction.SEND_PRESS)
        if (composerSend) {
            onInputTextChange("")
            subjectText.value = ""
            typingLinkPreview.value = null
        }
        regularMessages.update { list ->
            if (retry == null) list + optimisticMessage
            else list.map { if (it.id == tempId) it.copy(status = MessageStatus.SENDING) else it }
        }
        if (retry == null) _events.tryEmit(ChatUiEvent.ScrollToBottom(tempId))

        viewModelScope.launch {
            val result = smsRepository.sendSms(
                recipientAddress = recipient,
                body = body,
                simSlot = slot,
                subId = subId,
                retry = retry,
                threadId = uiState.value.threadId
            )
            releaseRetry(retry)
            result.onSuccess { sent ->
                reconcileOutgoing(tempId, sent)
            }.onFailure { err ->
                hapticController.feedback(HapticAction.MESSAGE_SEND_FAILED)
                markFailed(tempId, err)
                _events.tryEmit(
                    ChatUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_sms_send_failed), ChatToastKind.ERROR)
                )
            }
        }
        return tempId
    }

    private fun markFailed(tempId: String, error: Throwable) {
        val failure = error as? com.flowmessage.data.model.StoredSendFailure
        val stored = failure?.storedId
        regularMessages.update { list ->
            if (stored == null || stored == tempId) {
                list.map { if (it.id == tempId) it.copy(status = MessageStatus.FAILED) else it }
            } else {
                list.filterNot { it.id == stored }.map {
                    if (it.id != tempId) it else it.copy(id = stored, status = MessageStatus.FAILED,
                        mmsId = if (it.isMms) stored.removePrefix("mms_") else null,
                        text = failure?.storedBody ?: it.text)
                }
            }
        }
    }

    private fun reconcileOutgoing(localSendId: String, sent: Message) {
        if (localSendId == sent.id) return // In-place retry already tracks provider status callbacks.
        regularMessages.update { list ->
            val providerMessage = list.firstOrNull { it.id == sent.id }
            val local = list.firstOrNull { it.id == localSendId }
            list.filterNot { it.id == localSendId || it.id == sent.id } +
                (providerMessage ?: sent).copy(localSendId = localSendId, localContactText = local?.localContactText)
        }
    }

    fun scheduleMessage(scheduledTimeMs: Long) {
        if (replyComposer.value.disabled) return
        val body = inputText.value.text.trim()
        if (body.isEmpty()) return
        val conv = uiState.value.conversation
        val recipient = conv?.phoneNumber ?: conv?.subtitle ?: conv?.title ?: initialThreadId
        val slot = selectedSimOverride.value ?: uiState.value.activeSim
        val subId = uiState.value.simCards.firstOrNull { it.slotIndex + 1 == slot }?.subId ?: -1

        hapticController.click()
        viewModelScope.launch {
            val result = scheduledSmsRepository.scheduleSms(
                conversationId = uiState.value.threadId,
                recipientAddress = recipient,
                recipientName = conv?.title,
                body = body,
                scheduledTimeMs = scheduledTimeMs,
                simSlot = slot,
                subId = subId
            )
            result.onSuccess {
                onInputTextChange("")
                typingLinkPreview.value = null
                _events.tryEmit(ChatUiEvent.ScrollToBottom())
                val timeStr = DateFormatter.formatTime(scheduledTimeMs, uiState.value.settings.use24HourTime)
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.chat_message_scheduled_for, timeStr), ChatToastKind.CLOCK))
            }.onFailure { err ->
                hapticController.error()
                _events.tryEmit(ChatUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_schedule_failed), ChatToastKind.ERROR))
            }
        }
    }

    fun sendScheduledNow(scheduledId: String) {
        hapticController.click()
        viewModelScope.launch {
            scheduledSmsRepository.sendScheduledSmsNow(scheduledId)
                .onSuccess {
                    _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_scheduled_sending), ChatToastKind.SEND))
                }
                .onFailure { err ->
                    hapticController.error()
                    _events.tryEmit(ChatUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_scheduled_send_failed), ChatToastKind.ERROR))
                }
        }
    }

    fun rescheduleMessage(scheduledId: String, newTimeMs: Long) {
        hapticController.click()
        viewModelScope.launch {
            scheduledSmsRepository.rescheduleSms(scheduledId, newTimeMs)
                .onSuccess {
                    val timeStr = DateFormatter.formatTime(newTimeMs, uiState.value.settings.use24HourTime)
                    _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_rescheduled_for, timeStr), ChatToastKind.CLOCK))
                }
                .onFailure { err ->
                    hapticController.error()
                    _events.tryEmit(ChatUiEvent.ShowToast(err.message ?: localizedString(R.string.feedback_reschedule_failed), ChatToastKind.ERROR))
                }
        }
    }

    fun cancelScheduledMessage(scheduledId: String) {
        hapticController.click()
        viewModelScope.launch {
            val ok = scheduledSmsRepository.cancelScheduledSms(scheduledId)
            if (ok) {
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_scheduled_cancelled), ChatToastKind.DELETE))
            } else {
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_scheduled_cancel_failed), ChatToastKind.ERROR))
            }
        }
    }

    fun toggleFavoriteMessage(messageId: String) {
        hapticController.feedback(if (messageId in favoriteMessageIds.value) {
            HapticAction.UNSTAR_MESSAGE
        } else HapticAction.STAR_MESSAGE)
        favoriteMessageIds.update { current ->
            if (messageId in current) current - messageId else current + messageId
        }
        viewModelScope.launch {
            smsRepository.toggleFavoriteMessage(uiState.value.threadId, messageId)
        }
    }

    fun enterSelectionMode(initialMessageId: String? = null) {
        hapticController.feedback(HapticAction.MESSAGE_SELECTED)
        isSelectionMode.value = true
        selectedMessageIds.value = if (initialMessageId != null) setOf(initialMessageId) else emptySet()
    }

    fun exitSelectionMode() {
        isSelectionMode.value = false
        selectedMessageIds.value = emptySet()
    }

    fun toggleMessageSelection(messageId: String) {
        hapticController.feedback(if (messageId in selectedMessageIds.value) {
            HapticAction.MESSAGE_DESELECTED
        } else HapticAction.MESSAGE_SELECTED)
        selectedMessageIds.update { current ->
            if (messageId in current) current - messageId else current + messageId
        }
    }

    fun selectAllMessages() {
        hapticController.feedback(HapticAction.SELECT_MULTIPLE_MESSAGES)
        val allIds = uiState.value.invertedMessages.map { it.id }.toSet()
        selectedMessageIds.update { current ->
            if (allIds.isNotEmpty() && current.size == allIds.size) emptySet() else allIds
        }
    }

    fun deleteMessage(message: Message) {
        if (message.status == MessageStatus.FAILED && message.id.startsWith("pending-")) {
            regularMessages.update { messages -> messages.filterNot { it.id == message.id } }
            hapticController.feedback(HapticAction.MESSAGE_DELETED)
            return
        }
        viewModelScope.launch {
            if (message.isScheduled) {
                val schedId = message.scheduledId ?: message.id
                if (scheduledSmsRepository.deleteScheduledSms(schedId)) {
                    hapticController.feedback(HapticAction.MESSAGE_DELETED)
                    _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_scheduled_deleted), ChatToastKind.DELETE))
                } else {
                    hapticController.error()
                    _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_scheduled_delete_failed), ChatToastKind.ERROR))
                }
            } else {
                val ok = smsRepository.deleteMessage(uiState.value.threadId, message.id)
                if (ok) {
                    regularMessages.update { list -> list.filterNot { it.id == message.id } }
                    hapticController.feedback(HapticAction.MESSAGE_DELETED)
                    _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_message_deleted), ChatToastKind.DELETE))
                } else {
                    hapticController.error()
                    _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_message_delete_failed), ChatToastKind.ERROR))
                }
            }
        }
    }

    fun deleteSelectedMessages() {
        val selected = selectedMessageIds.value
        if (selected.isEmpty()) return
        val messagesById = uiState.value.invertedMessages.associateBy { it.id }
        exitSelectionMode()

        viewModelScope.launch {
            val scheduledIds = selected.mapNotNull { id ->
                val msg = messagesById[id]
                if (msg?.isScheduled == true) msg.scheduledId ?: msg.id else null
            }
            val regularIds = selected.filter { id -> messagesById[id]?.isScheduled != true }

            val scheduledDeleted = scheduledIds.map { scheduledSmsRepository.deleteScheduledSms(it) }.all { it }
            if (!scheduledDeleted) {
                hapticController.error()
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_scheduled_batch_delete_failed), ChatToastKind.ERROR))
                return@launch
            }
            if (regularIds.isNotEmpty()) {
                if (!smsRepository.deleteMessages(uiState.value.threadId, regularIds)) {
                    hapticController.error()
                    _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_messages_delete_failed), ChatToastKind.ERROR))
                    return@launch
                }
                regularMessages.update { list -> list.filterNot { it.id in regularIds } }
            }
            hapticController.feedback(HapticAction.DELETE_MULTIPLE_MESSAGES)
            _events.tryEmit(
                ChatUiEvent.ShowToast(
                    "${selected.size} message${if (selected.size == 1) "" else "s"} deleted",
                    ChatToastKind.DELETE
                )
            )
        }
    }

    fun clearAllMessages() {
        viewModelScope.launch {
            val ok = smsRepository.clearConversationMessages(uiState.value.threadId)
            if (ok) {
                regularMessages.value = emptyList()
                hapticController.feedback(HapticAction.DELETE_MULTIPLE_MESSAGES)
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_messages_cleared), ChatToastKind.DELETE))
            } else {
                hapticController.error()
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_clear_messages_failed), ChatToastKind.ERROR))
            }
        }
    }

    fun deleteConversation() {
        viewModelScope.launch {
            val ok = smsRepository.deleteConversation(uiState.value.threadId)
            if (ok) {
                hapticController.feedback(HapticAction.DELETE_CONVERSATION)
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_conversation_deleted), ChatToastKind.DELETE))
                _events.tryEmit(ChatUiEvent.NavigateBackAfterDelete)
            } else {
                hapticController.error()
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_conversation_delete_failed), ChatToastKind.ERROR))
            }
        }
    }

    fun toggleBlockConversation() {
        val conv = uiState.value.conversation ?: return
        val nextBlocked = !conv.isBlocked
        hapticController.click()
        viewModelScope.launch {
            val changed = smsRepository.setBlocked(conv, nextBlocked)
            _events.tryEmit(
                ChatUiEvent.ShowToast(
                    when {
                        !changed && nextBlocked -> "Could not block this sender. Check Blocklist exceptions."
                        !changed -> "Could not unblock this sender."
                        nextBlocked -> "Contact blocked"
                        else -> "Contact unblocked"
                    },
                    if (changed) ChatToastKind.INFO else ChatToastKind.ERROR
                )
            )
        }
    }

    fun toggleReadOutLoud() {
        hapticController.click()
        viewModelScope.launch {
            val updated = settingsRepository.updateSettings { current ->
                val nextMode = if (current.readOutLoud == ReadOutLoudOption.OFF) {
                    ReadOutLoudOption.ALWAYS
                } else {
                    ReadOutLoudOption.OFF
                }
                current.copy(readOutLoud = nextMode)
            }
            val msg = if (updated.readOutLoud == ReadOutLoudOption.OFF) {
                ttsController.stop()
                "Read aloud disabled"
            } else {
                "Read aloud enabled"
            }
            _events.tryEmit(ChatUiEvent.ShowToast(msg, ChatToastKind.INFO))
        }
    }

    private var chatSpeechId: String? = null

    suspend fun prepareReadAloud() {
        uiState.value.settings.offlineVoice?.let { ttsController.prepareReadAloud(it) }
    }

    val loadingVoice = ttsController.isLoadingVoice

    fun readMessageAloud(text: String) {
        val pressedAt = android.os.SystemClock.elapsedRealtimeNanos()
        val clean = text.trim()
        if (clean.isEmpty()) {
            _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_message_no_readable_text), ChatToastKind.INFO))
            return
        }
        hapticController.click()
        val settings = uiState.value.settings
        viewModelScope.launch {
            runCatching {
                ttsController.speak(
                    text = clean,
                    utteranceId = UUID.randomUUID().toString().also { chatSpeechId = it },
                    rate = settings.ttsRate,
                    pressedAt = pressedAt
                )
            }.onFailure {
                _events.tryEmit(ChatUiEvent.TtsSpeakFailed)
            }
        }
    }

    fun stopSpeaking() {
        hapticController.click()
        ttsController.stop()
    }

    fun openTtsSettings(): Boolean = systemNavigator.openTtsSettings()

    fun correctInbox(message: Message, category: String?, exclude: Boolean) {
        val key = "${message.id}:${message.dateTimestamp}"
        viewModelScope.launch {
            settingsRepository.updateSettings { settings ->
                settings.copy(
                    inboxOverrides = if (category == null) settings.inboxOverrides - key
                        else settings.inboxOverrides + (key to category),
                    expenseExclusions = if (exclude) settings.expenseExclusions + key else settings.expenseExclusions - key
                )
            }
        }
    }

    fun saveMessageToNote(message: Message) {
        val note = messageNoteDraft(message) ?: return
        hapticController.click()
        viewModelScope.launch {
            runCatching { notesRepository.upsertNote(note) }.onSuccess {
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_added_to_note), ChatToastKind.NOTE))
            }.onFailure {
                _events.tryEmit(ChatUiEvent.ShowToast(localizedString(R.string.feedback_add_note_failed), ChatToastKind.ERROR))
            }
        }
    }

    internal fun messageNoteDraft(message: Message): Note? {
        val cleanText = message.text.trim()
        if (cleanText.isEmpty()) return null
        val conv = uiState.value.conversation
        val contactName = conv?.title ?: initialThreadId
        val contactPhone = conv?.subtitle
        val heading = if (!contactPhone.isNullOrBlank() && contactPhone != contactName) {
            "$contactName ($contactPhone)"
        } else {
            contactName
        }
        val now = System.currentTimeMillis()
        return Note(
            id = UUID.randomUUID().toString(),
            title = heading,
            content = cleanText,
            createdAt = now,
            updatedAt = now
        )
    }

    override fun onCleared() {
        chatSpeechId?.let(ttsController::stopIfCurrent)
        super.onCleared()
    }
}
