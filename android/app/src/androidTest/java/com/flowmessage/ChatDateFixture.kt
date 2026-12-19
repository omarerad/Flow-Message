package com.flowmessage

import android.content.ContentValues
import android.os.Build
import android.provider.Telephony
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in emulator fixture. Run with -e chatDates seed, then -e chatDates cleanup. */
class ChatDateFixture {
    @Test fun prepareOrRemove() {
        val action = InstrumentationRegistry.getArguments().getString("chatDates")
        assumeTrue(action == "seed" || action == "cleanup")
        assumeTrue(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as FlowMessageApp
        check(app.smsRepository.isDefaultSmsAppSync())
        val address = "2025550178"
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val resolver = app.contentResolver
        val days = listOf(today.minusYears(1), today.minusDays(2), today.minusDays(1), today, today)
        days.forEachIndexed { i, date ->
            val text = "Flow date fixture #$i"
            resolver.delete(Telephony.Sms.CONTENT_URI, "address = ? AND body = ?", arrayOf(address, text))
            if (action == "seed") {
                val values = ContentValues().apply {
                    put("address", address)
                    put("thread_id", Telephony.Threads.getOrCreateThreadId(app, address))
                    put("body", text)
                    put("type", if (i == 4) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_INBOX)
                    put("date", date.atTime(9, i).atZone(zone).toInstant().toEpochMilli())
                    put("read", 1)
                    put("seen", 1)
                }
                checkNotNull(resolver.insert(Telephony.Sms.CONTENT_URI, values))
            }
        }
    }
}
