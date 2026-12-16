package com.flowmessage.data.model

import com.flowmessage.data.local.MessageReminder
import com.flowmessage.data.local.ReminderSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageReminderTest {
    private val first = 1_800_000_000_000L
    private val quarterHour = 15 * 60_000L

    @Test
    fun countIncludesTheFirstAlertAndIntervalsStayAnchored() {
        val item = reminder()
        assertEquals(first, item.nextAt)
        assertEquals(first + quarterHour * 2, item.schedule.timeOf(item.count - 1))
        assertNull(item.dueOccurrence(first - 1))
        assertEquals(0, item.dueOccurrence(first))
        assertEquals(first + quarterHour, item.copy(nextIndex = 1).nextAt)
        assertNull(item.copy(nextIndex = 3).nextAt)
    }

    @Test
    fun delayedAlarmChoosesOneCatchUpOccurrenceAndKeepsFutureTimes() {
        val item = reminder()
        val now = first + quarterHour + 60_000L
        assertEquals(1, item.dueOccurrence(now))
        val reconciled = item.copy(nextIndex = 2, delivered = 1)
        assertEquals(first + quarterHour * 2, reconciled.nextAt)
        assertNull(reconciled.dueOccurrence(now))
        assertEquals(2, reconciled.dueOccurrence(first + quarterHour * 10))
    }

    @Test
    fun snoozeCanKeepTheFinalAlertActiveWithoutAddingOccurrences() {
        val snoozeAt = first + quarterHour
        val item = reminder().copy(count = 1, nextIndex = 1, delivered = 1, snoozeAt = snoozeAt)
        assertEquals(snoozeAt, item.nextAt)
        assertNull(item.dueOccurrence(snoozeAt))
        assertFalse(item.copy(snoozeAt = null).active)
    }

    @Test
    fun markedDoneSequenceHasNoRemainingRepeat() {
        assertFalse(reminder().copy(markedDone = true).active)
    }

    @Test
    fun validityRejectsPastDatesAndUnsupportedCountsAndIntervals() {
        val schedule = ReminderSchedule(first, 100, 1)
        assertTrue(schedule.isValid(first - 1))
        assertFalse(schedule.isValid(first))
        assertFalse(schedule.copy(count = 0).isValid(0))
        assertFalse(schedule.copy(count = 101).isValid(0))
        assertFalse(schedule.copy(intervalMinutes = 0).isValid(0))
        assertFalse(schedule.copy(intervalMinutes = ReminderSchedule.MAX_INTERVAL_MINUTES + 1).isValid(0))
    }

    private fun reminder() = MessageReminder(
        id = "id",
        threadId = "9",
        messageId = "msg_5",
        sender = "Sender",
        outgoing = false,
        body = "Saved message",
        messageTime = first - 1000,
        senderAddress = "5550100",
        firstAt = first,
        count = 3,
        intervalMinutes = 15,
        generation = "generation",
        installationId = "installation",
        createdAt = first - 100,
        updatedAt = first - 100
    )
}
