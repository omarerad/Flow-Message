package com.flowmessage.system

import org.junit.Assert.*
import org.junit.Test

class VerificationCodeTest {
    private fun copy(body: String) = OtpExtractor.detectOtp(body).otpCode?.copyableOtp()

    @Test fun preservesLeadingZerosAndNormalizesSeparators() {
        for (length in 4..8) {
            val code = "01234567".take(length)
            assertEquals(code, copy("Your OTP is $code. Valid for 5 minutes."))
        }
        assertEquals("004821", copy("Your verification code is 004821.\nOrder ID: 821437."))
        assertEquals("004821", copy("Security code: 00-48-21"))
        assertEquals("004821", copy("Use this code: 0 0 4 8 2 1"))
        assertEquals("a02Z19", copy("Confirmation code: a02Z19"))
        assertEquals("0012", copy("Delivery PIN: 0012"))
        assertEquals("123456", copy("OTP for payment: BDT 500. Your OTP is 123456."))
    }

    @Test fun languageIndependentOfAppLocale() {
        listOf("যাচাইকরণ কোড ০১২৩", "सत्यापन कोड ०१२३", "رمز التحقق ٠١٢٣",
            "کد تأیید ۰۱۲۳", "Kod pengesahan 0123", "Kode verifikasi 0123",
            "Code ng pagpapatunay 0123", "Code de vérification 0123", "認証コード：0123",
            "验证码：0123", "驗證碼：0123", "인증 코드 0123", "Código de verificación 0123",
            "Código de verificação 0123").forEach { assertEquals(it, "0123", copy(it)) }
    }

    @Test fun preservesRetrieverAndOriginBoundBodies() {
        val parts = listOf("<#> Your verifi", "cation code is 00", "4821.\nFA+9qCX9VSu")
        val body = parts.joinToString("")
        assertNull(copy(parts.first()))
        assertEquals("004821", copy(body))
        assertTrue(body.endsWith("FA+9qCX9VSu"))
        assertEquals("01922", copy("Order 12345\n@example.org #01922 @login.example.org"))
        assertNull(copy("@example.org #01922\nmore"))
    }

    @Test fun rejectsAmbiguousAndUnrelatedNumbers() {
        listOf("481236", "Your balance is BDT 5,000.\nTransaction ID: 481236.",
            "Tracking code 12345", "Postal code 90210", "Invoice 123456", "Order ID: 123456",
            "OTP support: call 12345678", "OTP: 1234 or 5678", "OTP 1234. Login code 5678",
            "Your account number is 12345678", "OTP: 2026-12-18", "OTP: 123456789",
            "OTP: +12345678", "OTP: 1234.50", "Verification code expired at 12:30",
            "OTP 123456".repeat(1000)).forEach { assertNull(it.take(32), copy(it)) }
        assertFalse(OtpExtractor.detectOtp("OTP 123456", false).isOtp)
    }


}
