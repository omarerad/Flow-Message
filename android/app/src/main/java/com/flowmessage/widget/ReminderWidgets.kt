package com.flowmessage.widget

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.flowmessage.R
import com.flowmessage.system.AppLocales
import com.flowmessage.data.local.DeletedTombstoneDao
import com.flowmessage.data.local.MessageReminder
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.data.repository.WallpaperRepository
import com.flowmessage.system.MessageReminderManager
import com.flowmessage.system.PrivacyController
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class ReminderWidgetData(
    val options: ReminderWidgetOptions,
    val rows: List<ReminderWidgetOccurrence> = emptyList(),
    val conversations: Map<String, Conversation> = emptyMap(),
    val settings: AppSettings = AppSettings(),
    val unavailable: Int? = null,
    val blurredWallpaper: String? = null
)

@Singleton
internal class ReminderWidgets @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val reminders: MessageReminderManager,
    private val privacy: PrivacyController,
    private val sms: SmsRepository,
    private val wallpaper: WallpaperRepository,
    private val tombstones: DeletedTombstoneDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val updates = Mutex()
    private val manager = AppWidgetManager.getInstance(context)
    private var watcher: Job? = null

    fun ids(): IntArray = installedIds(context)

    @Synchronized
    fun watchInstalledWidgets() {
        if (ids().isEmpty()) {
            watcher?.cancel()
            watcher = null
            if (!WidgetUpdates.anyInstalled(context)) ReminderWidgetChanges.cancel(context)
            return
        }
        ReminderWidgetChanges.watch(context)
        if (watcher?.isActive == true) return
        watcher = scope.launch {
            combine(reminders.reminders, reminders.appSettings, privacy.state, tombstones.observeAll()) { _, _, _, _ -> Unit }
                .conflate()
                .collect { refresh() }
        }
    }

    suspend fun configure(id: Int, config: WidgetConfig): Boolean = withContext(Dispatchers.IO) {
        updates.withLock {
            if (id !in ids()) return@withLock false
            try {
                val options = ReminderWidgetOptions()
                val data = load(setOf(options)).getValue(options)
                if (id !in ids()) return@withLock false
                manager.updateAppWidget(id, designed(id, config, data))
                WidgetStore(context).put(id, config)
                watchInstalledWidgets()
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("ReminderWidget", "Could not configure reminder widget " + id, failure)
                false
            }
        }
    }

    private fun designed(id: Int, config: WidgetConfig, data: ReminderWidgetData): android.widget.RemoteViews {
        val localized = AppLocales.localizedContext(context)
        val row = data.rows.firstOrNull()
        val content = WidgetContent(
            rows = listOfNotNull(row?.let {
                WidgetEntry(
                    title = localized.getString(when (it.status) {
                        ReminderWidgetStatus.UPCOMING -> R.string.widget_reminder_upcoming
                        ReminderWidgetStatus.DUE -> R.string.widget_reminders_due
                        ReminderWidgetStatus.OVERDUE -> R.string.widget_reminders_overdue
                    }),
                    body = it.reminder.body.ifBlank { localized.getString(R.string.widget_reminders_attachment) },
                    at = it.at
                )
            }),
            empty = localized.getString(data.unavailable ?: R.string.widget_reminders_empty)
        )
        val kind = WidgetKind.REMINDERS
        return DesignedWidgetViews.forHost(context, kind, id) { extent ->
            DesignedWidgetViews(localized, kind, config, content, extent, id, row).render()
        }
    }

    suspend fun refresh(widgetIds: IntArray = ids(), nextReminder: String? = null) = withContext(Dispatchers.IO) {
        if (widgetIds.isEmpty()) return@withContext
        updates.withLock {
            try {
                val installed = ids().toSet()
                val store = WidgetStore(context)
                val configured = widgetIds.filter { it in installed && (store.has(it) ||
                    ReminderWidgetOptions.prefs(context, it).contains("mode")) }
                if (configured.isEmpty()) return@withLock
                val options = ReminderWidgetOptions()
                val data = load(setOf(options)).getValue(options)
                configured.forEach { id ->
                    val saved = if (store.has(id)) store.get(id) else WidgetConfig(
                        appearance = WidgetAppearance(style = ReminderWidgetOptions.read(context, id).style)
                    )
                    val preset = saved.fixedDesign(WidgetKind.REMINDERS, context)
                    manager.updateAppWidget(id, designed(id, preset, data))
                    if (saved.design == null) store.put(id, preset)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("ReminderWidget", "Could not update reminders", failure)
            }
        }
    }

    suspend fun load(options: Set<ReminderWidgetOptions>): Map<ReminderWidgetOptions, ReminderWidgetData> {
        val state = privacy.state.first { it.ready }
        val settings = reminders.appSettings.first()
        val unavailable = when {
            state.appEnabled || state.unavailable -> com.flowmessage.R.string.widget_reminders_protected
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED ->
                com.flowmessage.R.string.widget_reminders_unavailable
            else -> null
        }
        val blurredUri = if (options.any { it.style == ReminderWidgetStyle.BLURRED }) {
            wallpaper.getWallpaperInfo().uri
        } else null
        if (unavailable != null) return options.associateWith {
            ReminderWidgetData(it, settings = settings, unavailable = unavailable, blurredWallpaper = blurredUri)
        }

        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val open = reminders.reminders.first().filterNot { state.notificationTargetsLockedChat(it.threadId, it.senderAddress) }
        val candidates = options.associateWith { reminderWidgetOccurrences(open, it, now, zone) }
        val originals = candidates.values.flatten().map { it.reminder }.distinctBy { it.id }
            .groupBy(MessageReminder::threadId)
            .values.flatMap { threadReminders ->
                val messages = sms.getMessagesForThread(threadReminders.first().threadId, forceRefresh = true)
                    .associateBy { it.id }
                threadReminders.filter { messages[it.messageId]?.dateTimestamp == it.messageTime }
            }.map { it.id }.toSet()
        val conversations = if (originals.isEmpty()) emptyMap() else
            sms.loadConversations(forceRefresh = true).associateBy { it.id }
        return candidates.mapValues { (config, rows) ->
            ReminderWidgetData(config, rows.filter { it.reminder.id in originals }, conversations, settings,
                blurredWallpaper = blurredUri)
        }
    }

    suspend fun perform(action: String, id: String, generation: String?, alertToken: String?) {
        val reminder = reminders.get(id) ?: return
        val state = privacy.state.first { it.ready }
        if (!state.allowNotificationAction(reminder.threadId, reminder.senderAddress)) return
        when (action) {
            ReminderWidgetClickActivity.DONE -> reminders.markDone(id, expectedGeneration = generation ?: return)
            ReminderWidgetClickActivity.SNOOZE -> reminders.snooze(id, alertToken ?: return)
        }
        refresh()
    }

    companion object {
        fun installedIds(context: Context): IntArray = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, ReminderWidgetProvider::class.java))
    }
}
