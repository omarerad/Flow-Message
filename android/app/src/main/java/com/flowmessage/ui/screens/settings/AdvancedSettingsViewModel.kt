package com.flowmessage.ui.screens.settings

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowmessage.data.local.TemporaryCacheManager
import com.flowmessage.data.model.RoleRequestResult
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.LinkPreviewRepository
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.SystemNavigator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AdvancedSettingsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val linkPreviewRepository: LinkPreviewRepository,
    private val settingsRepository: SettingsRepository,
    private val smsRepository: SmsRepository,
    private val hapticController: HapticController,
    private val smsEventBus: SmsEventBus,
    private val systemNavigator: SystemNavigator
) : ViewModel() {

    private val _isDefaultSms = MutableStateFlow(false)
    val isDefaultSms: StateFlow<Boolean> = _isDefaultSms.asStateFlow()

    private val _lastRoleResult = MutableStateFlow<RoleRequestResult?>(null)
    val lastRoleResult: StateFlow<RoleRequestResult?> = _lastRoleResult.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _temporaryCacheSizeText = MutableStateFlow("0 KB")
    val temporaryCacheSizeText: StateFlow<String> = _temporaryCacheSizeText.asStateFlow()

    init {
        refreshDefaultSmsStatus()
        viewModelScope.launch {
            smsEventBus.events.collect { event ->
                if (event is SmsEvent.DefaultSmsRoleChanged) {
                    _isDefaultSms.value = event.isDefault
                }
            }
        }
    }

    fun refreshDefaultSmsStatus() {
        viewModelScope.launch {
            _isDefaultSms.value = runCatching { smsRepository.isDefaultSmsApp() }.getOrDefault(false)
        }
    }

    fun buildDefaultSmsRoleIntent(): Intent? = smsRepository.buildDefaultSmsRoleIntent()

    fun onRoleLauncherResult() {
        val nowDefault = smsRepository.refreshDefaultSmsStatus()
        _isDefaultSms.value = nowDefault
        if (nowDefault) {
            hapticController.success()
            _toastMessage.value = "FlowMessage is now your default SMS app"
        }
    }

    fun requestDefaultSmsRoleFallback() {
        viewModelScope.launch {
            val result = smsRepository.requestDefaultSmsRole()
            _lastRoleResult.value = result
            _isDefaultSms.value = result.isDefault
        }
    }

    fun dismissRoleDialog() {
        _lastRoleResult.value = null
    }

    fun resetAllSettings() {
        hapticController.heavyClick()
        viewModelScope.launch {
            settingsRepository.resetSettings()
            hapticController.success()
            _toastMessage.value = "All settings restored to defaults"
        }
    }

    fun openDefaultAppsSettings() {
        hapticController.tick()
        systemNavigator.openDefaultAppsSettings()
    }

    fun restartApp() {
        hapticController.click()
        systemNavigator.restartApp()
    }

    fun refreshTemporaryCacheSize() {
        viewModelScope.launch {
            val bytes = TemporaryCacheManager.calculateTemporaryBytes(appContext)
            _temporaryCacheSizeText.value = TemporaryCacheManager.formatBytes(bytes)
        }
    }

    fun clearTemporaryData() {
        viewModelScope.launch {
            hapticController.click()
            val clearedBytes = TemporaryCacheManager.clearTemporaryData(
                context = appContext,
                linkPreviewRepository = linkPreviewRepository
            )
            refreshTemporaryCacheSize()
            hapticController.success()
            _toastMessage.value = "Cleared ${TemporaryCacheManager.formatBytes(clearedBytes)} of temporary data"
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }
}
