package com.flowmessage

import android.icu.util.TimeZone
import com.flowmessage.data.model.AppSettings
import com.flowmessage.ui.screens.chat.ChatCalendar
import java.time.Instant
import java.util.Locale
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class ChatCalendarTest {
    private fun ms(value: String) = Instant.parse(value).toEpochMilli()

    @Test fun groupedByDefaultAndLegacyPreferenceSurvives() {
        assertTrue(AppSettings().groupMessagesByDate)
        assertTrue(Json.decodeFromString<AppSettings>("{}").groupMessagesByDate)
        val settings = AppSettings(groupMessagesByDate = false)
        assertFalse(Json.decodeFromString<AppSettings>(Json.encodeToString(settings)).groupMessagesByDate)
    }

    @Test fun datesAndClockRespectLocalYearAndMidnight() {
        val now = ms("2026-12-19T08:00:00Z")
        val zone = TimeZone.getTimeZone("America/Los_Angeles")
        val clock = ChatCalendar(Locale.US, false, zone, now)
        assertEquals(clock.today, clock.day(now))
        assertEquals(clock.today - 1, clock.day(now - 1))
        assertEquals("December 17", clock.date(ms("2026-12-18T07:30:00Z")))
        assertEquals("December 17, 2025", clock.date(ms("2025-12-18T07:30:00Z")))
        assertEquals("11:59 PM", clock.time(now - 1).replace('\u202f',' ').replace('\u00a0',' '))
        assertEquals("23:59", ChatCalendar(Locale.UK,true,zone,now).time(now-1))
    }

    @Test fun dstAndPageSeams() {
        val zone = TimeZone.getTimeZone("America/New_York")
        val now = ms("2026-03-09T04:00:00Z")
        val clock = ChatCalendar(Locale.US,true,zone,now)
        val first = ms("2026-03-08T05:00:00Z")
        assertEquals(clock.today-1,clock.day(first))
        assertEquals(clock.today-1,clock.day(now-1))
        assertEquals(clock.today-2,clock.day(first-1))
        assertEquals(clock.day(ms("2026-11-01T04:00:00Z")),clock.day(ms("2026-11-02T04:59:59Z")))
        assertEquals(clock.day(now-1)+1,ChatCalendar(Locale.US,true,TimeZone.getTimeZone("UTC"),now).day(now-1))
    }
}
