package com.flowmessage.ui.screens.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.AutoBackupSettings
import com.flowmessage.data.model.BackupPreviewData
import com.flowmessage.data.model.DuplicateHandlingOption
import com.flowmessage.data.model.ExportFilterOptions
import com.flowmessage.data.model.ExportFormat
import com.flowmessage.data.repository.BackupRepository
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.data.repository.impl.AutoBackupScheduler
import com.flowmessage.data.repository.impl.BackupFolder
import com.flowmessage.data.repository.impl.BackupHistoryItem
import com.flowmessage.data.repository.impl.BackupRecord
import com.flowmessage.data.repository.impl.BackupStorage
import com.flowmessage.data.repository.impl.backupResult
import com.flowmessage.ui.components.ToastType
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

internal data class BackupFeedback(val message: String, val type: ToastType)
internal data class BackupHistoryState(
    val items: List<BackupHistoryItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class StorageSettingsViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val smsRepository: SmsRepository,
    private val backupRepository: BackupRepository,
    private val storage: BackupStorage,
    private val hapticController: HapticController
) : ViewModel() {
    val settings = settingsRepository.settings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), settingsRepository.getInitialSettings()
    )
    val periodicScheduled = AutoBackupScheduler.periodicScheduled(context)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _threadCount = MutableStateFlow(0)
    val threadCount = _threadCount.asStateFlow()
    private val _totalMessageCount = MutableStateFlow(0)
    val totalMessageCount = _totalMessageCount.asStateFlow()
    private val _folder = MutableStateFlow(BackupFolder(BackupStorage.DEFAULT_PATH, null, null))
    val folder = _folder.asStateFlow()
    private val _lastSavedTime = MutableStateFlow<Long?>(null)
    val lastSavedTime = _lastSavedTime.asStateFlow()
    private val _progress = MutableStateFlow<String?>(null)
    val progress = _progress.asStateFlow()
    private val _previewData = MutableStateFlow<BackupPreviewData?>(null)
    val previewData = _previewData.asStateFlow()
    private val _duplicateHandling = MutableStateFlow(DuplicateHandlingOption.SKIP)
    val duplicateHandling = _duplicateHandling.asStateFlow()
    private val _feedback = MutableStateFlow<BackupFeedback?>(null)
    internal val feedback = _feedback.asStateFlow()
    private val _history = MutableStateFlow(BackupHistoryState())
    internal val history = _history.asStateFlow()
    private var historyVisible = false
    private var historyRefresh: kotlinx.coroutines.Job? = null

    init {
        refreshStats()
        viewModelScope.launch {
            backupResult { storage.recoverLegacyAutomaticBackup(settingsRepository.getSettings().autoBackup.lastFileName) }
            storage.changes.collect {
                refreshFolder()
                backupResult { storage.lastSavedTime() }.onSuccess { _lastSavedTime.value = it }
                if (historyVisible) refreshHistory()
            }
        }
    }

    private fun refreshStats() {
        viewModelScope.launch {
            backupResult { smsRepository.loadConversations() }.onSuccess { list ->
                _threadCount.value = list.size
                _totalMessageCount.value = backupResult { storage.countSms() }.getOrNull()
                    ?: list.sumOf { it.messages.size }
            }
        }
    }

    fun onResume() {
        viewModelScope.launch { refreshFolder() }
        if (historyVisible) refreshHistory()
    }

    private suspend fun refreshFolder() {
        _folder.value = backupResult { storage.folder() }.getOrElse {
            _folder.value.copy(unavailableReason = "Unable to check backup storage.")
        }
    }

    fun selectFolder(uri: Uri) {
        viewModelScope.launch {
            backupResult { storage.selectFolder(uri) }
                .onSuccess { hapticController.feedback(HapticAction.STORAGE_FOLDER) }
                .onFailure {
                    val action = if (it is SecurityException) HapticAction.PERMISSION_DENIED else HapticAction.STORAGE_UNAVAILABLE
                    showError("Unable to use this folder. Choose a writable folder and grant access.", action)
                }
        }
    }

    fun exportBackup(format: ExportFormat, share: Boolean, onShare: (Uri, ExportFormat) -> Unit) {
        runOperation("Creating ${format.name} backup…", "Unable to create backup.",
            HapticAction.BACKUP_STARTED, HapticAction.BACKUP_FAILED) {
            val auto = settingsRepository.getSettings().autoBackup
            val uri = backupRepository.exportBackup(
                ExportFilterOptions(includeReceived = auto.includeReceived, includeSent = auto.includeSent,
                    includeDrafts = auto.includeDrafts), format, share
            ).getOrThrow()
            if (share) {
                backupResult { onShare(uri, format) }.getOrElse {
                    throw IOException("Unable to open the Android share sheet.", it)
                }
                settingsRepository.updateSettings { it.copy(lastBackupTimestamp = Instant.now().toString()) }
                hapticController.feedback(HapticAction.BACKUP_COMPLETED)
            } else {
                showSuccess("${format.name} backup saved successfully", HapticAction.BACKUP_COMPLETED)
            }
        }
    }

    fun previewBackupFile(uri: Uri) {
        runOperation("Validating backup…", "Unable to read backup file.", HapticAction.IMPORT_STARTED, HapticAction.IMPORT_FAILED) {
            val data = backupRepository.previewBackupFile(uri).getOrThrow()
            _duplicateHandling.value = DuplicateHandlingOption.SKIP
            _previewData.value = data
        }
    }

    fun setDuplicateHandling(option: DuplicateHandlingOption) {
        hapticController.tick()
        _duplicateHandling.value = option
    }

    fun confirmImport() {
        val data = _previewData.value ?: return
        runOperation("Restoring messages…", "Unable to restore backup.", HapticAction.RESTORE_CONFIRMATION, HapticAction.IMPORT_FAILED) {
            restore(data, _duplicateHandling.value, fromHistory = false)
            _previewData.value = null
        }
    }

    fun restoreHistory(record: BackupRecord) {
        runOperation("Validating backup…", "Unable to restore backup.", HapticAction.RESTORE_CONFIRMATION, HapticAction.RESTORE_FAILED) {
            try {
                withContext(Dispatchers.IO) { storage.accessError(record) }?.let { throw IOException(it) }
                val data = backupRepository.previewBackupFile(Uri.parse(record.uri)).getOrThrow()
                if (data.format.id != record.format.id) throw IOException("This backup file is corrupted or invalid.")
                _progress.value = "Restoring messages…"
                restore(data, DuplicateHandlingOption.SKIP, fromHistory = true)
            } finally {
                if (historyVisible) refreshHistory()
            }
        }
    }

    private suspend fun restore(data: BackupPreviewData, handling: DuplicateHandlingOption, fromHistory: Boolean) {
        val count = backupRepository.importBackupMessages(data.parsedMessages, handling).getOrThrow()
        settingsRepository.updateSettings { it.copy(lastImportTimestamp = Instant.now().toString()) }
        showSuccess(if (fromHistory) "Backup restored successfully" else "Imported $count messages", HapticAction.IMPORT_COMPLETED)
        refreshStats()
    }

    fun dismissPreview() {
        if (_progress.value == null) _previewData.value = null
    }

    fun showHistory(visible: Boolean) {
        historyVisible = visible
        if (visible) refreshHistory()
    }

    private fun refreshHistory() {
        historyRefresh?.cancel()
        _history.value = _history.value.copy(loading = true, error = null)
        historyRefresh = viewModelScope.launch {
            _history.value = backupResult { storage.history() }.fold(
                onSuccess = { BackupHistoryState(items = it) },
                onFailure = { BackupHistoryState(error = "Unable to load backup history.") }
            )
        }
    }

    fun updateAutoBackup(transform: (AutoBackupSettings) -> AutoBackupSettings) {
        hapticController.tick()
        viewModelScope.launch {
            backupResult {
                settingsRepository.updateSettings { current ->
                    val updated = transform(current.autoBackup)
                    val scheduleChanged = updated.enabled != current.autoBackup.enabled ||
                        updated.frequency != current.autoBackup.frequency
                    current.copy(autoBackup = if (scheduleChanged) {
                        updated.copy(lastStatus = null, consecutiveFailures = 0)
                    } else updated)
                }
            }.onFailure { showError("Unable to update automatic backup settings.") }
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun showError(message: String, action: HapticAction = HapticAction.GENERAL_ERROR) {
        hapticController.feedback(action)
        _feedback.value = BackupFeedback(message, ToastType.ERROR)
    }

    private fun showSuccess(message: String, action: HapticAction) {
        hapticController.feedback(action)
        _feedback.value = BackupFeedback(message, ToastType.SUCCESS)
    }

    private fun runOperation(
        label: String,
        defaultError: String,
        start: HapticAction,
        failure: HapticAction,
        action: suspend () -> Unit
    ) {
        if (_progress.value != null) return
        hapticController.feedback(start)
        _progress.value = label
        viewModelScope.launch {
            try {
                backupResult { action() }.onFailure {
                    val feedback = when {
                        it is SecurityException -> HapticAction.PERMISSION_DENIED
                        it.message?.contains("corrupted", ignoreCase = true) == true -> HapticAction.CORRUPTED_BACKUP
                        else -> failure
                    }
                    showError((it as? IOException)?.message ?: defaultError, feedback)
                }
            } finally {
                _progress.value = null
            }
        }
    }
}
