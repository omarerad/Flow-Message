package com.flowmessage.system

import com.flowmessage.data.model.ScheduledMessage
import com.flowmessage.data.model.ScheduledMessageStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledDispatchTest {
    private val scheduled = ScheduledMessage(
        id = "test",
        conversationId = "test-thread",
        recipientAddress = "2025550100",
        messageBody = "Synthetic scheduled message",
        scheduledTime = 1_000L,
        createdAt = 500L,
        updatedAt = 600L
    )

    @Test
    fun currentDueRevisionDispatchesWhileOldAndEarlyCallbacksDoNot() {
        assertTrue(ScheduledSmsManager.canDispatch(scheduled, expectedRevision = 600L, now = 1_000L))
        assertFalse(ScheduledSmsManager.canDispatch(scheduled, expectedRevision = 590L, now = 2_000L))
        assertFalse(ScheduledSmsManager.canDispatch(scheduled, expectedRevision = 600L, now = 900L))
    }

    @Test
    fun legacyCallbacksRespectStatusAndRetryTime() {
        val retry = scheduled.copy(nextRetryTime = 2_000L)
        assertFalse(ScheduledSmsManager.canDispatch(retry, expectedRevision = null, now = 1_900L))
        assertTrue(ScheduledSmsManager.canDispatch(retry, expectedRevision = null, now = 2_000L))
        listOf(ScheduledMessageStatus.CANCELLED, ScheduledMessageStatus.SENDING, ScheduledMessageStatus.SENT).forEach { status ->
            assertFalse(ScheduledSmsManager.canDispatch(retry.copy(status = status), expectedRevision = null, now = 2_000L))
        }
    }
}
