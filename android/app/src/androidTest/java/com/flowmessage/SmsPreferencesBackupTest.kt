package com.flowmessage

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.OtpRetention
import com.flowmessage.data.model.ParsedBackupSms
import com.flowmessage.data.model.withSmsSignature
import com.flowmessage.data.repository.impl.ExportSms
import com.flowmessage.data.repository.impl.SmsBackupFormats
import java.io.ByteArrayOutputStream
import java.time.ZonedDateTime
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmsPreferencesBackupTest {
    private val sample = ParsedBackupSms(
        address = "00123456",
        contactName = "Test, \"contact\"",
        date = 1_751_234_567_890,
        readableDate = "June 30, 2025",
        type = 1,
        body = "=1+1 & <text>\nএটি একটি বার্তা\r\n_x0041_\u0001",
        read = false
    )

    @Test
    fun jsonBackupsRoundTrip() {
        val output = ByteArrayOutputStream()
        SmsBackupFormats.writeJson(output, listOf(ExportSms(sample, 1))) {}
        val restored = mutableListOf<ParsedBackupSms>()
        SmsBackupFormats.readJson(output.toByteArray().inputStream(), restored::add)
        assertEquals(listOf(sample), restored)
    }

    @Test
    fun xlsxBackupsRoundTripAndStoreSmsAsText() {
        val output = ByteArrayOutputStream()
        SmsBackupFormats.writeXlsx(output, listOf(ExportSms(sample, 2))) {}
        val bytes = output.toByteArray()
        val restored = mutableListOf<ParsedBackupSms>()
        SmsBackupFormats.readXlsx(bytes.inputStream(), restored::add)
        assertEquals(listOf(sample), restored)
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: error("Missing worksheet")
                if (entry.name == "xl/worksheets/sheet1.xml") {
                    val worksheet = zip.readBytes().decodeToString()
                    assertTrue(worksheet.contains("inlineStr"))
                    assertTrue(worksheet.contains("00123456"))
                    assertTrue(worksheet.contains("=1+1"))
                    assertTrue(!worksheet.contains("<f>"))
                    break
                }
            }
        }
    }

    @Test
    fun signatureIsOptionalAndUsesTwoNewlines() {
        val settings = AppSettings(smsSignature = "Alex")
        assertEquals("Hello", settings.withSmsSignature("Hello"))
        assertEquals("Hello\n\nAlex", settings.copy(smsSignatureEnabled = true).withSmsSignature("Hello"))
        assertEquals("", settings.copy(smsSignatureEnabled = true).withSmsSignature(" "))
    }

    @Test
    fun thirtyDaysAndOneCalendarMonthAreDistinct() {
        val now = ZonedDateTime.parse("2024-03-31T10:00:00Z")
        assertNull(OtpRetention.OFF.cutoff(now))
        assertEquals(now.minusDays(30).toInstant().toEpochMilli(), OtpRetention.THIRTY_DAYS.cutoff(now))
        assertEquals(now.minusMonths(1).toInstant().toEpochMilli(), OtpRetention.MONTH.cutoff(now))
        assertTrue(OtpRetention.MONTH.cutoff(now) != OtpRetention.THIRTY_DAYS.cutoff(now))
    }
}
