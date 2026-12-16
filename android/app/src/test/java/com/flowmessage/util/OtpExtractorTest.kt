package com.flowmessage.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpExtractorTest {

    @Test
    fun `extractOtp extracts code appearing before keyword`() {
        val result = OtpExtractor.extractOtp("482910 is your FlowMessage verification code.")
        assertTrue(result.isOtp)
        assertEquals("482910", result.otpCode)
        assertEquals("Beware of fraud messages", result.otpWarning)
    }

    @Test
    fun `extractOtp extracts code appearing after keyword`() {
        val result = OtpExtractor.extractOtp("Your one-time OTP is 9182. Valid for 5 minutes.")
        assertTrue(result.isOtp)
        assertEquals("9182", result.otpCode)
        assertEquals("Beware of fraud messages", result.otpWarning)
    }

    @Test
    fun `extractOtp handles 8-digit pin and fraud warning keywords`() {
        val result = OtpExtractor.extractOtp(
            "Security PIN: 87654321. Do not share this code with anyone, our staff will not call you."
        )
        assertTrue(result.isOtp)
        assertEquals("87654321", result.otpCode)
        assertEquals("Never share this code with anyone", result.otpWarning)
    }

    @Test
    fun `extractOtp detects scam and confidential keywords for strict fraud warning`() {
        val scamResult = OtpExtractor.extractOtp("Verify with code 654321. Beware of scam attempts.")
        assertTrue(scamResult.isOtp)
        assertEquals("654321", scamResult.otpCode)
        assertEquals("Never share this code with anyone", scamResult.otpWarning)

        val confidentialResult = OtpExtractor.extractOtp("Confidential verification 778899")
        assertTrue(confidentialResult.isOtp)
        assertEquals("778899", confidentialResult.otpCode)
        assertEquals("Never share this code with anyone", confidentialResult.otpWarning)
    }

    @Test
    fun `extractOtp returns non-OTP for regular messages and blank inputs`() {
        val regular = OtpExtractor.extractOtp("Hey! Let's meet at 5:30 PM near Gate 4.")
        assertFalse(regular.isOtp)
        assertNull(regular.otpCode)
        assertNull(regular.otpWarning)

        val orderNumber = OtpExtractor.extractOtp("Your parcel #982341 has arrived at the hub.")
        assertFalse(orderNumber.isOtp)
        assertNull(orderNumber.otpCode)

        val empty = OtpExtractor.extractOtp("")
        assertFalse(empty.isOtp)
        assertNull(empty.otpCode)

        val nullInput = OtpExtractor.extractOtp(null)
        assertFalse(nullInput.isOtp)
        assertNull(nullInput.otpCode)
    }
}
