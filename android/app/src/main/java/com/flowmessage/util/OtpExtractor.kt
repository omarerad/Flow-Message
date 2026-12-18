package com.flowmessage.util

data class OtpExtractionResult(
    val isOtp: Boolean,
    val otpCode: String? = null,
    val otpWarning: String? = null
)

object OtpExtractor {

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

        val code = com.flowmessage.system.OtpExtractor.detectOtp(body).otpCode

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
