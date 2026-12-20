package com.flowmessage.system

data class OtpDetectionResult(
    val isOtp: Boolean,
    val otpCode: String? = null,
    val otpWarning: String? = null,
    val confidence: Int = 0
)

internal fun String.copyableOtp(): String = buildString {
    for (c in this@copyableOtp) when {
        c.isDigit() -> append(c.digitToInt().digitToChar())
        c != ' ' && c != '-' -> append(c)
    }
}

object OtpExtractor {
    internal val categoryHints = listOf(
        "otp", "one-time", "one time", "code", "pin", "verify", "verification", "sign", "log in", "@",
        "ওটিপি", "কোড", "এককালীন", "कोड", "ओटीपी", "رمز", "کد", "kod", "código", "codi",
        "验证码", "驗證碼", "認証", "確認", "인증"
    )
    private val context = Regex(
        """\b(?:otp|one[-\s]time\s+(?:otp|code|password|passcode)|""" +
            """(?:verification|confirmation|authentication|security|sign[-\s]in|login|log\s+in|two[-\s]factor|2fa|delivery|transaction)\s+(?:code|pin|passcode)|""" +
            """verify\s+(?:with\s+)?code|passcode|confidential verification|your code is|use this code|""" +
            """kod pengesahan|kode verifikasi|code ng pagpapatunay|código de (?:verificación|verificação|seguridad|segurança)|code de (?:vérification|sécurité))\b|""" +
            """ওটিপি|(?:যাচাই(?:করণ)?|নিরাপত্তা|প্রমাণীকরণ|লগ\s?ইন)(?:য়ের|য়ের|এর|ের)?\s*কোড(?:টি)?|""" +
            """(?:এককালীন|একবারের)(?:\s+ব্যবহারযোগ্য)?\s+(?:কোড|পাসওয়ার্ড|পাসওয়ার্ড)|""" +
            """सत्यापन कोड|सुरक्षा कोड|ओटीपी|رمز (?:التحقق|التأكيد|الدخول)|کد (?:تأیید|تایید|ورود)|验证码|驗證碼|認証コード|確認コード|인증\s*번호|인증\s*코드""",
        RegexOption.IGNORE_CASE
    )
    private val token = Regex(
        """(?<![\p{L}\p{Nd}@/+$৳.-])(?:\p{Nd}(?:[ -]?\p{Nd}){3,7}|[A-Za-z\p{Nd}]{4,8})(?![\p{L}\p{Nd}@/+$৳-]|[.,:]\p{Nd}|[ -]\p{Nd}|\.\p{L})"""
    )
    private val link = Regex(
        """[\s:=#"'“”‘’,–-]*(?:(?:is|will be|হল|হলো|হচ্ছে|है|هو|adalah|ialah|ay|es|est|é|為|为|は|：|입니다|to sign in|to log in|to verify)\s*)?[:=#"'“”‘’\s–-]*""",
        RegexOption.IGNORE_CASE
    )
    private val reverseLink = Regex(
        """[\s:="'“”‘’,–-]*(?:(?:is|হল|হলো|হচ্ছে|es|est|é|adalah)\s+)?(?:(?:your|the|আপনার|এটি|su|votre|seu)\s+(?:[\p{L}][\p{L}\w.-]{1,20}\s+){0,2})?""",
        RegexOption.IGNORE_CASE
    )
    private val instruction = Regex("""(?i)\b(?:use|enter)\s+$""")
    private val purpose = Regex(
        """(?i)^\s+(?:to (?:sign in|log in|verify|authenticate)|as (?:your |the )?(?:login )?otp)\b"""
    )
    private val origin = Regex("""(?m)^@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,} #([A-Za-z0-9]{4,8})(?: @[a-zA-Z0-9.-]+)?\s*\z""")
    private val alternative = Regex("""(?i)\s*(?:or|/|,|and|বা|या)\s*""")
    private val date = Regex("""(?:\d{4}-\d{2}-\d{2}|\d{2}-\d{2}-\d{4})""")

    // Only a unique high-confidence candidate gets a copy action. Keep original glyphs for display.
    internal fun classifyForCategory(body: String): OtpDetectionResult {
        if (body.length > 8192) return OtpDetectionResult(false)
        origin.find(body)?.groupValues?.get(1)?.takeIf { it.any(Char::isDigit) }?.let {
            return OtpDetectionResult(true, it, confidence = 100)
        }
        val contexts = context.findAll(body).toList()
        val candidates = linkedMapOf<String, Int>()
        var previousEnd = -1
        var previousScore = 0
        var index = 0
        for (match in token.findAll(body)) {
            val value = match.value
            if (value.none(Char::isDigit) || date.matches(value)) continue
            val start = match.range.first
            val end = match.range.last + 1
            while (index < contexts.size && contexts[index].range.last < start) index++
            val left = contexts.getOrNull(index - 1)?.range?.last?.plus(1)
            val right = contexts.getOrNull(index)?.range?.first
            val score = when {
                left != null && start - left <= 28 && link.matches(body.substring(left, start)) -> 95
                right != null && right - end in 0..36 && reverseLink.matches(body.substring(end, right)) -> 90
                instruction.containsMatchIn(body.substring((start - 14).coerceAtLeast(0), start)) &&
                    purpose.containsMatchIn(body.substring(end, minOf(end + 24, body.length))) -> 90
                previousScore >= 90 && start - previousEnd <= 10 &&
                    alternative.matches(body.substring(previousEnd, start)) -> previousScore
                else -> 10
            }
            previousScore = score
            previousEnd = end
            if (score >= 90) candidates[value] = score
        }
        val result = candidates.keys.singleOrNull()
        return OtpDetectionResult(candidates.isNotEmpty(), result, confidence = when {
            result != null -> candidates.getValue(result)
            previousEnd >= 0 -> 10
            else -> 0
        })
    }


    private val phoneRegex = Regex("""(\+?\d{1,3}[-.\s]?\(?\d{2,4}\)?[-.\s]?\d{3,4}[-.\s]?\d{3,4})""")
    private val urlRegex = Regex("""https?://[^\s]+""")

    fun detectOtp(body: String, smartMessagingEnabled: Boolean = true): OtpDetectionResult =
        if (smartMessagingEnabled) classifyForCategory(body) else OtpDetectionResult(false)

    internal enum class CopyTarget { CODE, NUMBER, LINK, TEXT }

    internal fun extractCopyableEntity(body: String, detection: OtpDetectionResult = detectOtp(body)): Pair<CopyTarget, String> {
        detection.otpCode?.let { return CopyTarget.CODE to it }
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
