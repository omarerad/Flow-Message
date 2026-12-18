package com.flowmessage.ui.screens.scheduled

import android.content.Context
import androidx.annotation.StringRes
import com.flowmessage.R
import com.flowmessage.system.AppLocales
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.model.ScheduledMessage
import com.flowmessage.data.model.ScheduledMessageStatus
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.ScheduledSmsRepository
import com.flowmessage.ui.components.ItemSelection
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ScheduledFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    SENT("Sent"),
    FAILED("Failed / Missed")
}

data class ScheduledUiState(
    val allMessages: List<ScheduledMessage> = emptyList(),
    val filteredMessages: List<ScheduledMessage> = emptyList(),
    val activeFilter: ScheduledFilter = ScheduledFilter.ALL,
    val scheduledCount: Int = 0,
    val pendingCount: Int = 0,
    val sentCount: Int = 0,
    val failedCount: Int = 0
)

@HiltViewModel
class ScheduledViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scheduledSmsRepository: ScheduledSmsRepository,
    private val hapticController: HapticController
) : ViewModel() {
    private fun localizedString(@StringRes id: Int, vararg args: Any): String =
        AppLocales.localizedContext(context).getString(id, *args)

    private val _activeFilter = MutableStateFlow(ScheduledFilter.ALL)
    internal val selection = ItemSelection()
    private var batchDeleteJob: Job? = null

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    val uiState: StateFlow<ScheduledUiState> = combine(
        scheduledSmsRepository.observeScheduledMessages(),
        _activeFilter
    ) { items, filter ->
        val pending = items.filter {
            it.status == ScheduledMessageStatus.SCHEDULED || it.status == ScheduledMessageStatus.SENDING
        }
        val sent = items.filter {
            it.status == ScheduledMessageStatus.SENT || it.status == ScheduledMessageStatus.DELIVERED
        }
        val failed = items.filter {
            it.status == ScheduledMessageStatus.FAILED ||
                it.status == ScheduledMessageStatus.MISSED ||
                it.status == ScheduledMessageStatus.CANCELLED
        }

        val filtered = when (filter) {
            ScheduledFilter.ALL -> items
            ScheduledFilter.PENDING -> pending
            ScheduledFilter.SENT -> sent
            ScheduledFilter.FAILED -> failed
        }

        ScheduledUiState(
            allMessages = items,
            filteredMessages = filtered,
            activeFilter = filter,
            scheduledCount = items.count { it.status == ScheduledMessageStatus.SCHEDULED },
            pendingCount = pending.size,
            sentCount = sent.size,
            failedCount = failed.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ScheduledUiState()
    )

    fun setFilter(filter: ScheduledFilter) {
        if (_activeFilter.value != filter) {
            hapticController.tick()
            selection.clear()
            _activeFilter.value = filter
        }
    }

    fun sendNow(id: String) {
        hapticController.click()
        viewModelScope.launch {
            scheduledSmsRepository.sendScheduledSmsNow(id)
                .onSuccess {
                    hapticController.success()
                    _toastMessage.value = localizedString(R.string.feedback_scheduled_sending)
                }
                .onFailure { err ->
                    hapticController.error()
                    _toastMessage.value = err.message ?: localizedString(R.string.feedback_send_now_failed)
                }
        }
    }

    fun updateBody(id: String, newBody: String, scheduledTimeMs: Long) {
        val trimmed = newBody.trim()
        if (trimmed.isEmpty()) return
        hapticController.click()
        viewModelScope.launch {
            scheduledSmsRepository.updateScheduledSms(id, trimmed, scheduledTimeMs)
                .onSuccess {
                    hapticController.success()
                    _toastMessage.value = localizedString(R.string.feedback_scheduled_updated)
                }
                .onFailure { err ->
                    hapticController.error()
                    _toastMessage.value = err.message ?: localizedString(R.string.feedback_update_message_failed)
                }
        }
    }

    fun reschedule(id: String, newTimeMs: Long) {
        hapticController.click()
        viewModelScope.launch {
            scheduledSmsRepository.rescheduleSms(id, newTimeMs)
                .onSuccess {
                    hapticController.success()
                    _toastMessage.value = localizedString(R.string.feedback_message_rescheduled)
                }
                .onFailure { err ->
                    hapticController.error()
                    _toastMessage.value = err.message ?: localizedString(R.string.feedback_reschedule_failed)
                }
        }
    }

    fun cancel(id: String) {
        hapticController.click()
        viewModelScope.launch {
            val ok = scheduledSmsRepository.cancelScheduledSms(id)
            if (ok) {
                _toastMessage.value = localizedString(R.string.feedback_scheduled_cancelled)
            } else {
                hapticController.error()
                _toastMessage.value = localizedString(R.string.feedback_cancel_scheduled_failed)
            }
        }
    }

    fun delete(id: String) {
        hapticController.heavyClick()
        viewModelScope.launch {
            val ok = scheduledSmsRepository.deleteScheduledSms(id)
            if (ok) {
                hapticController.success()
                _toastMessage.value = localizedString(R.string.feedback_scheduled_deleted)
            } else {
                hapticController.error()
                _toastMessage.value = localizedString(R.string.feedback_scheduled_delete_failed)
            }
        }
    }

    internal fun deleteSelectedItems(ids: List<String>) {
        if (batchDeleteJob?.isActive == true) return
        batchDeleteJob = viewModelScope.launch {
            _toastMessage.value = selection.delete(ids, scheduledSmsRepository::deleteScheduledSms)
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}
