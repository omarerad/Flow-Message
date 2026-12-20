package com.flowmessage.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpCategoryTest {
    @Test
    fun detectsEnglishCodesBesideAuthenticationPhrases() {
        val cases = mapOf(
            "Your OTP is 482910. Valid for five minutes." to "482910",
            "OTP:482910" to "482910",
            "482910 is your Example verification code." to "482910",
            "Your authentication code: AB7C3D" to "AB7C3D",
            "Use this code to sign in: AX91PW" to "AX91PW",
            "Use 731202 as your login OTP." to "731202",
            "Enter 012345 as your OTP" to "012345",
            "Use 401212 to sign in." to "401212"
        )
        cases.forEach { (body, code) ->
            val match = OtpExtractor.classifyForCategory(body)
            assertTrue(body, match.isOtp)
            assertEquals(body, code, match.otpCode)
        }
    }

    @Test
    fun detectsBanglaPhrasesAndPreservesBengaliNumerals() {
        val cases = mapOf(
            "আপনার যাচাইকরণ কোডটি হলো ৬৪২৯১০।" to "৬৪২৯১০",
            "৮৮১২১১ হল আপনার ওটিপি।" to "৮৮১২১১",
            "নিরাপত্তা কোড: A1B2C3" to "A1B2C3"
        )
        cases.forEach { (body, code) ->
            val match = OtpExtractor.classifyForCategory(body)
            assertTrue(body, match.isOtp)
            assertEquals(body, code, match.otpCode)
        }
    }

    @Test
    fun excludesUnrelatedNumbersEvenWhenSecurityWordsArePresent() {
        listOf(
            "Use 731202 as your order reference. Never share your OTP.",
            "Use 731202 as your login ID.",
            "Use discount code 123456 at checkout.",
            "Your tracking code is 889012.",
            "Account balance: ৳9876.00. Never share your verification code.",
            "Security alert. To reach support call +880-1712-345678.",
            "Security code help is available at https://example.com/123456.",
            "Order 345678 placed at 12:30 for delivery on 2026-12-08.",
            "আপনার ব্যালেন্স ৮৭৬৫ টাকা।"
        ).forEach { body -> assertFalse(body, OtpExtractor.classifyForCategory(body).isOtp) }
    }

    @Test
    fun leavesAmbiguousCodesUnavailableForCopy() {
        val match = OtpExtractor.classifyForCategory("Your verification code: 123456. Security code: 654321.")
        assertTrue(match.isOtp)
        assertNull(match.otpCode)
    }
}
