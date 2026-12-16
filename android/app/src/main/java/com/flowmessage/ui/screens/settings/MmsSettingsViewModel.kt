package com.flowmessage.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.MmsCapabilities
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MmsSettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val smsRepository: SmsRepository,
    private val hapticController: HapticController
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = settingsRepository.getInitialSettings()
        )

    private val _capabilities = MutableStateFlow(MmsCapabilities(isSupported = true))
    val capabilities: StateFlow<MmsCapabilities> = _capabilities.asStateFlow()

    init {
        refreshCapabilities()
    }

    fun refreshCapabilities() {
        viewModelScope.launch {
            _capabilities.value = runCatching { smsRepository.getMmsCapabilities(-1) }
                .getOrDefault(MmsCapabilities(isSupported = false))
        }
    }

    fun setAutoRetrieve(enabled: Boolean) {
        hapticController.tick()
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(mmsAutoRetrieve = enabled) }
        }
    }

    fun setAutoRetrieveRoaming(enabled: Boolean) {
        hapticController.tick()
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(mmsAutoRetrieveRoaming = enabled) }
        }
    }

    fun setMaxSizeKb(maxSizeKb: Int) {
        hapticController.tick()
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(mmsMaxSizeKb = maxSizeKb) }
        }
    }

    fun setGroupMessaging(enabled: Boolean) {
        hapticController.tick()
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(mmsGroupMessaging = enabled) }
        }
    }

    fun setShowSubjectField(enabled: Boolean) {
        hapticController.tick()
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(mmsShowSubjectField = enabled) }
        }
    }
}
