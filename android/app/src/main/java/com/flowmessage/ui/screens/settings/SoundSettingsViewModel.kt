package com.flowmessage.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.HapticConfig
import com.flowmessage.data.model.HapticStyle
import com.flowmessage.data.model.NotificationDiagnostics
import com.flowmessage.data.model.ReadOutLoudOption
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.data.repository.TtsController
import com.flowmessage.system.SystemNavigator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SoundSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val smsRepository: SmsRepository,
    private val ttsController: TtsController,
    val voices: com.flowmessage.voice.VoicePacks,
    private val hapticController: HapticController,
    private val systemNavigator: SystemNavigator
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppSettings()
        )

    val isSpeaking: StateFlow<Boolean> = ttsController.isSpeaking

    private val _diagnostics = MutableStateFlow<NotificationDiagnostics?>(null)
    val diagnostics: StateFlow<NotificationDiagnostics?> = _diagnostics.asStateFlow()

    private var previewJob: Job? = null
    private var previewId: String? = null

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        refreshDiagnostics()
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            runCatching { smsRepository.getNotificationDiagnostics() }
                .onSuccess { _diagnostics.value = it }
        }
    }

    fun sendTestNotification() {
        hapticController.click()
        viewModelScope.launch {
            val ok = runCatching { smsRepository.sendTestNotification() }.getOrDefault(false)
            _toastMessage.value = if (ok) {
                "Test notification dispatched"
            } else {
                "Unable to send test notification (check permissions)"
            }
        }
    }

    fun setHapticEnabled(enabled: Boolean) {
        hapticController.setEnabled(enabled)
        if (enabled) hapticController.feedback(HapticAction.TOGGLE_ON)
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(hapticEnabled = enabled) }
        }
    }

    fun setHapticStyle(style: HapticStyle) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(hapticStyle = style) }
        }
    }

    fun saveCustomHaptics(overrides: Map<String, HapticConfig>, onSaved: () -> Unit) {
        viewModelScope.launch {
            try {
                settingsRepository.updateSettings { it.copy(customHaptics = overrides) }
                onSaved()
            } catch (error: java.io.IOException) {
                _toastMessage.value = "Unable to save haptic preferences"
            }
        }
    }

    fun setDeliverySoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(deliverySoundEnabled = enabled) }
        }
    }

    fun setReadOutLoud(option: ReadOutLoudOption) {
        if (option == ReadOutLoudOption.OFF && previewJob != null) stopSpeech()
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(readOutLoud = option) }
        }
    }

    fun setTtsRate(rate: Float) {
        hapticController.tick()
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(ttsRate = rate) }
        }
    }

    fun selectVoice(id: String?) {
        hapticController.click()
        stopSpeech()
        viewModelScope.launch { voices.select(id) }
    }

    fun wifiOnly(value: Boolean) {
        viewModelScope.launch { settingsRepository.updateSettings { it.copy(voiceWifiOnly = value) } }
    }


    fun toggleVoicePreview(sample: String, preset: String? = settings.value.offlineVoice) {
        hapticController.click()
        if (isSpeaking.value || previewJob?.isActive == true) {
            stopSpeech()
            return
        }
        previewJob = viewModelScope.launch {
            ttsController.speak(text = voices.find(preset)?.let { it.sample(it.index(preset)) } ?: sample,
                utteranceId = java.util.UUID.randomUUID().toString().also { previewId = it },
                rate = settingsRepository.getSettings().ttsRate, previewPreset = preset)
        }
    }

    fun dismissPreview() {
        previewJob?.cancel()
        previewJob = null
        previewId?.let(ttsController::stopIfCurrent)
        previewId = null
    }

    fun stopSpeech() {
        previewJob?.cancel()
        previewJob = null
        ttsController.stop()
    }

    fun openChannelNotificationSettings() {
        hapticController.tick()
        systemNavigator.openChannelNotificationSettings()
    }

    fun openAppNotificationSettings() {
        hapticController.tick()
        systemNavigator.openAppNotificationSettings()
    }

    fun openAppDetailsSettings() {
        hapticController.tick()
        if (_diagnostics.value?.backgroundRestricted == true) systemNavigator.openBatterySettings()
        else systemNavigator.openAppDetailsSettings()
    }

    fun openTtsSettings() {
        hapticController.tick()
        viewModelScope.launch {
            val intent = withContext(Dispatchers.IO) {
                systemNavigator.resolveTtsSettingsIntent()
            }
            if (intent != null) {
                systemNavigator.launchExternalIntent(intent)
            }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    override fun onCleared() {
        dismissPreview()
        super.onCleared()
    }
}
