package com.flowmessage.widget

import com.flowmessage.system.AppLocales
import com.flowmessage.R
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.ContextCompat
import com.flowmessage.ui.avatar.loadProfileAvatar
import com.flowmessage.data.local.ThreadMetadataDao
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.ProfileField
import com.flowmessage.data.model.ScheduledMessageStatus
import com.flowmessage.data.model.sharingMessage
import com.flowmessage.data.repository.ScheduledSmsRepository
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.PrivacyController
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

internal data class WidgetEntry(
    val key: String = "",
    val title: String = "",
    val body: String = "",
    val at: Long = 0,
    val address: String = "",
    val photo: String = "",
    val thread: String = "",
    val message: String = "",
    val count: Int = 0,
    val mms: Boolean = false,
    val outgoing: Boolean = false,
    val media: String = "",
    val icon: Int? = null,
    val route: String = ""
)

internal data class WidgetContent(
    val rows: List<WidgetEntry> = emptyList(),
    val total: Int = 0,
    val threads: Int = 0,
    val heading: String? = null,
    val empty: String? = null,
    val detail: String? = null,
    val shareText: String = "",
    val settings: AppSettings = AppSettings(),
    val profileAvatar: Bitmap? = null,
    val accessRequired: Boolean = false
)

@Singleton
internal class WidgetData @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val sms: SmsRepository,
    private val scheduled: ScheduledSmsRepository,
    private val settings: SettingsRepository,
    private val privacy: PrivacyController,
    private val metadata: ThreadMetadataDao
) {
    suspend fun conversations(): List<Conversation> {
        val state = privacy.state.first { it.ready }
        if (state.appEnabled || state.unavailable || !hasMessages()) return emptyList()
        return sms.loadConversations(forceRefresh = true).filterNot {
            it.isBlocked || state.notificationTargetsLockedChat(it.id, it.phoneNumber)
        }
    }

    suspend fun pickMessages(thread: String): List<Message> {
        if (conversations().none { it.id == thread }) return emptyList()
        return sms.getMessagesForThread(thread, forceRefresh = true)
            .filterNot { it.isScheduled }.takeLast(80).asReversed()
    }

    suspend fun snapshot(kind: WidgetKind, config: WidgetConfig): WidgetContent =
        snapshots(listOf(kind to config)).single()

    suspend fun snapshots(requests: List<Pair<WidgetKind, WidgetConfig>>): List<WidgetContent> {
        val prefs = settings.getSettings()
        val resources = AppLocales.localizedContext(context).resources
        val attachment = resources.getString(R.string.widget_reminders_attachment)
        val state = privacy.state.first { it.ready }
        val canRead = hasMessages()
        val open = if (requests.any { it.first !in setOf(WidgetKind.PROFILE, WidgetKind.ACTIONS) } &&
            !state.appEnabled && !state.unavailable && canRead) conversations() else emptyList()
        val cache = mutableMapOf<String, List<Message>>()
        suspend fun messages(conversation: Conversation) = cache.getOrPut(conversation.id) {
            sms.getMessagesForThread(conversation.id, forceRefresh = true).filterNot { it.isScheduled }
        }
        val bookmarks = if (requests.any { it.first == WidgetKind.SAVED } && open.isNotEmpty()) {
            metadata.observeAll().first().filter { it.favoriteMessageIdsJson != "[]" }.map { it.threadId }.toSet()
        } else emptySet()
        val output = requests.map { (kind, config) ->
            val limit = config.max.coerceIn(1, 16)
            val selected = config.ids.mapNotNull { id -> open.firstOrNull { it.id == id } }
            val source = if (config.ids.isEmpty()) open else selected
            val unread = source.filter { it.unreadCount > 0 }
            val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(config.hours.coerceIn(1, 720).toLong())
            val unavailable = when {
                kind == WidgetKind.ACTIONS -> null
                state.appEnabled || state.unavailable -> resources.getString(R.string.widget_open_protected)
                kind != WidgetKind.PROFILE && !canRead -> resources.getString(R.string.widget_reminders_unavailable)
                else -> null
            }
            if (unavailable != null) return@map WidgetContent(empty = unavailable, settings = prefs, accessRequired = true)
            when (kind) {
                WidgetKind.PROFILE -> profile(config, prefs)
                WidgetKind.ACTIONS -> WidgetContent(rows = config.shortcuts.mapNotNull { shortcut ->
                    WidgetShortcut.entries.firstOrNull { it.name == shortcut }?.let {
                        WidgetEntry(it.name, it.label, icon = it.icon, route = it.route)
                    }
                }, empty = resources.getString(R.string.widget_choose_shortcuts), settings = prefs)
                WidgetKind.COUNTER -> WidgetContent(total = unread.sumOf { it.unreadCount }, threads = unread.size,
                    empty = resources.getString(R.string.widget_reminders_caught_up), settings = prefs)
                WidgetKind.SLIDING -> {
                    val rows = mutableListOf<WidgetEntry>()
                    for (conversation in unread.sortedByDescending { it.lastMessageTimestamp }) {
                        val oldest = rows.minOfOrNull { it.at } ?: cutoff
                        if (conversation.lastMessageTimestamp < cutoff ||
                            config.descending && rows.size >= limit && conversation.lastMessageTimestamp < oldest) break
                        val eligible = messages(conversation).filter { it.unread && it.dateTimestamp >= cutoff }
                        val candidates = if (config.descending) eligible.takeLast(limit) else eligible.take(limit)
                        rows += candidates.map { conversation.entry(attachment, it) }
                        rows.sortWith(if (config.descending) compareByDescending { it.at } else compareBy { it.at })
                        if (rows.size > limit) rows.subList(limit, rows.size).clear()
                    }
                    WidgetContent(rows, empty = resources.getString(R.string.widget_reminders_caught_up), detail = resources.getString(R.string.home_empty_unread), settings = prefs)
                }
                WidgetKind.INBOX -> WidgetContent(
                    rows = unread.sortedByDescending { it.lastMessageTimestamp }.let { if (config.descending) it else it.asReversed() }
                        .take(limit).map { conversation ->
                            val latest = messages(conversation).lastOrNull { it.unread }
                            conversation.entry(attachment, latest).copy(count = conversation.unreadCount)
                        },
                    total = unread.sumOf { it.unreadCount }, empty = resources.getString(R.string.widget_no_unread_conversations), settings = prefs
                )
                WidgetKind.FAVORITES -> WidgetContent(
                    rows = (if (config.ids.isEmpty()) open.filter { it.isFavorite } else selected).take(limit).map { it.entry(attachment) },
                    empty = resources.getString(R.string.widget_add_favorites), settings = prefs
                )
                WidgetKind.CONTACT -> WidgetContent(rows = selected.take(1).map { it.entry(attachment) },
                    empty = resources.getString(R.string.widget_choose_contact), settings = prefs)
                WidgetKind.CONVERSATION -> {
                    val conversation = selected.firstOrNull()
                    val rows = if (conversation == null) emptyList() else messages(conversation).takeLast(limit)
                        .let { if (config.descending) it.asReversed() else it }.map { conversation.entry(attachment, it) }
                    WidgetContent(rows, heading = conversation?.title,
                        empty = if (conversation == null) resources.getString(R.string.adaptive_select_conversation) else resources.getString(R.string.widget_no_messages_yet), settings = prefs)
                }
                WidgetKind.PINNED -> {
                    val conversation = selected.firstOrNull()
                    val message = conversation?.let { messages(it).firstOrNull { item ->
                        item.id == config.messageId && item.dateTimestamp == config.messageTime
                    } }
                    WidgetContent(rows = if (conversation != null && message != null) listOf(conversation.entry(attachment, message)) else emptyList(),
                        empty = if (config.messageId.isBlank()) resources.getString(R.string.widget_choose_message) else resources.getString(R.string.widget_message_unavailable), settings = prefs)
                }
                WidgetKind.SAVED -> {
                    val rows = source.filter { it.id in bookmarks }.flatMap { conversation ->
                        val favorites = sms.getFavoriteMessageIds(conversation.id)
                        if (favorites.isEmpty()) emptyList() else messages(conversation).filter { it.id in favorites }.takeLast(limit)
                            .map { conversation.entry(attachment, it) }
                    }.sortedByDescending { it.at }.take(limit)
                    WidgetContent(rows, empty = resources.getString(R.string.widget_no_saved_messages), settings = prefs)
                }
                WidgetKind.MEDIA -> {
                    val rows = source.sortedByDescending { it.lastMessageTimestamp }.take(60).flatMap { conversation ->
                        messages(conversation).asReversed().filter { it.sender == MessageSender.THEM }
                            .flatMap { msg ->
                                msg.attachments.filter { part ->
                                    part.uri != null && when (config.media) {
                                        "Images only" -> part.mimeType.startsWith("image/")
                                        "Images and videos" -> part.mimeType.startsWith("image/") || part.mimeType.startsWith("video/")
                                        else -> true
                                    }
                                }.map { part ->
                                    conversation.entry(attachment, msg).copy(
                                        key = "${msg.id}/${part.id}",
                                        body = part.fileName ?: part.mimeType.substringBefore('/').replaceFirstChar(Char::uppercase),
                                        media = part.uri.orEmpty().takeIf { part.mimeType.startsWith("image/") }.orEmpty()
                                    )
                                }
                            }.take(limit)
                    }.sortedByDescending { it.at }.take(limit)
                    WidgetContent(rows, empty = resources.getString(R.string.widget_no_recent_attachments), settings = prefs)
                }
                WidgetKind.DRAFTS -> WidgetContent(loadDrafts(open, limit), empty = resources.getString(R.string.widget_no_drafts), settings = prefs)
                WidgetKind.SCHEDULED -> WidgetContent(
                    scheduled.observeScheduledMessages().first().filter { item ->
                        item.status in setOf(ScheduledMessageStatus.SCHEDULED, ScheduledMessageStatus.FAILED, ScheduledMessageStatus.MISSED) &&
                            !state.notificationTargetsLockedChat(item.conversationId, item.recipientAddress) &&
                            (config.ids.isEmpty() || item.conversationId in config.ids)
                    }.sortedBy { it.scheduledTime }.take(limit).map { item ->
                        val conversation = open.firstOrNull { it.id == item.conversationId }
                        WidgetEntry(item.id, conversation?.title ?: item.recipientName ?: item.recipientAddress,
                            item.messageBody, item.scheduledTime, item.recipientAddress, conversation?.photoUri.orEmpty(),
                            route = "scheduled")
                    },
                    empty = resources.getString(R.string.widget_no_scheduled_messages), settings = prefs
                )
                WidgetKind.REMINDERS -> WidgetContent(empty = resources.getString(R.string.widget_reminders_empty), detail = resources.getString(R.string.widget_reminders_caught_up), settings = prefs)
            }
        }
        return output
    }

    private suspend fun profile(config: WidgetConfig, prefs: AppSettings): WidgetContent {
        val hour = LocalTime.now().hour
        val resources = AppLocales.localizedContext(context).resources
        val greeting = resources.getString(
            when (hour) {
                in 5..11 -> R.string.greeting_morning
                in 12..16 -> R.string.greeting_afternoon
                in 17..20 -> R.string.greeting_evening
                else -> R.string.greeting_night
            }
        )
        val profile = prefs.userProfile
        val fields = ProfileField.entries.filter { it.name in config.profileFields }.toSet()
        val name = profile.name.takeIf { ProfileField.NAME in fields && config.showName }.orEmpty()
        val body = fields.filterNot { it == ProfileField.NAME }.mapNotNull { field ->
            field.value(profile).trim().takeIf { it.isNotBlank() }
        }.joinToString("\n")
        val text = profile.sharingMessage(prefs.profileMessageFormat,
            fields.filterNot { it == ProfileField.NAME && !config.showName }.toSet())
        val avatar = if (config.showPhoto) loadProfileAvatar(context, profile)?.asAndroidBitmap() else null
        return WidgetContent(
            rows = if (text.isBlank() && avatar == null) emptyList() else listOf(
                WidgetEntry("profile", name.ifBlank { resources.getString(R.string.widget_profile_default_name) }, body, route = "settings")
            ),
            heading = greeting, empty = resources.getString(R.string.widget_profile_set_up), shareText = text, settings = prefs,
            profileAvatar = avatar
        )
    }

    private fun loadDrafts(open: List<Conversation>, limit: Int): List<WidgetEntry> = runCatching {
        val columns = arrayOf("_id", "thread_id", "address", "body", "date")
        context.contentResolver.query(Uri.parse("content://sms/draft"), columns, null, null, "date DESC")?.use { rows ->
            buildList {
                while (size < limit && rows.moveToNext()) {
                    val thread = rows.getString(1).orEmpty()
                    val address = rows.getString(2).orEmpty()
                    val conversation = open.firstOrNull { it.id == thread }
                    val gate = privacy.state.value
                    if (gate.notificationTargetsLockedChat(thread, address)) continue
                    add(WidgetEntry(rows.getString(0).orEmpty(), conversation?.title ?: address, rows.getString(3).orEmpty(),
                        rows.getLong(4), address, conversation?.photoUri.orEmpty(), route = "compose"))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())

    private fun hasMessages() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
}

private val Message.unread get() = sender == MessageSender.THEM && status == MessageStatus.DELIVERED

private fun Conversation.entry(attachment: String, message: Message? = null): WidgetEntry = WidgetEntry(
    key = message?.id ?: id,
    title = title,
    body = message?.takeUnless { it.isOtp || com.flowmessage.system.OtpExtractor.detectOtp(it.text).isOtp }?.let { it.text.ifBlank { it.subject ?: if (it.isMms) attachment else "" } }.orEmpty(),
    at = message?.dateTimestamp ?: 0,
    address = message?.senderAddress ?: phoneNumber.orEmpty(),
    photo = photoUri.orEmpty(),
    thread = id,
    message = message?.id.orEmpty(),
    count = unreadCount,
    mms = message?.isMms == true,
    outgoing = message?.sender == MessageSender.ME
)
