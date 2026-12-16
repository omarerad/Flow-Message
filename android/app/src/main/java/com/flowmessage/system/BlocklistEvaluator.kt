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
        val trimmed = raw.trim()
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
        val norm = normalizePhoneNumber(senderOrNumber).lowercase()
        val rawLower = senderOrNumber.trim().lowercase()

        val matchedException = exceptionEntries.firstOrNull { entry ->
            (norm.isNotEmpty() && normalizePhoneNumber(entry.number).lowercase() == norm) ||
                (!entry.name.isNullOrBlank() && entry.name.trim().lowercase() == rawLower)
        }
        if (matchedException != null) {
            return BlockEvaluationResult(isBlocked = false, matchedException = matchedException)
        }

        val matchedBlock = blockedEntries.firstOrNull { entry ->
            (norm.isNotEmpty() && normalizePhoneNumber(entry.number).lowercase() == norm) ||
                (!entry.name.isNullOrBlank() && entry.name.trim().lowercase() == rawLower)
        }
        if (matchedBlock != null) {
            return BlockEvaluationResult(isBlocked = true, matchedBlock = matchedBlock)
        }

        return BlockEvaluationResult(isBlocked = false)
    }
}
