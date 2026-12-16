package com.flowmessage.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyCapabilityDetectorTest {
    private val detector = ReplyCapabilityDetector()

    @Test
    fun senderFormatsDoNotEstablishReplyCapability() {
        assertEquals(SmsSenderIdentity("+15550100100", SmsSenderKind.PHONE_NUMBER), detector.normalize("+1 (555) 010-0100"))
        assertEquals(SmsSenderIdentity("4242", SmsSenderKind.SHORT_CODE), detector.normalize("4242"))
        assertEquals(SmsSenderIdentity("TEST-ALERT", SmsSenderKind.ALPHANUMERIC), detector.normalize("test-alert"))
        listOf(null, "", "++++", "441#23", "Unknown", "test@example.invalid").forEach {
            assertNull(detector.normalize(it))
        }
        assertEquals(ReplyCapability.UNKNOWN, detector.detect(false, verifiedOneWay = false))
        assertEquals(ReplyCapability.UNKNOWN, detector.detect(null, verifiedOneWay = false))
    }

    @Test
    fun onlyAnExactVerifiedSenderWithAbsentReplyPathLocksComposer() {
        assertEquals(ReplyCapability.ONE_WAY_CONFIRMED, detector.detect(false, verifiedOneWay = true))
        assertEquals(ReplyCapability.UNKNOWN, detector.detect(null, verifiedOneWay = true))
        assertEquals(ReplyCapability.REPLY_AVAILABLE, detector.detect(true, verifiedOneWay = true))
        assertEquals(ReplyCapability.REPLY_AVAILABLE, detector.detect(true, verifiedOneWay = false))
    }

    @Test
    fun multipartRequiresCompleteGsmEvidenceFromOneOrigin() {
        assertEquals(true, detector.multipartReplyPath("3gpp", true, listOf("TEST" to false, "test" to true)))
        assertEquals(false, detector.multipartReplyPath("3gpp", true, listOf("TEST" to false, "TEST" to false)))
        assertNull(detector.multipartReplyPath("3gpp2", true, listOf("TEST" to false)))
        assertNull(detector.multipartReplyPath(null, true, listOf("TEST" to false)))
        assertNull(detector.multipartReplyPath("3gpp", false, listOf("TEST" to false)))
        assertNull(detector.multipartReplyPath("3gpp", true, listOf("TEST" to false, "TEST" to null)))
        assertNull(detector.multipartReplyPath("3gpp", true, listOf("TEST" to false, "OTHER" to false)))
        assertNull(detector.multipartReplyPath("3gpp", true, emptyList()))
    }

    @Test
    fun registryRequiresExplicitCapabilityAndVerificationSource() {
        val verified = VerifiedSmsSender("TEST", "Test service", VerifiedSmsCategory.OTHER, "Test citation", true)
        val unverified = verified.copy(senderId = "OTHER", oneWayConfirmed = false)
        val uncited = verified.copy(senderId = "UNLISTED", verificationSource = "")
        assertEquals(setOf("TEST"), verifiedOneWayKeys(listOf(verified, unverified, uncited), detector))
        assertTrue(verifiedOneWayKeys(listOf(verified, verified.copy(senderId = "test", oneWayConfirmed = false)), detector).isEmpty())
    }

    @Test
    fun manualOverrideAlwaysWinsAndClearingItRestoresAutomaticDetection() {
        val automatic = ReplyComposerState(ReplyCapability.ONE_WAY_CONFIRMED)
        assertTrue(automatic.disabled)
        assertFalse(automatic.copy(manuallyEnabled = true).disabled)
        assertTrue(automatic.copy(manuallyEnabled = true).copy(manuallyEnabled = false).disabled)
        assertFalse(ReplyComposerState(ReplyCapability.UNKNOWN).disabled)
        assertFalse(ReplyComposerState(ReplyCapability.REPLY_AVAILABLE).disabled)
    }
}
