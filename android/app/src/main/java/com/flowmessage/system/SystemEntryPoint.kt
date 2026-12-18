package com.flowmessage.system

import android.content.Context
import dagger.hilt.android.EntryPointAccessors

import com.flowmessage.data.local.DeletedTombstoneDao
import com.flowmessage.data.local.ScheduledSmsDao
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.data.local.ThreadMetadataDao
import com.flowmessage.data.repository.HapticController
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.TtsController
import com.flowmessage.data.repository.impl.MmsProviderRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SystemEntryPoint {
    fun spamProtection(): SpamProtection
    fun privacyController(): PrivacyController
    fun settingsDataStore(): SettingsDataStore
    fun smsEventBus(): SmsEventBus
    fun hapticController(): HapticController
    fun scheduledSmsDao(): ScheduledSmsDao
    fun threadMetadataDao(): ThreadMetadataDao
    fun deletedTombstoneDao(): DeletedTombstoneDao
    fun ttsController(): TtsController
    fun mmsPduCodec(): MmsPduCodec
    fun mmsProviderRepository(): MmsProviderRepository
    fun mmsSender(): MmsSender
    fun mmsCapabilityChecker(): MmsCapabilityChecker
    fun replyCapabilityStore(): ReplyCapabilityStore
    fun smsReplyEvidenceDao(): com.flowmessage.data.local.SmsReplyEvidenceDao
}

internal fun Context.flowPrivacy(): PrivacyController =
    EntryPointAccessors.fromApplication(applicationContext, SystemEntryPoint::class.java).privacyController()
