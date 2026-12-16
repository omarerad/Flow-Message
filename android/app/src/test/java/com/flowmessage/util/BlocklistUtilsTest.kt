package com.flowmessage.util

import com.flowmessage.data.model.BlockedEntry
import com.flowmessage.data.model.ExceptionEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlocklistUtilsTest {

    @Test
    fun `normalizePhoneNumber handles null blank formatted and alphanumeric inputs`() {
        assertEquals("", BlocklistUtils.normalizePhoneNumber(null))
        assertEquals("", BlocklistUtils.normalizePhoneNumber("   "))
        assertEquals("+15551234567", BlocklistUtils.normalizePhoneNumber(" +1 (555) 123-4567 "))
        assertEquals("+8801711223344", BlocklistUtils.normalizePhoneNumber("+880.1711.223344"))
        assertEquals("01711223344", BlocklistUtils.normalizePhoneNumber("(017) 1122-3344"))
        assertEquals("GP", BlocklistUtils.normalizePhoneNumber("  GP  "))
        assertEquals("16216", BlocklistUtils.normalizePhoneNumber("16216"))
        assertEquals("bKash", BlocklistUtils.normalizePhoneNumber("bKash"))
    }

    @Test
    fun `isNumberDuplicate matches normalized phone numbers and case-insensitive sender IDs`() {
        val existing = listOf("+8801700000000", "16216", "GP")

        assertTrue(BlocklistUtils.isNumberDuplicate("+880 1700-000000", existing))
        assertTrue(BlocklistUtils.isNumberDuplicate("gp", existing))
        assertTrue(BlocklistUtils.isNumberDuplicate(" 16216 ", existing))
        assertFalse(BlocklistUtils.isNumberDuplicate("+8801800000000", existing))
        assertFalse(BlocklistUtils.isNumberDuplicate("", existing))
    }

    @Test
    fun `evaluateSmsBlockStatus blocks matching number or alphanumeric sender`() {
        val blocked = listOf(
            BlockedEntry(id = "blk-1", number = "16216", name = "Loan Offer Spam", addedAt = "24/10/2026"),
            BlockedEntry(id = "blk-2", number = "+8801819999999", name = "Unknown Telemarketer", addedAt = "26/10/2026")
        )

        val resShortCode = BlocklistUtils.evaluateSmsBlockStatus("16216", blocked, emptyList())
        assertTrue(resShortCode.isBlocked)
        assertEquals("blk-1", resShortCode.matchedBlock?.id)
        assertNull(resShortCode.matchedException)

        val resFormatted = BlocklistUtils.evaluateSmsBlockStatus("+880 1819-999999", blocked, emptyList())
        assertTrue(resFormatted.isBlocked)
        assertEquals("blk-2", resFormatted.matchedBlock?.id)

        val resByName = BlocklistUtils.evaluateSmsBlockStatus("loan offer spam", blocked, emptyList())
        assertTrue(resByName.isBlocked)
        assertEquals("blk-1", resByName.matchedBlock?.id)
    }

    @Test
    fun `evaluateSmsBlockStatus gives exception priority over blocklist`() {
        val blocked = listOf(
            BlockedEntry(id = "blk-1", number = "+8801700000000", name = "Blocked Duplicate", addedAt = "24/10/2026"),
            BlockedEntry(id = "blk-2", number = "GP", name = "Grameenphone", addedAt = "25/10/2026")
        )
        val exceptions = listOf(
            ExceptionEntry(id = "exc-1", number = "+8801700000000", name = "Emergency Family", addedAt = "20/10/2026"),
            ExceptionEntry(id = "exc-2", number = "GP", name = "Grameenphone Service", addedAt = "22/10/2026")
        )

        val phoneResult = BlocklistUtils.evaluateSmsBlockStatus("+880 1700-000000", blocked, exceptions)
        assertFalse(phoneResult.isBlocked)
        assertNotNull(phoneResult.matchedException)
        assertEquals("exc-1", phoneResult.matchedException?.id)
        assertNull(phoneResult.matchedBlock)

        val alphaResult = BlocklistUtils.evaluateSmsBlockStatus("gp", blocked, exceptions)
        assertFalse(alphaResult.isBlocked)
        assertEquals("exc-2", alphaResult.matchedException?.id)
        assertNull(alphaResult.matchedBlock)
    }

    @Test
    fun `evaluateSmsBlockStatus allows unknown senders`() {
        val blocked = listOf(BlockedEntry(id = "blk-1", number = "16216", addedAt = "24/10/2026"))
        val exceptions = listOf(ExceptionEntry(id = "exc-1", number = "GP", addedAt = "20/10/2026"))

        val result = BlocklistUtils.evaluateSmsBlockStatus("+8801911000111", blocked, exceptions)
        assertFalse(result.isBlocked)
        assertNull(result.matchedBlock)
        assertNull(result.matchedException)
    }
}
