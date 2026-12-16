package com.flowmessage.ui.screens.archived

import com.flowmessage.system.PrivacyController
import com.flowmessage.system.PrivacyState
import kotlinx.coroutines.flow.flowOf

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.ui.screens.home.HomeToastKind
import com.flowmessage.ui.screens.home.HomeUiEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class ArchivedUiState(
    val conversations: List<Conversation> = emptyList(),
    val totalArchivedCount: Int = 0,
    val searchQuery: String = "",
    val selectedIds: Set<String> = emptySet(),
    val settings: AppSettings = AppSettings()
) {
    val isSelectionMode: Boolean
        get() = selectedIds.isNotEmpty()
}

@HiltViewModel
class ArchivedViewModel @Inject constructor(
    private val smsRepository: SmsRepository,
    settingsRepository: SettingsRepository,
    private val hapticController: HapticController,
    privacyController: PrivacyController? = null
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedIds = MutableStateFlow<Set<String>>(emptySet())

    private val _events = MutableSharedFlow<HomeUiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<HomeUiEvent> = _events.asSharedFlow()

    val uiState: StateFlow<ArchivedUiState> = combine(
        smsRepository.observeConversations(),
        settingsRepository.settings,
        searchQuery,
        selectedIds,
        privacyController?.state ?: flowOf(PrivacyState(ready = true))
    ) { rawConversations, settings, query, selection, privacy ->
        val archived = rawConversations.filter { it.isArchived }
        val q = query.trim()
        val searched = if (q.isNotEmpty()) {
            archived.filter { conv ->
                !(privacy.options.hideSearch && privacy.isChatLocked(conv.id, conv.phoneNumber)) &&
                    (conv.title.contains(q, ignoreCase = true) ||
                    (conv.subtitle?.contains(q, ignoreCase = true) == true) ||
                    (conv.phoneNumber?.contains(q, ignoreCase = true) == true) ||
                    conv.lastMessage.contains(q, ignoreCase = true))
            }
        } else {
            archived
        }
        val sorted = searched.sortedWith(
            compareByDescending<Conversation> { it.isPinned }
                .thenByDescending { it.lastMessageTimestamp }
        )
        val validIds = sorted.mapTo(HashSet()) { it.id }
        ArchivedUiState(
            conversations = sorted,
            totalArchivedCount = archived.size,
            searchQuery = query,
            selectedIds = selection.intersect(validIds),
            settings = settings
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ArchivedUiState(settings = settingsRepository.getInitialSettings())
    )

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun startSelection(threadId: String) {
        hapticController.click()
        selectedIds.value = selectedIds.value + threadId
    }

    fun toggleSelect(threadId: String) {
        hapticController.tick()
        val current = selectedIds.value
        selectedIds.value = if (threadId in current) current - threadId else current + threadId
    }

    fun selectAll() {
        hapticController.tick()
        val allVisible = uiState.value.conversations.mapTo(HashSet()) { it.id }
        selectedIds.value = if (selectedIds.value.size == allVisible.size && allVisible.isNotEmpty()) {
            emptySet()
        } else {
            allVisible
        }
    }

    fun clearSelection() {
        selectedIds.value = emptySet()
    }

    fun unarchiveConversation(conversation: Conversation, fromSwipe: Boolean = false) {
        hapticController.feedback(HapticAction.BUTTON_TAP, afterConversationSwipe = fromSwipe)
        viewModelScope.launch {
            smsRepository.setArchived(conversation.id, false)
            hapticController.feedback(HapticAction.UNARCHIVE_CONVERSATION, afterConversationSwipe = fromSwipe)
            _events.tryEmit(HomeUiEvent.ShowToast("Conversation unarchived", HomeToastKind.INFO))
        }
    }

    fun unarchiveSelected() {
        val ids = visibleSelectedIds()
        if (ids.isEmpty()) return
        selectedIds.value = emptySet()
        hapticController.click()
        viewModelScope.launch {
            smsRepository.setArchivedBatch(ids, false)
            hapticController.feedback(HapticAction.UNARCHIVE_CONVERSATION)
            val label = if (ids.size == 1) "1 conversation unarchived" else "${ids.size} conversations unarchived"
            _events.tryEmit(HomeUiEvent.ShowToast(label, HomeToastKind.INFO))
        }
    }

    fun togglePin(conversation: Conversation) {
        val nextPinned = !conversation.isPinned
        hapticController.feedback(if (nextPinned) HapticAction.PIN_CONVERSATION else HapticAction.UNPIN_CONVERSATION)
        viewModelScope.launch {
            smsRepository.setPinned(conversation.id, nextPinned)
            _events.tryEmit(
                HomeUiEvent.ShowToast(
                    if (nextPinned) "Conversation pinned" else "Conversation unpinned",
                    HomeToastKind.INFO
                )
            )
        }
    }

    fun setConversationRead(threadId: String, read: Boolean) {
        hapticController.tick()
        viewModelScope.launch {
            val updated = if (read) smsRepository.markConversationRead(threadId)
                else smsRepository.markConversationUnread(threadId)
            val state = if (read) "read" else "unread"
            val message = if (updated) "Marked as $state" else "Couldn't mark as $state"
            _events.tryEmit(HomeUiEvent.ShowToast(message, HomeToastKind.INFO))
        }
    }

    fun deleteConversation(threadId: String) {
        viewModelScope.launch {
            val ok = smsRepository.deleteConversation(threadId)
            if (ok) {
                hapticController.success()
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
                hapticController.success()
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
