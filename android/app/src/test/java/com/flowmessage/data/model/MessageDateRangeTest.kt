package com.flowmessage.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageDateRangeTest {
    @Test
    fun startOnlySpansTheEntireLocalDayDuringDaylightSavingChange() {
        val bounds = MessageDateRange(LocalDate.of(2026, 3, 8))
            .bounds(ZoneId.of("America/New_York"))

        assertEquals(Instant.parse("2026-03-08T05:00:00Z").toEpochMilli(), bounds.startMillis)
        assertEquals(Instant.parse("2026-03-09T04:00:00Z").toEpochMilli(), bounds.endExclusiveMillis)
    }

    @Test
    fun rangeIncludesLeapDayAndTheEntireEndDate() {
        val bounds = MessageDateRange(LocalDate.of(2024, 2, 28), LocalDate.of(2024, 3, 1))
            .bounds(ZoneId.of("Asia/Dhaka"))

        assertEquals(Instant.parse("2024-02-27T18:00:00Z").toEpochMilli(), bounds.startMillis)
        assertEquals(Instant.parse("2024-03-01T18:00:00Z").toEpochMilli(), bounds.endExclusiveMillis)
        assertEquals(bounds.startMillis / 1_000, bounds.startSeconds)
        assertEquals(bounds.endExclusiveMillis / 1_000, bounds.endExclusiveSeconds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun endDateBeforeStartDateIsRejected() {
        MessageDateRange(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 9))
    }
}
