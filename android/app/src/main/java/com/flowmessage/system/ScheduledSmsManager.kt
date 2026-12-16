package com.flowmessage.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.flowmessage.data.local.ScheduledSmsDao
import com.flowmessage.data.model.ScheduledMessage
import com.flowmessage.data.model.ScheduledMessageStatus
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object ScheduledSmsManager {
    private const val TAG = "ScheduledSmsManager"
    private val dispatchLock = Mutex()

    // Repository mutations and broadcast delivery run in the same app process.
    internal suspend fun <T> coordinate(block: suspend () -> T): T =
        withContext(Dispatchers.IO) {
            dispatchLock.withLock { withContext(NonCancellable) { block() } }
        }

    internal fun triggerIntent(context: Context, item: ScheduledMessage): Intent =
        Intent(context, ScheduledSmsReceiver::class.java).apply {
            action = ScheduledSmsReceiver.ACTION_TRIGGER_SCHEDULED_SMS
            data = Uri.fromParts("scheduled-sms", item.id, null)
            putExtra(ScheduledSmsReceiver.EXTRA_SCHEDULED_ID, item.id)
            putExtra(ScheduledSmsReceiver.EXTRA_SCHEDULE_REVISION, item.updatedAt)
        }

    internal fun canDispatch(item: ScheduledMessage, expectedRevision: Long?, now: Long): Boolean {
        val dueAt = item.nextRetryTime.takeIf { it > 0 } ?: item.scheduledTime
        return item.status == ScheduledMessageStatus.SCHEDULED && dueAt <= now &&
            (expectedRevision == null || expectedRevision == item.updatedAt)
    }

    // If a scheduled message is more than 15 minutes overdue upon reboot, mark as Missed
    const val OVERDUE_THRESHOLD_MILLIS = 15 * 60 * 1000L

    fun scheduleAlarm(context: Context, item: ScheduledMessage, allowLate: Boolean = false) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val triggerTime = if (item.nextRetryTime > 0L) item.nextRetryTime else item.scheduledTime

            val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            val intent = triggerIntent(context, item).putExtra(ScheduledSmsReceiver.EXTRA_ALLOW_LATE, allowLate || !exact)

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                item.id.hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (exact) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                } else {
                    Log.w(TAG, "Exact alarms permission not granted, using setAndAllowWhileIdle")
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTime, pendingIntent)
            }

            Log.d(TAG, "Scheduled alarm for message ${item.id} at $triggerTime")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to schedule alarm for ${item.id}", e)
        }
    }

    fun cancelAlarm(context: Context, id: String) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val modernAction = ScheduledSmsReceiver.ACTION_TRIGGER_SCHEDULED_SMS
            val identities = listOf(
                modernAction to Uri.fromParts("scheduled-sms", id, null),
                modernAction to null,
                ScheduledSmsReceiver.LEGACY_ACTION_TRIGGER_SCHEDULED_SMS to null
            )
            for ((actionName, uri) in identities) {
                val intent = Intent(context, ScheduledSmsReceiver::class.java).apply {
                    action = actionName
                    data = uri
                }
                PendingIntent.getBroadcast(
                    context, id.hashCode(), intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )?.let {
                    alarmManager.cancel(it)
                    it.cancel()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to cancel alarm for $id", e)
        }
    }

    suspend fun rescheduleAllPending(
        context: Context,
        dao: ScheduledSmsDao,
        eventBus: SmsEventBus,
        markOverdueMissed: Boolean = true
    ) {
        val pendingList = dao.getPending()
        val now = System.currentTimeMillis()
        Log.d(TAG, "Rescheduling all pending scheduled SMS (${pendingList.size} found)")

        for (entity in pendingList) {
            val item = entity.toDomain()
            if (item.status != ScheduledMessageStatus.SCHEDULED) continue
            val targetTime = if (item.nextRetryTime > 0L) item.nextRetryTime else item.scheduledTime

            if (markOverdueMissed && item.attemptCount == 0 && now - item.scheduledTime > OVERDUE_THRESHOLD_MILLIS) {
                Log.w(TAG, "Message ${item.id} missed scheduled window by > 15m; marking Missed")
                val updatedEntity = entity.copy(
                    status = ScheduledMessageStatus.MISSED.id,
                    nextRetryTime = 0L,
                    lastError = "Device was powered off during scheduled time",
                    updatedAt = now
                )
                dao.upsert(updatedEntity)
                eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(updatedEntity.toDomain()))
            } else {
                val effectiveTime = if (targetTime <= now) now + 500L else targetTime
                scheduleAlarm(context, item.copy(scheduledTime = effectiveTime), allowLate = !markOverdueMissed)
            }
        }
    }
}
