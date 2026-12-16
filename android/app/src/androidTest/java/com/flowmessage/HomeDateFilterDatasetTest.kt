package com.flowmessage

import android.content.ContentResolver
import android.content.ContentValues
import android.os.Build
import android.os.SystemClock
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.model.MessageDateRange
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeDateFilterDatasetTest {
    @Test
    fun seedAndVerifyTenThousandDatedMessages(): Unit = runBlocking {
        assumeTrue(
            "Run with -e dateFilterSeed true to retain the test dataset on the emulator.",
            InstrumentationRegistry.getArguments().getString("dateFilterSeed") == "true"
        )
        val emulator = Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish")
        check(emulator) { "This persistent SMS dataset may only be written on an emulator." }

        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as FlowMessageApp
        val resolver = app.contentResolver
        assertTrue("Messaging must be the emulator's default SMS app.", app.smsRepository.isDefaultSmsApp())

        val zone = ZoneId.systemDefault()
        val anchor = LocalDate.now(zone)
        val leapSample = (anchor.year downTo anchor.year - 12).asSequence()
            .filter { Year.isLeap(it.toLong()) }
            .map { LocalDate.of(it, 2, 29) }
            .first { it.plusDays(1).isBefore(anchor.minusDays(5)) }
        val dates = buildList {
            add(leapSample.minusDays(1))
            add(leapSample)
            add(leapSample.plusDays(1))
            val olderDate = anchor.minusMonths(2)
            add(if (olderDate in leapSample.minusDays(1)..leapSample.plusDays(1)) olderDate.minusDays(7) else olderDate)
            for (offset in 5L downTo 0L) add(anchor.minusDays(offset))
        }.sorted()
        val marker = "DateFilterQA $anchor"
        val expected = dates.associateWith { mutableSetOf<String>() }
        val fixtureThreads = mutableSetOf<String>()
        val rowsPerDate = dates.associateWith { 0 }.toMutableMap()
        var inserted = 0

        repeat(100) { thread ->
            val address = "+15550199" + thread.toString().padStart(3, '0')
            val storedDates = mutableMapOf<Int, LocalDate>()
            val newValues = mutableListOf<ContentValues>()
            var threadId: String? = null
            fun readRows() {
                resolver.query(
                    Telephony.Sms.CONTENT_URI,
                    arrayOf("body", "thread_id", "date"),
                    "address = ? AND body LIKE ?",
                    arrayOf(address, "$marker %"),
                    null
                )?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0).substringAfterLast(' ').toInt()
                        val date = Instant.ofEpochMilli(cursor.getLong(2)).atZone(zone).toLocalDate()
                        check(id in 0..99 && storedDates.put(id, date) == null) { "Duplicate or invalid fixture row $id" }
                        threadId = cursor.getString(1)
                    }
                }
            }
            readRows()
            val resolvedThreadId = threadId?.toLong() ?: Telephony.Threads.getOrCreateThreadId(app, address)
            val primaryBucket = thread / 10
            fun dateFor(row: Int): LocalDate =
                dates[if (row < 90) primaryBucket else (primaryBucket + 1) % dates.size]

            for (row in 0..99) {
                if (row in storedDates) continue
                val date = dateFor(row)
                val bounds = MessageDateRange(date).bounds(zone)
                val timestamp = when (row) {
                    0, 90 -> bounds.startMillis
                    89, 99 -> bounds.endExclusiveMillis - 1
                    else -> bounds.startMillis + (bounds.endExclusiveMillis - bounds.startMillis) * (row + 1) / 101
                }
                newValues.add(smsValues(address, resolvedThreadId, "$marker $row", timestamp, read = thread % 2 != 0))
            }
            if (newValues.isNotEmpty()) {
                val written = resolver.bulkInsert(Telephony.Sms.CONTENT_URI, newValues.toTypedArray())
                assertEquals(newValues.size, written)
                inserted += written
            }
            storedDates.clear()
            readRows()
            assertEquals((0..99).toSet(), storedDates.keys)
            val id = checkNotNull(threadId)
            assertTrue("Fixture addresses must map to distinct threads.", fixtureThreads.add(id))
            for ((row, date) in storedDates) {
                assertEquals(dateFor(row), date)
                expected.getValue(date).add(id)
                rowsPerDate[date] = rowsPerDate.getValue(date) + 1
            }
        }
        assertEquals(10_000, rowsPerDate.values.sum())
        assertTrue(rowsPerDate.values.all { it == 1_000 })

        val durations = mutableListOf<Long>()
        suspend fun matches(range: MessageDateRange): Set<String> {
            val start = SystemClock.elapsedRealtime()
            return app.smsRepository.getThreadIdsWithMessages(range.bounds(zone)).intersect(fixtureThreads)
                .also { durations.add(SystemClock.elapsedRealtime() - start) }
        }

        for (date in dates) {
            assertEquals("Single local date $date", expected.getValue(date), matches(MessageDateRange(date)))
        }
        val previous = anchor.minusDays(1)
        assertEquals(
            "Both endpoints of the inclusive range",
            expected.getValue(previous) + expected.getValue(anchor),
            matches(MessageDateRange(previous, anchor))
        )
        assertEquals(
            "Leap-day range",
            expected.getValue(leapSample.minusDays(1)) + expected.getValue(leapSample),
            matches(MessageDateRange(leapSample.minusDays(1), leapSample))
        )
        assertTrue(matches(MessageDateRange(anchor.plusDays(1))).isEmpty())
        Log.i(
            "DateFilterQA",
            "fixtureSms=10000 added=$inserted threads=${fixtureThreads.size} " +
                "dates=$dates matchedThreadsPerDate=${expected.values.map { it.size }} " +
                "providerQueries=${durations.size} durationMs=$durations"
        )
    }

    private fun smsValues(address: String, threadId: Long, body: String, date: Long, read: Boolean) =
        ContentValues().apply {
            put("address", address)
            put(Telephony.Sms.THREAD_ID, threadId)
            put(Telephony.Sms.PERSON, 0L)
            put(Telephony.Sms.SUBSCRIPTION_ID, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
            put("body", body)
            put("date", date)
            put("read", if (read) 1 else 0)
            put("seen", 1)
            put("type", Telephony.Sms.MESSAGE_TYPE_INBOX)
        }
}
