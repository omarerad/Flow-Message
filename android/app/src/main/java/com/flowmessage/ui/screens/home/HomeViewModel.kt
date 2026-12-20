package com.flowmessage.ui.screens.home

import com.flowmessage.system.PrivacyController
import com.flowmessage.util.SearchText
import com.flowmessage.system.PrivacyState

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.InboxMessageSearch
import com.flowmessage.data.model.SimCardInfo
import com.flowmessage.data.model.HomeMessageFilter
import com.flowmessage.data.repository.impl.inboxSenders
import com.flowmessage.data.repository.impl.InboxReader
import com.flowmessage.data.repository.impl.InboxPage
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.onStart

import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filter
import com.flowmessage.data.model.homeTabs
import com.flowmessage.data.model.resolvedDefaultHomeTab

import com.flowmessage.data.model.OtpMessage
import com.flowmessage.data.model.MessageDateRange
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.SystemNavigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import javax.inject.Inject

enum class HomeToastKind {
    INFO,
    DELETE,
    ERROR,
    SUCCESS
}

sealed interface HomeUiEvent {
    data class ShowToast(val message: String, val kind: HomeToastKind = HomeToastKind.INFO) : HomeUiEvent
}

data class HomeUiState(
    val inbox: InboxPage? = null,
    val conversations: List<Conversation> = emptyList(),
    val totalConversationCount: Int = 0,
    val unreadConversationCount: Int = 0,
    val isReady: Boolean = false,
    val isRefreshing: Boolean = false,
    val isDefaultSms: Boolean = true,
    val bannerDismissed: Boolean = false,
    val activeFilter: HomeMessageFilter = HomeMessageFilter.ALL,
    val tabs: List<HomeMessageFilter> = AppSettings().homeTabs,
    val adjacentConversations: Map<HomeMessageFilter, List<Conversation>> = emptyMap(),
    val selectedIds: Set<String> = emptySet(),
    val settings: AppSettings = AppSettings(),
    val dateFilter: MessageDateRange? = null,
    val otpItems: List<HomeOtpItem> = emptyList(),
    val otpReady: Boolean = false
) {
    val isSelectionMode: Boolean get() = selectedIds.isNotEmpty()
}

data class HomeOtpItem(val message: OtpMessage, val conversation: Conversation)

private data class HomeFilterInputs(
    val previewFilter: HomeMessageFilter?,
    val selectedIds: Set<String>,
    val isReady: Boolean,
    val isRefreshing: Boolean,
    val isDefaultSms: Boolean,
    val bannerDismissed: Boolean,
    val privacy: PrivacyState
)

private const val DATE_FILTER_STATE_KEY = "home_date_filter"

internal data class HomeCalendar(val today: LocalDate, val zone: ZoneId, val locale: Locale) {
    companion object {
        fun current(locale: Locale): HomeCalendar {
            val zone = ZoneId.systemDefault()
            return HomeCalendar(LocalDate.now(zone), zone, locale)
        }
    }
}

private data class HomeDateResults(
    val conversations: List<Conversation>,
    val range: MessageDateRange? = null,
    val matchingThreadIds: Set<String>? = null
)

private data class HomeConversationList(
    val conversations: List<Conversation>,
    val unreadCount: Int,
    val dateFilter: MessageDateRange?,
    val settings: AppSettings
)

/** In-memory views of the same conversation list, evaluated only for pages the UI needs. */
internal class HomeTabResults(
    val source: List<Conversation>,
    val calendar: HomeCalendar
) {
    private val results = mutableMapOf<HomeMessageFilter, List<Conversation>>()

    fun forTab(tab: HomeMessageFilter): List<Conversation> = results.getOrPut(tab) {
        when (tab) {
            HomeMessageFilter.ALL -> source
            HomeMessageFilter.OTP -> emptyList()
            HomeMessageFilter.UNREAD -> source.filter { it.unreadCount > 0 }
            else -> emptyList()
        }
    }
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val smsRepository: SmsRepository,
    private val settingsRepository: SettingsRepository,
    private val smsEventBus: SmsEventBus,
    private val hapticController: HapticController,
    private val systemNavigator: SystemNavigator,
    private val savedStateHandle: SavedStateHandle,
    privacyController: PrivacyController? = null,
    private val inboxReader: InboxReader? = null
) : ViewModel() {

    private val dateRange = MutableStateFlow(
        savedStateHandle.get<LongArray>(DATE_FILTER_STATE_KEY)?.let { days ->
            MessageDateRange(LocalDate.ofEpochDay(days[0]), days.getOrNull(1)?.let(LocalDate::ofEpochDay))
        }
    )
    private val dateZone = MutableStateFlow(ZoneId.systemDefault())
    private val homeCalendar = MutableStateFlow(HomeCalendar.current(Locale.getDefault()))
    private val dateRefresh = MutableStateFlow(0)
    private var dateHistoryJob: Job? = null
    private val _oldestMessageYear = MutableStateFlow<Int?>(null)
    val oldestMessageYear: StateFlow<Int?> = _oldestMessageYear
    private val activeFilter = MutableStateFlow(settingsRepository.getInitialSettings().resolvedDefaultHomeTab)
    private val previewFilter = MutableStateFlow<HomeMessageFilter?>(null)
    private val selectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val isReady = MutableStateFlow(smsRepository.getCachedConversations().isNotEmpty())
    private val isRefreshing = MutableStateFlow(false)
    private var previousReadPermission: Boolean? = null
    private val isDefaultSms = MutableStateFlow(smsRepository.isDefaultSmsAppSync())
    private val bannerDismissed = MutableStateFlow(false)

    private val scrollPositions = mutableMapOf<HomeMessageFilter?, Pair<Int, Int>>()

    fun savedScrollPosition(tab: HomeMessageFilter?): Pair<Int, Int> = scrollPositions[tab] ?: (0 to 0)

    fun updateSavedScrollPosition(tab: HomeMessageFilter?, index: Int, offset: Int) {
        scrollPositions[tab] = index to offset
    }

    private val _events = MutableSharedFlow<HomeUiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<HomeUiEvent> = _events.asSharedFlow()

    private val privacyState = privacyController?.state ?: flowOf(PrivacyState(ready = true))

    private val filterInputs = combine(
        previewFilter,
        selectedIds,
        isReady,
        isRefreshing,
        isDefaultSms,
        bannerDismissed,
        privacyState
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        HomeFilterInputs(
            previewFilter = values[0] as HomeMessageFilter?,
            selectedIds = values[1] as Set<String>,
            isReady = values[2] as Boolean,
            isRefreshing = values[3] as Boolean,
            isDefaultSms = values[4] as Boolean,
            bannerDismissed = values[5] as Boolean,
            privacy = values[6] as PrivacyState
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val dateResults = combine(
        smsRepository.observeConversations().onEach { isReady.value = true },
        dateRange, dateZone, dateRefresh
    ) { conversations, range, zone, _ -> Triple(conversations, range, zone) }
        .mapLatest { (conversations, range, zone) ->
            if (range == null) {
                HomeDateResults(conversations)
            } else {
                try {
                    val threads = smsRepository.getThreadIdsWithMessages(range.bounds(zone))
                    HomeDateResults(conversations, range, threads)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w("HomeViewModel", "Message date query failed", error)
                    _events.tryEmit(HomeUiEvent.ShowToast("Could not filter messages by date.", HomeToastKind.ERROR))
                    HomeDateResults(conversations)
                }
            }
        }

    private val homeSettings = settingsRepository.settings.onEach { settings ->
        activeFilter.update { filter -> settings.homeTabs.firstOrNull { it.id == filter.id } ?: HomeMessageFilter.ALL }
    }

    private val homeConversationList = combine(dateResults, homeSettings.map {
        // Masking amounts is presentation-only and must not restart a provider scan.
        it.copy(hideAmounts = true)
    }.distinctUntilChanged()) { results, settings ->
        val nonArchived = inboxConversations(results.conversations, settings).filter { conv ->
            results.matchingThreadIds?.contains(conv.id) != false
        }
        HomeConversationList(
            conversations = nonArchived.sortedWith(
                compareByDescending<Conversation> { it.isPinned }
                    .thenByDescending { it.lastMessageTimestamp }
            ),
            unreadCount = nonArchived.count { it.unreadCount > 0 },
            dateFilter = results.range,
            settings = settings
        )
    }

    private fun inboxConversations(conversations: List<Conversation>, settings: AppSettings): List<Conversation> {
        return conversations.filter { conv ->
            !conv.isArchived && (settings.showBlockedSms || !conv.isBlocked)
        }

    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val otpMatches = activeFilter.flatMapLatest { tab ->
        if (tab == HomeMessageFilter.OTP) smsRepository.observeOtpMessages() else flowOf(null)
    }

    private var tabResults: HomeTabResults? = null

    private data class Request(
        val list: HomeConversationList, val tab: HomeMessageFilter,
        val privacy: PrivacyState, val calendar: HomeCalendar
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val pages = combine(homeConversationList, privacyState, homeCalendar) { list, privacy, calendar ->
        Triple(list, privacy, calendar)
    }.flatMapLatest { (list, privacy, calendar) ->
        // The prepared page belongs to this exact source and privacy snapshot. A change
        // cancels both the provider scan and its replay before a new snapshot is used.
        channelFlow<Pair<Request, InboxPage?>> {
            val reader = inboxReader
            val enabled = list.settings.homeTabs
            val transactions = HomeMessageFilter.TRANSACTIONS
            fun load(tab: HomeMessageFilter) = requireNotNull(reader).read(
                tab, list.conversations, list.settings, privacy, calendar.today, calendar.zone,
                calendar.locale, list.dateFilter
            ).catch { emit(InboxPage(tab, failed = true)) }

            val prepared = if (reader != null && transactions in enabled && list.conversations.isNotEmpty()) {
                // History can change without changing a thread's most recent message.
                reader.exclusionChanges().combine(smsRepository.observeConversationChanges()) { _, _ -> Unit }
                    .flatMapLatest { load(transactions).filter { !it.loading } }
                    .stateIn(this, SharingStarted.Eagerly, InboxPage(transactions, loading = true))
            } else null

            var warmed = false
            activeFilter.flatMapLatest { tab ->
                val request = Request(list, tab, privacy, calendar)
                val fixed = tab == HomeMessageFilter.ALL || tab == HomeMessageFilter.UNREAD || tab == HomeMessageFilter.OTP
                when {
                    reader == null || tab !in enabled -> flowOf(request to null)
                    tab == transactions && prepared != null -> prepared.map { request to it }
                    fixed -> flow<Pair<Request, InboxPage?>> {
                        emit(request to null)
                        if (warmed) return@flow
                        val warm = enabled.firstOrNull {
                            it != HomeMessageFilter.OTP && it != transactions && it in HomeMessageFilter.smart
                        } ?: return@flow
                        delay(600)
                        load(warm).collect { if (!it.loading && !it.failed) warmed = true }
                    }
                    else -> load(tab).onStart { emit(InboxPage(tab, loading = true)) }.map { request to it }
                }
            }.collect { send(it) }
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        pages, filterInputs, otpMatches, settingsRepository.settings.map { it.hideAmounts }.distinctUntilChanged()
    ) { (request, page), inputs, otpMessages, hideAmounts ->
        val (list, _, _, calendar) = request
        // Switch the tab and its rows together, without an intermediate empty frame.
        val inbox = page?.takeIf { it.tab == request.tab && request.privacy == inputs.privacy }
        val tabs = list.settings.homeTabs
        val activeTab = request.tab.takeIf { it in tabs } ?: HomeMessageFilter.ALL
        val results = tabResults?.takeIf {
            it.source === list.conversations && it.calendar == calendar
        } ?: HomeTabResults(list.conversations, calendar).also { tabResults = it }
        val searched = inbox?.rows ?: results.forTab(activeTab)
        val adjacentConversations = if (list.settings.swipeBetweenHomeTabs) {
            val index = tabs.indexOf(activeTab)
            setOfNotNull(
                tabs.getOrNull(index - 1),
                tabs.getOrNull(index + 1),
                inputs.previewFilter,
                HomeMessageFilter.UNREAD
            )
                .filter { it in tabs && it != activeTab && it != HomeMessageFilter.OTP }
                .associateWith(results::forTab)
        } else {
            emptyMap()
        }

        val activeSelection = if (inputs.selectedIds.isEmpty()) emptySet() else {
            searched.mapNotNullTo(HashSet()) { it.id.takeIf(inputs.selectedIds::contains) }
        }
        val otpItems = if (activeTab == HomeMessageFilter.OTP && otpMessages != null) {
            val visibleThreads = list.conversations.associateBy(Conversation::id)
            val range = list.dateFilter?.bounds(calendar.zone)
            otpMessages.mapNotNull { message ->
                val thread = visibleThreads[message.threadId] ?: return@mapNotNull null
                if (inputs.privacy.isChatLocked(thread.id, thread.phoneNumber)) return@mapNotNull null
                if (thread.isBlocked || message.correctionKey in list.settings.hiddenOtpMessages) return@mapNotNull null
                if (list.settings.inboxOverrides[message.correctionKey]?.let { it != "otp" } == true) return@mapNotNull null
                if (range != null && (message.timestamp < range.startMillis || message.timestamp >= range.endExclusiveMillis)) {
                    return@mapNotNull null
                }
                HomeOtpItem(message, thread)
            }
        } else {
            emptyList()
        }

        HomeUiState(
            conversations = searched,
            inbox = inbox,
            totalConversationCount = list.conversations.size,
            unreadConversationCount = list.unreadCount,
            isReady = inputs.isReady,
            isRefreshing = inputs.isRefreshing,
            isDefaultSms = inputs.isDefaultSms,
            bannerDismissed = inputs.bannerDismissed,
            activeFilter = activeTab,
            tabs = tabs,
            adjacentConversations = adjacentConversations,
            selectedIds = activeSelection,
            settings = list.settings.copy(hideAmounts = hideAmounts),
            dateFilter = list.dateFilter,
            otpItems = otpItems,
            otpReady = otpMessages != null
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = run {
            val cached = smsRepository.getCachedConversations()
            val settings = settingsRepository.getInitialSettings()
            HomeUiState(
                conversations = HomeTabResults(cached, homeCalendar.value)
                    .forTab(activeFilter.value),
                activeFilter = activeFilter.value,
                totalConversationCount = cached.size,
                unreadConversationCount = cached.count { it.unreadCount > 0 },
                isReady = isReady.value,
                isDefaultSms = isDefaultSms.value,
                tabs = settings.homeTabs,
                settings = settings
            )
        }
    )

    init {
        viewModelScope.launch {
            smsEventBus.events.collect { event ->
                if (event is SmsEvent.DefaultSmsRoleChanged) updateDefaultSmsStatus(event.isDefault)
            }
        }
    }

    fun onCalendarChanged(locale: Locale) {
        val calendar = HomeCalendar.current(locale)
        homeCalendar.value = calendar
        dateZone.value = calendar.zone
    }

    fun onResume(locale: Locale) {
        onCalendarChanged(locale)
        viewModelScope.launch(Dispatchers.IO) {
            updateDefaultSmsStatus(smsRepository.refreshDefaultSmsStatus())
        }
    }

    fun onReadPermissionChanged(granted: Boolean) {
        val wasGranted = previousReadPermission
        previousReadPermission = granted
        if (wasGranted != null && granted != wasGranted) {
            viewModelScope.launch { smsRepository.loadConversations(forceRefresh = true) }
        }
    }

    fun refresh() {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            hapticController.feedback(HapticAction.PULL_TO_REFRESH)
            try {
                smsRepository.loadConversations(forceRefresh = true)
                if (dateRange.value != null) dateRefresh.update { it + 1 }
                hapticController.feedback(HapticAction.REFRESH_COMPLETED)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                hapticController.error()
            } finally {
                isRefreshing.value = false
            }
        }
    }

    fun loadDateHistory() {
        if (dateHistoryJob?.isActive == true) return
        dateHistoryJob = viewModelScope.launch {
            try {
                val zone = ZoneId.systemDefault()
                _oldestMessageYear.value = smsRepository.getOldestMessageTimestamp()
                    ?.let { Instant.ofEpochMilli(it).atZone(zone).year }
                    ?: LocalDate.now(zone).year
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("HomeViewModel", "Message history bounds unavailable", error)
            }
        }
    }

    fun setDateFilter(range: MessageDateRange?) {
        savedStateHandle[DATE_FILTER_STATE_KEY] = range?.let {
            val start = it.start.toEpochDay()
            it.end?.let { end -> longArrayOf(start, end.toEpochDay()) } ?: longArrayOf(start)
        }
        dateZone.value = ZoneId.systemDefault()
        if (dateRange.value == range && range != null) {
            dateRefresh.update { it + 1 }
        } else {
            dateRange.value = range
        }
        selectedIds.value = emptySet()
    }

    fun dateFilterTick() = hapticController.feedback(HapticAction.SLIDER_MOVEMENT)

    fun prepareTab(filter: HomeMessageFilter) {
        previewFilter.value = filter
    }

    fun setFilter(filter: HomeMessageFilter) {
        previewFilter.value = null
        if (activeFilter.value != filter) {
            hapticController.feedback(HapticAction.TAB_CHANGE)
            activeFilter.value = filter
        }
    }

    internal fun hideOtpMessage(message: OtpMessage) {
        viewModelScope.launch {
            settingsRepository.updateSettings { current ->
                current.copy(hiddenOtpMessages = current.hiddenOtpMessages + message.correctionKey)
            }
        }
    }

    fun onManageTabs() = hapticController.feedback(HapticAction.LONG_PRESS)

    fun setSwipeBetweenHomeTabs(enabled: Boolean) {
        viewModelScope.launch {
            try {
                settingsRepository.updateSettings { it.copy(swipeBetweenHomeTabs = enabled) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("HomeViewModel", "Could not save tab swiping", error)
                _events.tryEmit(HomeUiEvent.ShowToast("Could not save tab swiping", HomeToastKind.ERROR))
            }
        }
    }

    internal suspend fun inboxContacts() = smsRepository.inboxSenders(privacyState.first())

    suspend fun saveHomeTabs(selection: com.flowmessage.data.model.InboxSelection) {
        settingsRepository.updateSettings { selection.applyTo(it) }
    }

    fun editExpense(
        record: com.flowmessage.data.repository.impl.DatedMovement,
        edit: com.flowmessage.data.model.ExpenseEdit?, exclude: Boolean
    ) {
        viewModelScope.launch {
            settingsRepository.updateSettings { settings ->
                settings.copy(
                    expenseEdits = if (edit == null) settings.expenseEdits - record.editKey
                        else settings.expenseEdits + (record.editKey to edit),
                    expenseExclusions = if (exclude) settings.expenseExclusions + record.key
                        else settings.expenseExclusions - record.key
                )
            }
        }
    }

    fun hideAmounts(hidden: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(hideAmounts = hidden) } }
    }

    fun dismissDefaultBanner() {
        bannerDismissed.value = true
    }

    fun buildDefaultSmsRoleIntent(): Intent? = smsRepository.buildDefaultSmsRoleIntent()

    fun openDefaultAppsSettings(): Boolean = systemNavigator.openDefaultAppsSettings()

    fun openNotificationSettings(): Boolean = systemNavigator.openChannelNotificationSettings()

    fun openAppNotificationSettings(): Boolean = systemNavigator.openAppNotificationSettings()

    fun openAppDetailsSettings(): Boolean = systemNavigator.openAppDetailsSettings()

    fun openBatterySettings(): Boolean = systemNavigator.openBatterySettings()

    fun openHyperOsPermissions(): Boolean = systemNavigator.openHyperOsPermissions()

    private fun updateDefaultSmsStatus(granted: Boolean) {
        if (granted) bannerDismissed.value = false
        isDefaultSms.value = granted
    }

    fun onDefaultSmsRoleResult() {
        viewModelScope.launch {
            val granted = smsRepository.refreshDefaultSmsStatus()
            updateDefaultSmsStatus(granted)
            if (granted) hapticController.success()
        }
    }

    fun toggleSelect(threadId: String) {
        hapticController.feedback(HapticAction.SELECT_CONVERSATIONS)
        selectedIds.update { current ->
            if (threadId in current) current - threadId else current + threadId
        }
    }

    fun startSelection(threadId: String) {
        hapticController.feedback(HapticAction.SELECT_CONVERSATIONS)
        selectedIds.value = setOf(threadId)
    }

    fun clearSelection() {
        selectedIds.value = emptySet()
    }

    fun selectAll() {
        hapticController.tick()
        val visibleIds = uiState.value.conversations.map { it.id }.toSet()
        selectedIds.update { current ->
            if (visibleIds.isNotEmpty() && current.size == visibleIds.size) {
                emptySet()
            } else {
                visibleIds
            }
        }
    }

    internal suspend fun searchSimCards(): List<SimCardInfo> =
        smsRepository.getSimCards().filter { it.subId >= 0 }

    @OptIn(ExperimentalCoroutinesApi::class)
    internal fun searchInbox(request: HomeSearchRequest) = combine(
        smsRepository.observeConversations(), settingsRepository.settings, privacyState
    ) { conversations, settings, privacy ->
        inboxConversations(conversations, settings).filter { conversation ->
            (!privacy.options.hideSearch || !privacy.isChatLocked(conversation.id, conversation.phoneNumber)) &&
                when (request.filter) {
                    HomeSearchFilter.UNREAD -> conversation.unreadCount > 0
                    HomeSearchFilter.KNOWN -> conversation.hasSavedContact
                    HomeSearchFilter.UNKNOWN -> !conversation.hasSavedContact
                    else -> true
                }
        }
    }.mapLatest { conversations ->
        val messageType = request.filter?.messageType
        val messageScoped = messageType != null || request.subscriptionId != null
        if (request.query.isNotEmpty()) delay(150)
        try {
            val matches = if (request.query.isNotEmpty() || messageScoped) {
                smsRepository.searchInboxMessages(
                    InboxMessageSearch(request.query, messageType, request.subscriptionId),
                    conversations.mapTo(HashSet(), Conversation::id)
                )
            } else emptyMap()
            val query = SearchText(request.query)
            val results = conversations.mapNotNull { conversation ->
                val match = matches[conversation.id]
                val addressMatch = sequenceOf(conversation.title, conversation.subtitle, conversation.phoneNumber)
                    .filterNotNull().any(query::matches)
                if (match != null || (!messageScoped && addressMatch)) HomeSearchResult(conversation, match)
                else null
            }.sortedByDescending { it.message?.timestamp ?: it.conversation.lastMessageTimestamp }
            HomeSearchResults(results)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            android.util.Log.w("HomeViewModel", "Message history search failed", failure)
            HomeSearchResults(emptyList(), failed = true)
        }
    }.flowOn(Dispatchers.Default)

    fun openConversation(threadId: String, fromSwipe: Boolean = false) {
        hapticController.feedback(HapticAction.OPEN_CONVERSATION, afterConversationSwipe = fromSwipe)
        viewModelScope.launch {
            smsRepository.markConversationRead(threadId)
        }
    }

    fun setConversationRead(threadId: String, read: Boolean, fromSwipe: Boolean = false) {
        hapticController.feedback(
            if (read) HapticAction.MARK_READ else HapticAction.MARK_UNREAD,
            afterConversationSwipe = fromSwipe
        )
        viewModelScope.launch {
            val updated = if (read) smsRepository.markConversationRead(threadId)
                else smsRepository.markConversationUnread(threadId)
            val state = if (read) "read" else "unread"
            val message = if (updated) "Marked as $state" else "Couldn't mark as $state"
            _events.tryEmit(HomeUiEvent.ShowToast(message, HomeToastKind.INFO))
        }
    }

    fun markSelectedAsRead() {
        val ids = visibleSelectedIds()
        if (ids.isEmpty()) return
        hapticController.click()
        selectedIds.value = emptySet()
        viewModelScope.launch {
            ids.forEach { smsRepository.markConversationRead(it) }
            _events.tryEmit(HomeUiEvent.ShowToast("${ids.size} marked as read", HomeToastKind.INFO))
        }
    }

    fun markAllAsRead() {
        val unreadIds = uiState.value.conversations.filter { it.unreadCount > 0 }.map { it.id }
        if (unreadIds.isEmpty()) {
            _events.tryEmit(HomeUiEvent.ShowToast("All conversations are already read", HomeToastKind.INFO))
            return
        }
        hapticController.click()
        viewModelScope.launch {
            unreadIds.forEach { smsRepository.markConversationRead(it) }
            _events.tryEmit(HomeUiEvent.ShowToast("All marked as read", HomeToastKind.INFO))
        }
    }

    fun togglePin(conversation: Conversation, fromSwipe: Boolean = false) {
        val nextPinned = !conversation.isPinned
        hapticController.feedback(
            if (nextPinned) HapticAction.PIN_CONVERSATION else HapticAction.UNPIN_CONVERSATION,
            afterConversationSwipe = fromSwipe
        )
        viewModelScope.launch {
            smsRepository.setPinned(conversation.id, nextPinned)
            _events.tryEmit(
                HomeUiEvent.ShowToast(
                    if (nextPinned) "Conversation pinned to top" else "Conversation unpinned",
                    HomeToastKind.INFO
                )
            )
        }
    }

    fun toggleMute(conversation: Conversation, fromSwipe: Boolean = false) {
        val nextMuted = !conversation.isMuted
        hapticController.feedback(
            if (nextMuted) HapticAction.MUTE_CONVERSATION else HapticAction.UNMUTE_CONVERSATION,
            afterConversationSwipe = fromSwipe
        )
        viewModelScope.launch {
            smsRepository.setMuted(conversation.id, nextMuted)
            _events.tryEmit(
                HomeUiEvent.ShowToast(
                    if (nextMuted) "Notifications muted" else "Notifications unmuted",
                    HomeToastKind.INFO
                )
            )
        }
    }

    fun toggleBlock(conversation: Conversation, fromSwipe: Boolean = false) {
        val nextBlocked = !conversation.isBlocked
        hapticController.feedback(HapticAction.BUTTON_TAP, afterConversationSwipe = fromSwipe)
        viewModelScope.launch {
            val changed = smsRepository.setBlocked(conversation, nextBlocked)
            _events.tryEmit(
                HomeUiEvent.ShowToast(
                    when {
                        !changed && nextBlocked -> "Could not block this sender. Check Blocklist exceptions."
                        !changed -> "Could not unblock this sender."
                        nextBlocked -> "Contact blocked"
                        else -> "Contact unblocked"
                    },
                    if (changed) HomeToastKind.INFO else HomeToastKind.ERROR
                )
            )
        }
    }

    fun toggleFavorite(conversation: Conversation, fromSwipe: Boolean = false) {
        val nextFav = !conversation.isFavorite
        hapticController.feedback(HapticAction.BUTTON_TAP, afterConversationSwipe = fromSwipe)
        viewModelScope.launch {
            smsRepository.setFavorite(conversation.id, nextFav)
            _events.tryEmit(
                HomeUiEvent.ShowToast(
                    if (nextFav) "Added to favorites" else "Removed from favorites",
                    HomeToastKind.INFO
                )
            )
        }
    }

    fun archiveConversation(conversation: Conversation, fromSwipe: Boolean = false) {
        hapticController.feedback(HapticAction.BUTTON_TAP, afterConversationSwipe = fromSwipe)
        viewModelScope.launch {
            smsRepository.setArchived(conversation.id, true)
            hapticController.feedback(HapticAction.ARCHIVE_CONVERSATION, afterConversationSwipe = fromSwipe)
            _events.tryEmit(HomeUiEvent.ShowToast("Conversation archived", HomeToastKind.INFO))
        }
    }

    fun archiveSelected() {
        val ids = visibleSelectedIds()
        if (ids.isEmpty()) return
        selectedIds.value = emptySet()
        hapticController.click()
        viewModelScope.launch {
            smsRepository.setArchivedBatch(ids, true)
            hapticController.feedback(HapticAction.ARCHIVE_CONVERSATION)
            val label = if (ids.size == 1) "1 conversation archived" else "${ids.size} conversations archived"
            _events.tryEmit(HomeUiEvent.ShowToast(label, HomeToastKind.INFO))
        }
    }

    fun deleteConversation(threadId: String, fromSwipe: Boolean = false) {
        viewModelScope.launch {
            val ok = smsRepository.deleteConversation(threadId)
            if (ok) {
                hapticController.feedback(HapticAction.DELETE_CONVERSATION, afterConversationSwipe = fromSwipe)
                _events.tryEmit(HomeUiEvent.ShowToast("Conversation deleted", HomeToastKind.DELETE))
            } else {
                hapticController.error()
                _events.tryEmit(HomeUiEvent.ShowToast("Failed to delete conversation", HomeToastKind.ERROR))
            }
        }
    }

    fun deleteSelected() {
        val ids = visibleSelectedIds()
        if (ids.isEmpty()) return
        selectedIds.value = emptySet()
        viewModelScope.launch {
            val ok = smsRepository.deleteConversations(ids)
            if (ok) {
                hapticController.feedback(HapticAction.DELETE_CONVERSATION)
                val label = if (ids.size == 1) "1 conversation deleted" else "${ids.size} conversations deleted"
                _events.tryEmit(HomeUiEvent.ShowToast(label, HomeToastKind.DELETE))
            } else {
                hapticController.error()
                _events.tryEmit(HomeUiEvent.ShowToast("Failed to delete selected conversations", HomeToastKind.ERROR))
            }
        }
    }

    private fun visibleSelectedIds(): List<String> {
        val selection = selectedIds.value
        return uiState.value.conversations.mapNotNull { it.id.takeIf(selection::contains) }
    }
}
