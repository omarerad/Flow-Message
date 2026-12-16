package com.flowmessage.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.flowmessage.FlowMessageApp
import com.flowmessage.widget.ReminderWidgets
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MessageReminderReceiver : BroadcastReceiver() {
    @Inject lateinit var reminders: MessageReminderManager

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val id = intent.getStringExtra(ID)
                val token = intent.getStringExtra(TOKEN)
                when (intent.action) {
                    DUE -> if (id != null) {
                        val generation = intent.getStringExtra(GENERATION) ?: return@launch
                        reminders.deliver(id, generation, intent.getLongExtra(AT, 0))
                        val widgetIds = ReminderWidgets.installedIds(context)
                        if (widgetIds.isNotEmpty()) {
                            (context.applicationContext as FlowMessageApp).reminderWidgets.refresh(widgetIds)
                        }
                    }
                    SNOOZE, DONE -> if (id != null && token != null) {
                        enqueueAction(context, checkNotNull(intent.action), id, token)
                    }
                    else -> reminders.restorePending()
                }
            } catch (_: Exception) {
                Log.w("MessageReminders", "Could not process reminder operation")
            } finally {
                pending.finish()
            }
        }
    }

    private fun enqueueAction(context: Context, action: String, id: String, token: String) {
        val request = OneTimeWorkRequestBuilder<ReminderActionWorker>()
            .setInputData(workDataOf(ACTION to action, ID to id, TOKEN to token))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }
        WorkManager.getInstance(context)
            .enqueueUniqueWork("reminder-action-$action-$token", ExistingWorkPolicy.KEEP, request.build())
            .result.get(5, TimeUnit.SECONDS)
    }

    companion object {
        const val DUE = "com.flowmessage.reminders.DUE"
        const val SNOOZE = "com.flowmessage.reminders.SNOOZE"
        const val DONE = "com.flowmessage.reminders.DONE"
        const val ID = "reminder_id"
        const val GENERATION = "reminder_generation"
        const val AT = "reminder_at"
        const val TOKEN = "reminder_alert_token"
        const val ACTION = "reminder_action"
    }
}

@HiltWorker
class ReminderActionWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val reminders: MessageReminderManager
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(MessageReminderReceiver.ID) ?: return Result.failure()
        val token = inputData.getString(MessageReminderReceiver.TOKEN) ?: return Result.failure()
        return try {
            when (inputData.getString(MessageReminderReceiver.ACTION)) {
                MessageReminderReceiver.SNOOZE -> reminders.snooze(id, token)
                MessageReminderReceiver.DONE -> reminders.markDone(id, token)
                else -> return Result.failure()
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}
