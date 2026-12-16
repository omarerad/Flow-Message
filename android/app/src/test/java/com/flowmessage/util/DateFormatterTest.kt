package com.flowmessage.util

import com.flowmessage.data.model.DateFormatOption
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class DateFormatterTest {

    private fun sampleDate(
        year: Int = 2023,
        monthZeroBased: Int = Calendar.FEBRUARY,
        day: Int = 15,
        hour24: Int = 16,
        minute: Int = 5
    ): Date = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroBased)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, hour24)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.time

    @Test
    fun `formatDate formats all 8 DateFormatOptions accurately`() {
        val date = sampleDate()
        val expected = mapOf(
            DateFormatOption.DD_DOT_MM_DOT_YYYY to "15.02.2023",
            DateFormatOption.DD_SLASH_MM_SLASH_YYYY to "15/02/2023",
            DateFormatOption.MM_SLASH_DD_SLASH_YYYY to "02/15/2023",
            DateFormatOption.DD_DASH_MM_DASH_YYYY to "15-02-2023",
            DateFormatOption.MM_DASH_DD_DASH_YYYY to "02-15-2023",
            DateFormatOption.YYYY_DASH_MM_DASH_DD to "2023-02-15",
            DateFormatOption.DD_MONTH_YYYY to "15 February 2023",
            DateFormatOption.MONTH_DD_YYYY to "February 15, 2023"
        )

        assertEquals(8, DateFormatOption.entries.size)
        for (option in DateFormatOption.entries) {
            assertEquals(
                "Mismatch for ${option.name}",
                expected[option],
                DateFormatter.formatDate(date, option, Locale.US)
            )
        }
    }

    @Test
    fun `formatTime formats 12-hour and 24-hour times correctly`() {
        val afternoon = sampleDate(hour24 = 16, minute = 5)
        assertEquals("4:05 PM", DateFormatter.formatTime(afternoon, use24Hour = false, Locale.US))
        assertEquals("16:05", DateFormatter.formatTime(afternoon, use24Hour = true, Locale.US))

        val midnight = sampleDate(hour24 = 0, minute = 0)
        assertEquals("12:00 AM", DateFormatter.formatTime(midnight, use24Hour = false, Locale.US))
        assertEquals("00:00", DateFormatter.formatTime(midnight, use24Hour = true, Locale.US))

        val noon = sampleDate(hour24 = 12, minute = 30)
        assertEquals("12:30 PM", DateFormatter.formatTime(noon, use24Hour = false, Locale.US))
        assertEquals("12:30", DateFormatter.formatTime(noon, use24Hour = true, Locale.US))
    }

    @Test
    fun `formatDateTime combines formatted date and time`() {
        val date = sampleDate(year = 2026, monthZeroBased = Calendar.OCTOBER, day = 27, hour24 = 9, minute = 45)
        assertEquals(
            "27/10/2026, 9:45 AM",
            DateFormatter.formatDateTime(date, DateFormatOption.DD_SLASH_MM_SLASH_YYYY, use24Hour = false, Locale.US)
        )
        assertEquals(
            "2026-10-27, 09:45",
            DateFormatter.formatDateTime(date, DateFormatOption.YYYY_DASH_MM_DASH_DD, use24Hour = true, Locale.US)
        )
    }

    @Test
    fun `reformatTimeString converts between 12h 24h and day-prefixed strings`() {
        assertEquals("", DateFormatter.reformatTimeString("   ", use24Hour = false))
        assertEquals("16:20", DateFormatter.reformatTimeString("4:20 PM", use24Hour = true))
        assertEquals("00:05", DateFormatter.reformatTimeString("12:05 AM", use24Hour = true))
        assertEquals("12:05 PM", DateFormatter.reformatTimeString("12:05", use24Hour = false))
        assertEquals("12:05 AM", DateFormatter.reformatTimeString("00:05", use24Hour = false))
        assertEquals("Mon 2:30 PM", DateFormatter.reformatTimeString("Mon 14:30", use24Hour = false))
        assertEquals("Mon 14:30", DateFormatter.reformatTimeString("Mon 2:30 PM", use24Hour = true))
        assertEquals("Yesterday", DateFormatter.reformatTimeString("Yesterday", use24Hour = true))
    }

    @Test
    fun `formatMessageDateHeader uses dateTimestamp when present and parses dateLabel fallback`() {
        val epoch = sampleDate(year = 2025, monthZeroBased = Calendar.DECEMBER, day = 5, hour24 = 20, minute = 15).time
        val msgWithTimestamp = Message(
            id = "m1",
            sender = MessageSender.THEM,
            text = "Hello",
            timestamp = "8:15 PM",
            dateTimestamp = epoch
        )
        assertEquals(
            "05.12.2025, 20:15",
            DateFormatter.formatMessageDateHeader(msgWithTimestamp, DateFormatOption.DD_DOT_MM_DOT_YYYY, true, Locale.US)
        )

        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val msgWithLabel = Message(
            id = "m2",
            sender = MessageSender.ME,
            text = "Hi",
            timestamp = "4:20 PM",
            dateTimestamp = 0L,
            dateLabel = "27TH OCTOBER, 4:20 PM"
        )
        assertEquals(
            "27/10/$currentYear, 4:20 PM",
            DateFormatter.formatMessageDateHeader(msgWithLabel, DateFormatOption.DD_SLASH_MM_SLASH_YYYY, false, Locale.US)
        )
    }

    @Test
    fun `getTimezoneOffsetString formats positive and negative offsets`() {
        assertEquals("(GMT+06:00)", DateFormatter.getTimezoneOffsetString(TimeZone.getTimeZone("GMT+06:00")))
        assertEquals("(GMT-05:30)", DateFormatter.getTimezoneOffsetString(TimeZone.getTimeZone("GMT-05:30")))
        assertEquals("(GMT+00:00)", DateFormatter.getTimezoneOffsetString(TimeZone.getTimeZone("UTC")))
    }
}
