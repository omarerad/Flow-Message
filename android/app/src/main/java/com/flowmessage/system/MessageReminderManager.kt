package com.flowmessage.system

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.AtomicFile
import androidx.core.app.NotificationManagerCompat
import androidx.room.withTransaction
import com.flowmessage.data.local.AppDatabase
import com.flowmessage.data.local.MessageReminder
import com.flowmessage.data.local.ReminderSchedule
import com.flowmessage.data.local.ReminderSource
import com.flowmessage.data.repository.SettingsRepository
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.ui.navigation.Route
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class MessageReminderManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val settings: SettingsRepository,
    private val sms: SmsRepository
) {
    private val dao = database.messageReminderDao()
    private val mutex = Mutex()
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val installationId by lazy {
        val marker = AtomicFile(File(context.noBackupFilesDir, "reminder-installation"))
        try {
            marker.readFully().decodeToString()
        } catch (_: FileNotFoundException) {
            val id = newToken()
            val stream = marker.startWrite()
            try {
                stream.write(id.encodeToByteArray())
                marker.finishWrite(stream)
            } catch (failure: IOException) {
                marker.failWrite(stream)
                throw failure
            }
            id
        }
    }

    val reminders = dao.observeAll()
    val appSettings = settings.settings
    fun observe(id: String) = dao.observe(id)
    suspend fun get(id: String) = dao.get(id)
    fun observeActive(threadId: String) = dao.observeActive(threadId)
        .map { reminders -> reminders.associateBy { it.messageId } }
        .distinctUntilChanged()

    suspend fun contactName(address: String): String? = withContext(Dispatchers.IO) {
        NotificationHelper.resolveContactDisplayName(context, address)
    }

    suspend fun originalRoute(item: MessageReminder): Route.Chat? {
        val messages = sms.getMessagesForThread(item.threadId, forceRefresh = true)
        val original = messages.any { it.id == item.messageId && it.dateTimestamp == item.messageTime }
        if (!original && messages.isEmpty() && sms.loadConversations(forceRefresh = true).none { it.id == item.threadId }) {
            return null
        }
        return Route.Chat(item.threadId, reminderMessageId = item.messageId, reminderMessageTime = item.messageTime)
    }

    fun canScheduleExactly() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    fun notificationSettingsIntent(): Intent {
        ReminderNotifications.ensureChannel(context, notifications)
        return if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        } else {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_CHANNEL_ID, ReminderNotifications.CHANNEL)
        }.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }

    private fun notificationsEnabled(): Boolean {
        ReminderNotifications.ensureChannel(context, notifications)
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            notifications.getNotificationChannel(ReminderNotifications.CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    suspend fun save(source: ReminderSource, schedule: ReminderSchedule, replacingId: String?): Boolean = serialized {
        val now = System.currentTimeMillis()
        require(schedule.isValid(now)) { "Choose a future time and valid reminder settings." }
        if (!notificationsEnabled()) throw ReminderNotificationsDisabled()
        val old = replacingId?.let { dao.get(it) ?: error("This reminder no longer exists.") }
        val active = dao.active(source.threadId, source.messageId)
        check(active == null || active.id == old?.id) { "This message already has an active reminder." }

        val reuse = old?.takeIf { it.active }
        val reminder = MessageReminder(
            id = reuse?.id ?: newToken(),
            threadId = source.threadId,
            messageId = source.messageId,
            sender = source.sender,
            outgoing = source.outgoing,
            body = source.body,
            messageTime = source.messageTime,
            senderAddress = source.senderAddress,
            firstAt = schedule.firstAt,
            count = schedule.count,
            intervalMinutes = schedule.intervalMinutes,
            generation = newToken(),
            installationId = installationId,
            createdAt = reuse?.createdAt ?: now,
            updatedAt = now,
            previousDeliveries = reuse?.let { it.previousDeliveries + it.delivered } ?: 0
        )
        val exact = register(reminder)
        try {
            database.withTransaction {
                dao.save(reminder)
                if (old != null && reuse == null && old.alertToken != null) {
                    dao.save(old.copy(alertToken = null))
                }
            }
        } catch (failure: Exception) {
            cancelAlarm(reminder)
            throw failure
        }
        if (old != null) {
            cancelAlarm(old)
            dismiss(old)
        }
        exact
    }

    suspend fun markDone(id: String, alertToken: String? = null, expectedGeneration: String? = null) = serialized {
        val item = dao.get(id) ?: return@serialized
        if (alertToken != null && item.alertToken != alertToken) return@serialized
        if (expectedGeneration != null && item.generation != expectedGeneration) return@serialized
        val now = System.currentTimeMillis()
        dao.save(item.copy(
            markedDone = true, completedAt = now, updatedAt = now, snoozeAt = null,
            alertToken = null, schedulingError = null
        ))
        cancelAlarm(item)
        dismiss(item)
    }

    suspend fun delete(id: String) = serialized {
        val item = dao.get(id) ?: return@serialized
        dao.delete(item)
        runCatching { cancelAlarm(item) }.onFailure {
            android.util.Log.w("MessageReminderManager", "Could not remove an obsolete reminder alarm", it)
        }
        runCatching { dismiss(item) }.onFailure {
            android.util.Log.w("MessageReminderManager", "Could not dismiss a deleted reminder notification", it)
        }
        Unit
    }

    suspend fun snooze(id: String, alertToken: String): Unit = serialized {
        val item = dao.get(id) ?: return@serialized
        if (item.alertToken != alertToken || item.markedDone || item.installationId != installationId) return@serialized
        val active = dao.active(item.threadId, item.messageId)
        if (active != null && active.id != id) {
            dismiss(item)
            return@serialized
        }
        val now = System.currentTimeMillis()
        // The next scheduled occurrence replaces a snooze when it falls within the snooze window.
        val target = now + 10 * 60_000L
        val next = item.repeatAt
        val at = target.takeIf { next == null || it < next }
        val updated = item.copy(
            generation = newToken(), updatedAt = now, alertToken = null, snoozeAt = at,
            completedAt = if (at == null) item.completedAt else null
        )
        if (!registerAndSave(updated, item)) return@serialized
        dismiss(item)
    }

    suspend fun deliver(id: String, generation: String, expectedAt: Long) = serialized {
        val item = dao.get(id) ?: return@serialized
        if (item.generation == generation && item.nextAt == expectedAt) reconcile(item)
    }

    suspend fun restorePending() = serialized {
        dao.pending().forEach { reconcile(it) }
    }

    private suspend fun reconcile(item: MessageReminder) {
        if (item.installationId != installationId) {
            saveError(item, "Reschedule to activate on this device.")
            return
        }
        if (!notificationsEnabled()) {
            saveError(item, "Notifications are disabled.")
            return
        }
        val now = System.currentTimeMillis()
        val due = item.dueOccurrence(now)
        val snoozeDue = item.snoozeAt?.let { it <= now } == true
        if (due == null && !snoozeDue) {
            registerAndSave(item.copy(schedulingError = null), item)
            return
        }

        val alertIndex = due ?: item.lastAlertIndex ?: return
        val updated = item.copy(
            nextIndex = due?.plus(1) ?: item.nextIndex,
            delivered = item.delivered + if (due == null) 0 else 1,
            lastAlertIndex = alertIndex,
            alertToken = newToken(),
            snoozeAt = null,
            updatedAt = now,
            schedulingError = null
        ).let { if (it.active) it else it.copy(completedAt = now) }

        val previews = settings.getSettings().lockScreenNotifications
        if (!registerAndSave(updated, item)) return
        try {
            ReminderNotifications.post(context, notifications, updated, alertIndex, previews)
        } catch (_: SecurityException) {
            cancelAlarm(updated)
            saveError(item, "Notifications are disabled.")
        } catch (_: RuntimeException) {
            cancelAlarm(updated)
            saveError(item, "Couldn’t display the reminder notification.")
        }
    }

    private suspend fun registerAndSave(updated: MessageReminder, previous: MessageReminder): Boolean {
        try {
            register(updated)
        } catch (_: RuntimeException) {
            saveError(previous, "Couldn’t schedule the next reminder.")
            return false
        }
        if (updated != previous) {
            try {
                dao.save(updated)
            } catch (failure: Exception) {
                if (updated.generation != previous.generation || updated.nextAt != previous.nextAt) cancelAlarm(updated)
                throw failure
            }
        }
        if (updated.generation != previous.generation || updated.nextAt != previous.nextAt) cancelAlarm(previous)
        return true
    }

    private suspend fun saveError(item: MessageReminder, error: String) {
        if (item.schedulingError != error) dao.save(item.copy(schedulingError = error))
    }

    private fun register(item: MessageReminder): Boolean {
        val due = item.nextAt ?: return true
        val pending = checkNotNull(alarmIntent(item, PendingIntent.FLAG_UPDATE_CURRENT))
        if (canScheduleExactly()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, pending)
                return true
            } catch (_: SecurityException) {
                // Access can change between the capability check and the call.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, pending)
        return false
    }

    private fun cancelAlarm(item: MessageReminder) {
        alarmIntent(item, PendingIntent.FLAG_NO_CREATE)?.let {
            alarms.cancel(it)
            it.cancel()
        }
    }

    private fun alarmIntent(item: MessageReminder, flag: Int): PendingIntent? {
        val at = item.nextAt ?: return null
        return PendingIntent.getBroadcast(
            context, 0, Intent(context, MessageReminderReceiver::class.java).apply {
                action = MessageReminderReceiver.DUE
                data = Uri.fromParts("reminder-alarm", "${item.id}/${item.generation}/$at", null)
                putExtra(MessageReminderReceiver.ID, item.id)
                putExtra(MessageReminderReceiver.GENERATION, item.generation)
                putExtra(MessageReminderReceiver.AT, at)
            }, flag or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun dismiss(item: MessageReminder) = notifications.cancel(ReminderNotifications.tag(item.id), 0)

    private suspend fun <T> serialized(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { mutex.withLock { withContext(NonCancellable) { block() } } }

    private fun newToken(): String = UUID.randomUUID().toString()
}

class ReminderNotificationsDisabled : IllegalStateException("Enable reminder notifications in Android settings.")
