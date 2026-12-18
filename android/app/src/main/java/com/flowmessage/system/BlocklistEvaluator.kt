package com.flowmessage.system

import com.flowmessage.data.model.BlockedEntry
import com.flowmessage.data.model.ExceptionEntry

data class BlockEvaluationResult(
    val isBlocked: Boolean,
    val matchedException: ExceptionEntry? = null,
    val matchedBlock: BlockedEntry? = null
)

object BlocklistEvaluator {

    private val alphanumericRegex = Regex("^[a-zA-Z0-9]+$")
    private val nonDigitsRegex = Regex("\\D")

    /**
     * Normalize phone number consistently:
     * Strips whitespace, parentheses, hyphens, and periods.
     * Preserves leading '+' for international standard and alphanumeric sender IDs.
     */
    fun normalizePhoneNumber(raw: String): String {
        val trimmed = BlockAddress.asciiDigits(raw.trim())
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("+")) {
            return "+" + trimmed.substring(1).replace(nonDigitsRegex, "")
        }
        if (alphanumericRegex.matches(trimmed)) {
            return trimmed
        }
        return trimmed.replace(nonDigitsRegex, "")
    }

    fun isNumberDuplicate(numberToTest: String, existingNumbers: List<String>): Boolean {
        val normalizedTest = normalizePhoneNumber(numberToTest).lowercase()
        if (normalizedTest.isEmpty()) return false
        return existingNumbers.any { normalizePhoneNumber(it).lowercase() == normalizedTest }
    }

    /** Report both policies so callers can apply manual blocking before automatic protection. */
    fun evaluateSmsBlockStatus(
        senderOrNumber: String,
        blockedEntries: List<BlockedEntry>,
        exceptionEntries: List<ExceptionEntry>,
        region: String? = null
    ): BlockEvaluationResult {
        fun addressKey(value: String): String =
            if (region == null) BlockAddress.number(value) ?: value.trim().lowercase(java.util.Locale.ROOT)
            else BlockAddress.key(value, region)
        val key = addressKey(senderOrNumber)
        if (key.isBlank()) return BlockEvaluationResult(false)

        val matchedException = exceptionEntries.firstOrNull { entry ->
            addressKey(entry.number) == key
        }

        val matchedBlock = blockedEntries.firstOrNull { entry ->
            entry.e164 == key || addressKey(entry.number) == key
        }
        return BlockEvaluationResult(matchedBlock != null, matchedException, matchedBlock)
    }
}
