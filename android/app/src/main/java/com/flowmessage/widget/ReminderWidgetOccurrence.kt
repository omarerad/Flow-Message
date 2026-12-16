package com.flowmessage.widget

import com.flowmessage.data.local.MessageReminder
import java.time.Instant
import java.time.ZoneId

internal enum class ReminderWidgetStatus { UPCOMING, DUE, OVERDUE }

internal data class ReminderWidgetOccurrence(
    val reminder: MessageReminder,
    val at: Long,
    val status: ReminderWidgetStatus
)

internal fun reminderWidgetOccurrences(
    reminders: List<MessageReminder>,
    options: ReminderWidgetOptions,
    now: Long,
    zone: ZoneId
): List<ReminderWidgetOccurrence> {
    fun date(at: Long) = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
    val today = date(now)
    return reminders.mapNotNull { reminder ->
        if (reminder.markedDone) return@mapNotNull null
        val triggered = reminder.alertToken != null
        val next = reminder.nextAt
        val at = when {
            options.filter == ReminderWidgetFilter.UPCOMING -> next?.takeIf { it > now }
            triggered -> reminder.lastAlertIndex?.let { reminder.schedule.timeOf(it) } ?: reminder.updatedAt
            else -> next
        } ?: return@mapNotNull null
        val status = when {
            at > now -> ReminderWidgetStatus.UPCOMING
            !triggered || date(reminder.updatedAt) < today || (next != null && next <= now) ->
                ReminderWidgetStatus.OVERDUE
            else -> ReminderWidgetStatus.DUE
        }
        val include = when (options.filter) {
            ReminderWidgetFilter.ACTIVE, ReminderWidgetFilter.UPCOMING -> true
            ReminderWidgetFilter.TODAY -> date(at) == today
            ReminderWidgetFilter.TRIGGERED -> triggered
            ReminderWidgetFilter.OVERDUE -> status == ReminderWidgetStatus.OVERDUE
            ReminderWidgetFilter.CONVERSATIONS -> reminder.threadId in options.conversations
        }
        if (include) ReminderWidgetOccurrence(reminder, at, status) else null
    }.sortedWith(compareBy<ReminderWidgetOccurrence> { it.at }.thenBy { it.reminder.id })
}
