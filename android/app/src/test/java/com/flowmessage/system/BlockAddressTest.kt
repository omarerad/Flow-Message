package com.flowmessage.system

import com.flowmessage.data.model.BlockedEntry
import com.flowmessage.data.model.ExceptionEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockAddressTest {
    @Test
    fun bulkSeparatorsKeepFormattingAndIgnoreBlankLines() {
        assertEquals(
            listOf("+44 20 7946 0018", "(020) 7946-0018", "00123", "BANK01", "۱۲۳۴", "١٢٣٤", "5678"),
            BlockAddress.split("\n +44 20 7946 0018, (020) 7946-0018;00123،BANK01؛۱۲۳۴\r\n١٢٣٤\n\n5678")
        )
    }

    @Test
    fun phoneNormalizationPreservesCountryPrefixAndLeadingZeros() {
        assertEquals("+442079460018", BlockAddress.number("+۴۴ (٢٠) ۷۹۴۶-0018"))
        assertEquals("02079460018", BlockAddress.number("(۰۲۰) ۷۹۴۶–0018".replace('–', '-')))
        assertEquals("00123", BlockAddress.number("۰۰١٢۳"))
        assertEquals("12345", BlockAddress.number("۱۲۳۴۵"))
    }

    @Test
    fun rejectsMalformedNumbersAndRecognizesSendersSeparately() {
        listOf("Unknown", "12+345", "+0123456789", "+1", "one 222", "123 x45", "*123#", "( )").forEach {
            assertNull(BlockAddress.number(it))
        }
        assertTrue(BlockAddress.isSender("BANK01"))
        assertFalse(BlockAddress.isSender("Unknown"))
        assertFalse(BlockAddress.isSender("12345"))
        assertFalse(BlockAddress.isSender("123_45"))
    }

    @Test
    fun matchingDoesNotMergeNumbersWithDifferentCallingCodesOrShortCodeZeros() {
        val entries = listOf(
            BlockedEntry("1", "+۱ ۲۰۲ ۵۵۵ ۰۱۱۲", addedAt = ""),
            BlockedEntry("2", "00123", addedAt = ""),
            BlockedEntry("3", "BANK01", addedAt = "")
        )
        assertTrue(BlocklistEvaluator.evaluateSmsBlockStatus("+12025550112", entries, emptyList()).isBlocked)
        assertFalse(BlocklistEvaluator.evaluateSmsBlockStatus("+442025550112", entries, emptyList()).isBlocked)
        assertFalse(BlocklistEvaluator.evaluateSmsBlockStatus("123", entries, emptyList()).isBlocked)
        assertTrue(BlocklistEvaluator.evaluateSmsBlockStatus("bank01", entries, emptyList()).isBlocked)
    }

    @Test
    fun manualBlockingTakesPriorityOverAllowedSendersWithUnicodeNumbers() {
        val blocked = BlockedEntry("1", "٠٠١٢٣", addedAt = "")
        val exception = ExceptionEntry("2", "00123", addedAt = "")
        val result = BlocklistEvaluator.evaluateSmsBlockStatus("۰۰۱۲۳", listOf(blocked), listOf(exception))
        assertTrue(result.isBlocked)
        assertEquals(exception, result.matchedException)
    }
}
