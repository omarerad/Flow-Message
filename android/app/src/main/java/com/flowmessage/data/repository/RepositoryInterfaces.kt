package com.flowmessage.data.repository

import android.content.Intent
import android.net.Uri
import android.view.View
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.HapticConfig
import com.flowmessage.data.model.SmsFeedbackBatch
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.BackupPreviewData
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.DeviceContact
import com.flowmessage.data.model.DuplicateHandlingOption
import com.flowmessage.data.model.ExportFilterOptions
import com.flowmessage.data.model.ExportFormat
import com.flowmessage.data.model.ImportedFont
import com.flowmessage.data.model.LinkPreviewData
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageDateBounds
import com.flowmessage.data.model.InboxMessageMatch
import com.flowmessage.data.model.InboxMessageSearch
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.Note
import com.flowmessage.data.model.NotificationDiagnostics
import com.flowmessage.data.model.OtpMessage
import com.flowmessage.data.model.ParsedBackupSms
import com.flowmessage.data.model.PendingAttachment
import com.flowmessage.data.model.RoleRequestResult
import com.flowmessage.data.model.ScheduledMessage
import com.flowmessage.data.model.SimCardInfo
import com.flowmessage.data.model.TrashedItem
import com.flowmessage.data.model.WallpaperInfo
import com.flowmessage.system.MmsCapabilities
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class ShortcutMessageActivity(val latest: Long, val recentCount: Int)

interface SmsRepository {
    fun observeConversations(): Flow<List<Conversation>>
    fun observeConversationChanges(): Flow<Long> = kotlinx.coroutines.flow.flowOf(0L)
    fun observeOtpMessages(): Flow<List<OtpMessage>> = kotlinx.coroutines.flow.flowOf(emptyList())
    suspend fun trashExpiredOtpSms(before: Long, allowed: suspend (OtpMessage) -> Boolean) {}
    suspend fun loadConversations(forceRefresh: Boolean = false): List<Conversation>
    suspend fun getShortcutMessageActivity(threadIds: Set<String>, recentSince: Long?): Map<String, ShortcutMessageActivity> =
        emptyMap()
    suspend fun warmUpConversationSummaries() {}
    suspend fun getThreadIdsWithMessages(bounds: MessageDateBounds): Set<String>
    suspend fun searchInboxMessages(
        search: InboxMessageSearch,
        threadIds: Set<String>
    ): Map<String, InboxMessageMatch>
    suspend fun getOldestMessageTimestamp(): Long?
    suspend fun getMessagesForThread(threadId: String, forceRefresh: Boolean = false): List<Message>
    fun getCachedConversations(): List<Conversation> = emptyList()
    fun getCachedConversation(threadId: String): Conversation? = null
    fun getCachedMessagesForThread(threadId: String): List<Message>? = null
    fun getCachedFavoriteMessageIds(threadId: String): Set<String>? = null
    fun getCachedSimCards(): List<SimCardInfo>? = null
    suspend fun sendSms(
        recipientAddress: String,
        body: String,
        simSlot: Int = 1,
        subId: Int = -1,
        threadId: String? = null,
        feedbackBatch: SmsFeedbackBatch? = null,
        retry: Message? = null
    ): Result<Message>
    suspend fun getMmsCapabilities(subId: Int = -1): MmsCapabilities
    suspend fun sendMms(
        recipients: List<String>,
        body: String?,
        attachments: List<PendingAttachment>,
        subject: String? = null,
        simSlot: Int = 1,
        subId: Int = -1,
        threadId: String? = null,
        retry: Message? = null
    ): Result<Message>
    suspend fun retrieveMms(mmsId: String, subId: Int = -1): Result<List<MmsAttachment>>
    suspend fun getMmsAttachmentUri(mmsId: String, partId: String): Uri?
    suspend fun markConversationRead(threadId: String): Boolean
    suspend fun markMessageRead(threadId: String, messageId: String, timestamp: Long): Boolean = false
    suspend fun markConversationUnread(threadId: String): Boolean
    suspend fun clearConversationMessages(threadId: String): Boolean
    suspend fun createOrGetThreadId(address: String): String
    suspend fun deleteConversation(threadId: String): Boolean
    suspend fun deleteConversations(threadIds: List<String>): Boolean
    suspend fun deleteMessage(threadId: String, messageId: String): Boolean
    suspend fun deleteMessages(threadId: String, messageIds: List<String>): Boolean
    fun observeTrashedItems(): Flow<List<TrashedItem>> = kotlinx.coroutines.flow.emptyFlow()
    suspend fun restoreTrashedItems(ids: List<String>): Int = 0
    suspend fun permanentlyDeleteTrashedItems(ids: List<String>): Int = 0
    suspend fun emptyTrash(): Int = 0
    suspend fun setPinned(threadId: String, pinned: Boolean)
    suspend fun setMuted(threadId: String, muted: Boolean)
    suspend fun setBlocked(conversation: Conversation, blocked: Boolean): Boolean
    suspend fun setFavorite(threadId: String, favorite: Boolean)
    suspend fun setArchived(threadId: String, archived: Boolean)
    suspend fun setArchivedBatch(threadIds: List<String>, archived: Boolean)
    suspend fun setSimSlot(threadId: String, simSlot: Int)
    suspend fun toggleFavoriteMessage(threadId: String, messageId: String)
    suspend fun getFavoriteMessageIds(threadId: String): Set<String>
    suspend fun getSimCards(): List<SimCardInfo>
    suspend fun getDeviceContacts(includeAllNumbers: Boolean = false): List<DeviceContact>
    suspend fun isDefaultSmsApp(): Boolean
    fun isDefaultSmsAppSync(): Boolean = true
    suspend fun requestDefaultSmsRole(): RoleRequestResult
    fun buildDefaultSmsRoleIntent(): Intent?
    fun refreshDefaultSmsStatus(): Boolean
    suspend fun getNotificationDiagnostics(): NotificationDiagnostics
    suspend fun sendTestNotification(): Boolean
    suspend fun setActiveConversation(conversationId: String?)
}

interface ScheduledSmsRepository {
    fun observeScheduledMessages(): Flow<List<ScheduledMessage>>
    fun observeForConversation(conversationId: String): Flow<List<ScheduledMessage>>
    suspend fun scheduleSms(
        conversationId: String,
        recipientAddress: String,
        recipientName: String?,
        body: String,
        scheduledTimeMs: Long,
        simSlot: Int = 1,
        subId: Int = -1
    ): Result<ScheduledMessage>
    suspend fun updateScheduledSms(id: String, newBody: String, newTimeMs: Long): Result<ScheduledMessage>
    suspend fun sendScheduledSmsNow(id: String): Result<Unit>
    suspend fun cancelScheduledSms(id: String): Boolean
    suspend fun rescheduleSms(id: String, newTimeMs: Long): Result<ScheduledMessage>
    suspend fun retryScheduledSms(id: String): Result<ScheduledMessage>
    suspend fun deleteScheduledSms(id: String): Boolean
}

interface NotesRepository {
    fun observeNotes(): Flow<List<Note>>
    suspend fun getNotes(): List<Note>
    suspend fun getNoteById(id: String): Note?
    suspend fun upsertNote(note: Note): Note
    suspend fun deleteNote(id: String)
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    fun getInitialSettings(): AppSettings = AppSettings()
    suspend fun getSettings(): AppSettings
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings
    suspend fun saveSettings(settings: AppSettings)
    suspend fun resetSettings(): AppSettings
    suspend fun importCustomFont(sourceUri: Uri, rawFileName: String): Result<ImportedFont>
}

interface BackupRepository {
    suspend fun exportBackup(
        options: ExportFilterOptions,
        format: ExportFormat,
        share: Boolean = false
    ): Result<Uri>
    suspend fun previewBackupFile(uri: Uri): Result<BackupPreviewData>
    suspend fun importBackupMessages(
        messages: List<ParsedBackupSms>,
        duplicateHandling: DuplicateHandlingOption
    ): Result<Int>
}

interface LinkPreviewRepository {
    fun extractUrls(text: String): List<String>
    fun getCachedLinkPreview(rawUrl: String): LinkPreviewData?
    suspend fun getStoredLinkPreviews(urls: List<String>): Map<String, LinkPreviewData> =
        urls.mapNotNull { url -> getCachedLinkPreview(url)?.let { url to it } }.toMap()
    suspend fun getLinkPreview(rawUrl: String): LinkPreviewData?
    suspend fun clearCache()
}

interface WallpaperRepository {
    fun observeWallpaperChanged(viewport: com.flowmessage.system.WallpaperViewport): Flow<WallpaperInfo>
    suspend fun getWallpaperInfo(forceRefresh: Boolean = false): WallpaperInfo
    suspend fun importCustomWallpaper(sourceUri: Uri): Result<WallpaperInfo>
    suspend fun selectWallpaperSource(useSystem: Boolean)
    suspend fun clearCustomWallpaper(): WallpaperInfo
}

interface TtsController {
    suspend fun prepareReadAloud(preset: String)
    val events: Flow<TtsEventType>
    val isSpeaking: StateFlow<Boolean>
    val isLoadingVoice: StateFlow<Boolean>
    suspend fun speak(
        text: String,
        utteranceId: String = java.util.UUID.randomUUID().toString(),
        rate: Float = 1.0f,
        previewPreset: String? = null,
        incomingBody: String? = null,
        headphonesOnly: Boolean = false,
        pressedAt: Long = android.os.SystemClock.elapsedRealtimeNanos()
    )
    fun stop()
    fun stopIfCurrent(utteranceId: String)
    suspend fun isHeadphonesConnected(): Boolean
    fun shutdown()
}

interface HapticController {
    fun attach(view: View) {}
    fun detach(view: View) {}
    fun feedback(action: HapticAction, afterConversationSwipe: Boolean = false) {}
    fun conversationSwipeThresholdChanged(crossed: Boolean) {}
    fun preview(action: HapticAction, config: HapticConfig) {}
    fun dateFilterWheelTick() {}
    fun setEnabled(enabled: Boolean)
    fun tick()
    fun click()
    fun heavyClick()
    fun success()
    fun error()
}
