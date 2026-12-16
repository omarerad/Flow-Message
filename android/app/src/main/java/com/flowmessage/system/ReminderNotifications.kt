package com.flowmessage.system

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.flowmessage.MainActivity
import com.flowmessage.R
import com.flowmessage.data.local.MessageReminder

object ReminderNotifications {
    const val CHANNEL = "message_reminders"
    const val OPEN = "com.flowmessage.reminders.OPEN"

    fun tag(id: String) = "message_reminder_$id"

    fun ensureChannel(context: Context, manager: NotificationManager) =
        NotificationHelper.ensureReminderChannel(context, manager)

    @SuppressLint("MissingPermission")
    fun post(context: Context, manager: NotificationManager, item: MessageReminder, index: Int, showPreview: Boolean) {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).apply {
                action = OPEN
                data = Uri.fromParts("reminder", item.id, null)
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MessageReminderReceiver.ID, item.id)
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val resources = context.notificationResources()
        val progress = if (item.count > 1) {
            resources.getString(R.string.notification_reminder_progress, index + 1, item.count)
        } else resources.getString(R.string.notification_message_reminder)
        val redact = context.flowPrivacy().state.value.redactNotification(item.threadId, item.senderAddress)
        val preview = if (redact) resources.getString(R.string.notification_open_reminder) else item.body.take(4_000)
        val public = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(resources.getString(R.string.notification_message_reminder))
            .setContentText(resources.getString(R.string.unlock_to_view))
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (redact) resources.getString(R.string.notification_message_reminder) else item.sender)
            .setContentText(preview)
            .setSubText(progress)
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview).setSummaryText(progress))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            // Android can reveal PRIVATE content when its lock-screen settings allow sensitive previews.
            .setVisibility(if (showPreview) NotificationCompat.VISIBILITY_PUBLIC else NotificationCompat.VISIBILITY_SECRET)
            .setPublicVersion(public)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, resources.getString(R.string.notification_reminder_open), open)
            .addAction(0, resources.getString(R.string.notification_reminder_snooze), action(context, item, MessageReminderReceiver.SNOOZE))
            .addAction(0, resources.getString(R.string.notification_reminder_done), action(context, item, MessageReminderReceiver.DONE))
            .build()
        manager.notify(tag(item.id), 0, notification)
    }

    private fun action(context: Context, item: MessageReminder, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0, Intent(context, MessageReminderReceiver::class.java).apply {
                this.action = action
                data = Uri.fromParts("reminder-action", "${item.id}/${item.alertToken}", null)
                putExtra(MessageReminderReceiver.ID, item.id)
                putExtra(MessageReminderReceiver.TOKEN, item.alertToken)
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
