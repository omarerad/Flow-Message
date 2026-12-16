package com.flowmessage.system

import java.util.regex.Pattern

data class OtpDetectionResult(
    val isOtp: Boolean,
    val otpCode: String? = null,
    val otpWarning: String? = null
)

object OtpExtractor {

    internal val categoryHints = listOf(
        "otp", "one-time", "one time", "verification", "verify", "authentication", "security",
        "sign in", "sign-in", "login", "log in", "two factor", "two-factor", "2fa", "passcode",
        "ওটিপি", "যাচাই", "নিরাপত্তা", "প্রমাণীকরণ", "লগইন", "লগ ইন", "এককালীন", "একবারের"
    )
    private val categoryContext = Regex(
        """\b(?:otp|one[-\s]time\s+(?:otp|code|password)|""" +
            """(?:verification|authentication|security|sign[-\s]in|login|log\s+in|two[-\s]factor|2fa)\s+(?:code|pin|passcode)|""" +
            """verify\s+(?:with\s+)?code|passcode)\b|""" +
            """ওটিপি|(?:যাচাই(?:করণ)?|নিরাপত্তা|প্রমাণীকরণ|লগ\s?ইন)(?:য়ের|য়ের|এর|ের)?\s*কোড(?:টি)?|""" +
            """(?:এককালীন|একবারের)(?:\s+ব্যবহারযোগ্য)?\s+(?:কোড|পাসওয়ার্ড|পাসওয়ার্ড)""",
        RegexOption.IGNORE_CASE
    )
    private val codeToken = Regex(
        """(?<![\p{L}\p{Nd}@/+$৳\-])(?<![\p{Nd}.,:][.,:])([A-Z0-9০-৯]{4,8})(?![\p{L}\p{Nd}@/+$৳\-]|[.,:]\p{Nd}|\.\p{L})""",
        RegexOption.IGNORE_CASE
    )
    private val precedingCodeLink = Regex(
        """[\s:="'“”‘’,–-]*(?:(?:is|will be|হল|হলো|হচ্ছে)\s*)?[:="'“”‘’\s–-]*""",
        RegexOption.IGNORE_CASE
    )
    private val followingCodeLink = Regex(
        """[\s:="'“”‘’,–-]*(?:(?:is|হল|হলো|হচ্ছে)\s+)?""" +
            """(?:(?:your|the|আপনার|এটি)\s+(?:[\p{L}][\p{L}\w.-]{1,20}\s+){0,2})?""",
        RegexOption.IGNORE_CASE
    )
    private val signInInstruction = Regex(
        """\b(?:sign|log)[-\s]in\b|\b(?:verify|authenticate)\b|লগ\s?ইন|যাচাই""",
        RegexOption.IGNORE_CASE
    )
    private val contextualCode = Regex(
        """\b(?:use|enter)\b(?:(?:\s+this)?\s+code\b)?(?:\s+to\s+(?:(?:sign|log)[-\s]in|verify|authenticate))?|""" +
            """\bcode\s+to\s+(?:(?:sign|log)[-\s]in|verify|authenticate)\b|কোড(?:টি)?\s+ব্যবহার""",
        RegexOption.IGNORE_CASE
    )

    internal fun classifyForCategory(body: String): OtpDetectionResult {
        val input = body.take(12_000)
        val contexts = categoryContext.findAll(input).toMutableList()
        if (signInInstruction.containsMatchIn(input)) contexts += contextualCode.findAll(input)
        if (contexts.isEmpty()) return OtpDetectionResult(false)
        val candidates = codeToken.findAll(input)
            .filter { token -> token.value.any(Char::isDigit) }
            .filter { token ->
                contexts.any { context ->
                    val afterContext = token.range.first - context.range.last - 1
                    val beforeContext = context.range.first - token.range.last - 1
                    when {
                        afterContext in 0..24 -> precedingCodeLink.matches(
                            input.substring(context.range.last + 1, token.range.first)
                        )
                        beforeContext in 0..36 -> followingCodeLink.matches(
                            input.substring(token.range.last + 1, context.range.first)
                        )
                        else -> false
                    }
                }
            }
            .map { it.value }
            .distinct()
            .toList()
        return OtpDetectionResult(isOtp = candidates.isNotEmpty(), otpCode = candidates.singleOrNull())
    }

    private val otpPattern: Pattern = Pattern.compile(
        "(?i)\\b(\\d{4,8})\\b.*?(otp|code|verification|verify|pin)|(?i)(otp|code|verification|verify|pin).*?\\b(\\d{4,8})\\b"
    )
    private val adjacentOtpRegex = Regex("""(?i)(?:code|otp|pin|verification|password|token|is)\D{0,6}(\b\d{4,8}\b)""")
    private val standaloneDigitsRegex = Regex("""\b\d{4,8}\b""")
    private val phoneRegex = Regex("""(\+?\d{1,3}[-.\s]?\(?\d{2,4}\)?[-.\s]?\d{3,4}[-.\s]?\d{3,4})""")
    private val urlRegex = Regex("""(https?://[^\s]+)""")

    private val fraudKeywords = listOf(
        "lottery", "winner", "prize", "urgent", "suspended", "click here",
        "claim now", "bank account blocked", "kyc update", "reward"
    )

    fun detectOtp(body: String, smartMessagingEnabled: Boolean = true): OtpDetectionResult {
        if (!smartMessagingEnabled || body.isBlank()) return OtpDetectionResult(false)

        val matcher = otpPattern.matcher(body)
        var isOtp = false
        var code: String? = null
        if (matcher.find()) {
            isOtp = true
            code = matcher.group(1) ?: matcher.group(4)
        }

        val lower = body.lowercase()
        val hasFraudSignal = fraudKeywords.any { lower.contains(it) }
        val warning = when {
            isOtp && hasFraudSignal -> "Suspicious message: never share verification codes or click unknown links."
            isOtp -> "Never share OTP codes with anyone."
            hasFraudSignal -> "Potential spam or phishing message detected."
            else -> null
        }

        return OtpDetectionResult(
            isOtp = isOtp,
            otpCode = code?.takeIf { it.isNotEmpty() },
            otpWarning = warning
        )
    }

    internal enum class CopyTarget { CODE, NUMBER, LINK, TEXT }

    internal fun extractCopyableEntity(body: String): Pair<CopyTarget, String> {
        val otpMatch = adjacentOtpRegex.find(body)
        if (otpMatch != null && otpMatch.groupValues.size > 1) {
            val code = otpMatch.groupValues[1]
            return CopyTarget.CODE to code
        }

        if (body.contains("code", ignoreCase = true) ||
            body.contains("otp", ignoreCase = true) ||
            body.contains("verification", ignoreCase = true)
        ) {
            val standaloneDigits = standaloneDigitsRegex.find(body)
            if (standaloneDigits != null) {
                return CopyTarget.CODE to standaloneDigits.value
            }
        }

        val phoneMatch = phoneRegex.find(body)
        if (phoneMatch != null) {
            val rawDigits = phoneMatch.value.replace(Regex("""\D"""), "")
            if (rawDigits.length in 7..15) {
                return CopyTarget.NUMBER to phoneMatch.value.trim()
            }
        }

        val urlMatch = urlRegex.find(body)
        if (urlMatch != null) {
            return CopyTarget.LINK to urlMatch.value.trim()
        }

        return CopyTarget.TEXT to body.trim()
    }
}
