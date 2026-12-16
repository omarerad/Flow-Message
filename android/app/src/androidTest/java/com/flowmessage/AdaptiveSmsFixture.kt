package com.flowmessage

import android.content.ContentValues
import android.os.Build
import android.provider.Telephony
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdaptiveSmsFixture {
    @Test
    fun prepareOrRemoveEmulatorMessages() {
        val mode = InstrumentationRegistry.getArguments().getString("adaptiveSmsFixture")
        assumeTrue(mode == "seed" || mode == "cleanup")
        assumeTrue(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish"))
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as FlowMessageApp
        check(app.smsRepository.isDefaultSmsAppSync())
        val resolver = app.contentResolver
        val cases = mapOf("2025550142" to "FlowAdaptiveTestAlpha", "2025550143" to "FlowAdaptiveTestBeta")
        for ((address, body) in cases) {
            resolver.delete(Telephony.Sms.CONTENT_URI, "address = ? AND body = ?", arrayOf(address, body))
            if (mode == "seed") {
                val row = ContentValues().apply {
                    put("address", address)
                    put("body", body)
                    put("thread_id", Telephony.Threads.getOrCreateThreadId(app, address))
                    put("type", Telephony.Sms.MESSAGE_TYPE_INBOX)
                    put("date", System.currentTimeMillis())
                    put("read", 1)
                    put("seen", 1)
                }
                assertNotNull(resolver.insert(Telephony.Sms.CONTENT_URI, row))
            }
        }
    }
}
