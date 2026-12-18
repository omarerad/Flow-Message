package com.flowmessage.system

import com.flowmessage.data.model.SpamSensitivity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamClassifierTest {
    @Test
    fun trainedArtifactLoadsAndRejectsCorruption() {
        val artifact = File("src/main/assets/spam/uci-fsp1.bin").readBytes()
        val model = requireNotNull(OfflineSpamModel.load(artifact.inputStream()))
        val personal = requireNotNull(model.evaluate("Are you still coming to the park with us later?"))
        assertEquals("uci-fsp1", personal.version)
        assertFalse(personal.elevated)
        assertNull(model.evaluate("کد تایید شما ۳۲۱۶۰۴ است"))
        assertNull(OfflineSpamModel.load(artifact.copyOf(100).inputStream()))
        artifact[100] = artifact[100].inc()
        assertNull(OfflineSpamModel.load(artifact.inputStream()))
    }

    @Test
    fun legitimateFixturesStayUnwarnedAtEverySensitivity() {
        val benign = listOf(
            "Your checking account was debited USD 31.42 at Riverside Music.",
            "Wallet transfer credited. Receipt ID XZ12.",
            "Your verification code is 391221. Do not share it.",
            "If you requested account recovery, continue at https://accounts.example.invalid/recover.",
            "Tracking number QF201. Delivery details https://delivery.example.invalid/track",
            "Appointment reminder: bring your referral to North Clinic at 3 pm.",
            "City notices: the recycling centre closes at 4 pm.",
            "Your graduate placement interview is on Wednesday.",
            "College alert: exam hall changed to building 7.",
            "Are you home? Call me when you get a chance!",
            "Last chance for a discount! https://offers.example.invalid/weekend",
            "যাচাইকরণ কোড ৮৫৪২১১। কাউকে বলবেন না।",
            "رمز التحقق ٧١٨٢١٠. لا تشارك الرمز.",
            "کد تایید ۳۲۱۶۰۴ است. این کد را در اختیار دیگران قرار ندهید.",
            "こんにちは、明日は休みです",
            "Welcome! https://bücher.example.invalid",
            "An example http://192.0.2.1/verify",
            "Loan approved. The full agreement is in your inbox."
        )
        for (message in benign) for (level in SpamSensitivity.entries) {
            assertFalse("Unexpected warning for fixture: $message at $level", SpamClassifier.assess(message, level).warn)
        }
    }

    @Test
    fun independentlySuspiciousSignalsWarnInConservativeMode() {
        val cases = mapOf(
            "Account suspended. Enter your password at paypal.com.example.invalid" to SpamCategory.PHISHING,
            "Final warning: enter your p a s s w o r d at http://192.0.2.1/verify" to SpamCategory.PHISHING,
            "Confirm your password immediately at https://раypal.com.example.invalid" to SpamCategory.PHISHING,
            "You have won a raffle. Transfer money to collect your prize." to SpamCategory.FINANCIAL_SCAM,
            "Guaranteed return on your investment. Advance payment required." to SpamCategory.FINANCIAL_SCAM,
            "লটারি জিতেছেন। এখনই ফি দিন।" to SpamCategory.FINANCIAL_SCAM,
            "جائزة نقدية. ادفع الرسوم." to SpamCategory.FINANCIAL_SCAM,
            "سود تضمینی. هزینه را پرداخت کنید." to SpamCategory.FINANCIAL_SCAM
        )
        for ((message, category) in cases) {
            val result = SpamClassifier.assess(message, SpamSensitivity.CONSERVATIVE)
            assertEquals(message, category, result.category)
            assertEquals(SpamRisk.ELEVATED, result.risk)
            assertTrue(message, result.warn)
        }
    }

    @Test
    fun sensitivityAndFeedbackAffectWarningsWithoutMakingSenderHistoryConclusive() {
        val text = "Delivery failed. Enter your card details at https://delivery.example.invalid/pay"
        val softer = "Enter your password at https://accounts.example.invalid/update"
        assertTrue(SpamClassifier.assess(text, SpamSensitivity.CONSERVATIVE).warn)
        assertFalse(SpamClassifier.assess(text, SpamSensitivity.AGGRESSIVE, allowed = true).warn)
        assertFalse(SpamClassifier.assess(softer, SpamSensitivity.CONSERVATIVE).warn)
        assertTrue(SpamClassifier.assess(softer, SpamSensitivity.BALANCED).warn)
        assertFalse(SpamClassifier.assess(softer, SpamSensitivity.BALANCED, replied = true).warn)
        assertTrue(SpamClassifier.assess("Send your PIN", SpamSensitivity.AGGRESSIVE, priorReports = 2).warn)
        assertFalse(SpamClassifier.assess("Send your PIN", SpamSensitivity.AGGRESSIVE, priorReports = 2, priorCorrections = 2).warn)
        assertFalse(SpamClassifier.assess("Hi, are you there?", SpamSensitivity.AGGRESSIVE, priorReports = 20).warn)
    }

    @Test
    fun urlAndUnicodeSignalsAreStructuralOnly() {
        val link = SpamClassifier.assess("https://example.invalid@192.0.2.1/verify", SpamSensitivity.AGGRESSIVE)
        assertTrue(SpamIndicator.DECEPTIVE_LINK in link.indicators)
        assertFalse(link.warn)
        val code = SpamClassifier.assess("Verification co\u200bde: ১২৩৪৫৬", SpamSensitivity.AGGRESSIVE)
        assertEquals(SpamCategory.VERIFICATION, code.category)
        assertTrue(SpamIndicator.OBFUSCATION in code.indicators)
        assertFalse(code.warn)
    }
}
