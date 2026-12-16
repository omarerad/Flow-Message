package com.flowmessage.util

import com.flowmessage.data.model.BlockedEntry
import com.flowmessage.data.model.ExceptionEntry
import java.util.Locale

data class BlockEvaluationResult(
    val isBlocked: Boolean,
    val matchedException: ExceptionEntry? = null,
    val matchedBlock: BlockedEntry? = null
)

object BlocklistUtils {

    private val ALPHANUMERIC_ID_REGEX = Regex("^[a-zA-Z0-9]+$")
    private val NON_DIGIT_REGEX = Regex("\\D")

    /**
     * Normalize phone number consistently:
     * Strips whitespace, parentheses, hyphens, and periods.
     * Preserves leading '+' for international standard and alphanumeric sender IDs.
     */
    fun normalizePhoneNumber(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val trimmed = raw.trim()
        if (trimmed.startsWith("+")) {
            return "+" + trimmed.substring(1).replace(NON_DIGIT_REGEX, "")
        }
        if (ALPHANUMERIC_ID_REGEX.matches(trimmed)) {
            return trimmed
        }
        return trimmed.replace(NON_DIGIT_REGEX, "")
    }

    fun isNumberDuplicate(
        numberToTest: String,
        existingNumbers: Iterable<String>
    ): Boolean {
        val normalizedTest = normalizePhoneNumber(numberToTest).lowercase(Locale.US)
        if (normalizedTest.isEmpty()) return false
        return existingNumbers.any {
            normalizePhoneNumber(it).lowercase(Locale.US) == normalizedTest
        }
    }

    /**
     * Filter evaluation with Exception Priority:
     * If a number exists in both the blocklist and exceptions list,
     * the exception MUST take priority (returns isBlocked = false).
     */
    fun evaluateSmsBlockStatus(
        senderOrNumber: String,
        blockedEntries: List<BlockedEntry>,
        exceptionEntries: List<ExceptionEntry>
    ): BlockEvaluationResult {
        val norm = normalizePhoneNumber(senderOrNumber).lowercase(Locale.US)
        val rawLower = senderOrNumber.trim().lowercase(Locale.US)

        // 1. Check Exceptions first (Exception Priority)
        val matchedException = exceptionEntries.firstOrNull { entry ->
            (norm.isNotEmpty() && normalizePhoneNumber(entry.number).lowercase(Locale.US) == norm) ||
                (!entry.name.isNullOrBlank() && entry.name.trim().lowercase(Locale.US) == rawLower)
        }
        if (matchedException != null) {
            return BlockEvaluationResult(
                isBlocked = false,
                matchedException = matchedException
            )
        }

        // 2. Check Blocklist
        val matchedBlock = blockedEntries.firstOrNull { entry ->
            (norm.isNotEmpty() && normalizePhoneNumber(entry.number).lowercase(Locale.US) == norm) ||
                (!entry.name.isNullOrBlank() && entry.name.trim().lowercase(Locale.US) == rawLower)
        }
        if (matchedBlock != null) {
            return BlockEvaluationResult(
                isBlocked = true,
                matchedBlock = matchedBlock
            )
        }

        return BlockEvaluationResult(isBlocked = false)
    }
}
