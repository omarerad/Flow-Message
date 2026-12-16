package com.flowmessage.util

import java.util.regex.Pattern

data class OtpExtractionResult(
    val isOtp: Boolean,
    val otpCode: String? = null,
    val otpWarning: String? = null
)

object OtpExtractor {

    private val OTP_PATTERN: Pattern = Pattern.compile(
        "(?i)\\b(\\d{4,8})\\b.*?(otp|code|verification|verify|pin)|(?i)(otp|code|verification|verify|pin).*?\\b(\\d{4,8})\\b"
    )

    private val FRAUD_KEYWORDS = listOf(
        "do not share",
        "never share",
        "don't share",
        "fraud",
        "scam",
        "confidential",
        "anyone",
        "beware",
        "not call you"
    )

    fun extractOtp(body: String?): OtpExtractionResult {
        if (body.isNullOrBlank()) return OtpExtractionResult(isOtp = false)

        val matcher = OTP_PATTERN.matcher(body)
        if (!matcher.find()) {
            return OtpExtractionResult(isOtp = false)
        }

        val group1 = matcher.group(1)
        val group4 = matcher.group(4)
        val code = group1?.takeIf { it.isNotBlank() } ?: group4?.takeIf { it.isNotBlank() }

        return OtpExtractionResult(
            isOtp = !code.isNullOrBlank(),
            otpCode = code,
            otpWarning = if (!code.isNullOrBlank()) extractFraudWarning(body) else null
        )
    }

    fun extractFraudWarning(body: String): String {
        val lower = body.lowercase()
        val hasExplicitWarning = FRAUD_KEYWORDS.any { lower.contains(it) }
        return if (hasExplicitWarning) {
            "Never share this code with anyone"
        } else {
            "Beware of fraud messages"
        }
    }
}
