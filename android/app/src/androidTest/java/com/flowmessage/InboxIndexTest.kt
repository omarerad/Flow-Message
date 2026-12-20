package com.flowmessage

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.local.AppDatabase
import com.flowmessage.data.local.InboxIndex
import com.flowmessage.data.model.HomeMessageFilter
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InboxIndexTest {
    @Test fun smsAndMmsRemainDistinctOnUpdate() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.inboxIndexDao()
            val sms = InboxIndex("msg_1", 1, 0, "travel", 1)
            val mms = sms.copy(id = "mms_1", category = "orders")
            dao.save(listOf(sms, mms))
            val replacement = sms.copy(time = 2, category = "personal", version = 2)
            dao.save(listOf(replacement))
            assertEquals(setOf(replacement, mms), dao.cached(listOf(sms.id, mms.id)).toSet())
        } finally {
            db.close()
        }
    }

    @Test fun leapMonthAndYearUseCalendarBoundaries() {
        val zone = ZoneId.of("America/New_York")
        val today = LocalDate.of(2024, 3, 31)
        val month = HomeMessageFilter.MONTH.bounds(today, zone, Locale.US)!!
        fun midnight(date: String) = LocalDate.parse(date).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals(midnight("2024-02-01"), month.startMillis)
        assertEquals(midnight("2024-03-01"), month.endExclusiveMillis)
        val year = HomeMessageFilter.YEAR.bounds(today, zone, Locale.US)!!
        assertEquals(midnight("2023-01-01"), year.startMillis)
        assertEquals(midnight("2024-01-01"), year.endExclusiveMillis)
    }
}
