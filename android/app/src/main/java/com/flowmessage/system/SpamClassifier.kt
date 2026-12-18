package com.flowmessage.system

import com.flowmessage.data.model.SpamSensitivity
import java.net.IDN
import java.net.URI
import java.text.Normalizer
import java.util.Locale

internal enum class SpamCategory {
    NORMAL, PROMOTIONAL, SUSPECTED_SPAM, HIGH_CONFIDENCE_SPAM, PHISHING, FINANCIAL_SCAM,
    VERIFICATION, TRANSACTIONAL, UNKNOWN
}

internal enum class SpamIndicator {
    LINK, DECEPTIVE_LINK, SHORT_LINK, CREDENTIAL_REQUEST, URGENCY, ACCOUNT_PRESSURE,
    FINANCIAL_LURE, PAYMENT_REQUEST, PROMOTION, OBFUSCATION, EMPHASIS, REPORTED_SENDER,
    ESTABLISHED_SENDER, MODEL_SIGNAL
}

internal enum class SpamRisk { LOW, UNCERTAIN, ELEVATED }

internal data class SpamAssessment(
    val category: SpamCategory,
    val risk: SpamRisk,
    val indicators: Set<SpamIndicator>,
    val warn: Boolean,
    val ruleVersion: Int = 1,
    val modelVersion: String? = null
)

/** Bounded, qualitative warning rules. All URL operations are string parsing. */
internal object SpamClassifier {
    private val link = Regex("""(?i)(?:https?://|www\.)[^\s<>"“”]+|(?<![@\p{L}\p{N}])(?:[\p{L}\p{N}-]+\.){2,}[\p{L}]{2,63}(?:/[^\s<>"“”]*)?""")
    private val decoration = Regex("[\\p{Cf}\\u0640\\u064b-\\u065f]")
    private val whitespace = Regex("[\\s\\p{Z}]+")
    private val repeatedPunctuation = Regex("[!?！？]{3,}")
    private val spacedSecrets = Regex("""\b(?:p\s+i\s+n|p\s+a\s+s\s+s\s+w\s+o\s+r\s+d|o\s+t\s+p)\b""")
    private val request = phrases(
        "enter your password", "confirm your password", "send your pin", "share your otp",
        "reply with your code", "verify your credentials", "provide your card number",
        "enter your card details", "confirm your identity", "update your banking details",
        "পিন পাঠান", "ওটিপি দিন", "কার্ড নম্বর দিন", "أرسل رمز", "ادخل كلمة المرور",
        "أدخل كلمة المرور", "رمز را ارسال", "رمز عبور را وارد", "شماره کارت را وارد",
        "otp din", "pin pathan", "arsil ramz", "ramz ra ersal"
    )
    private val secretContext = phrases("enter your", "share your", "reply with your", "send your")
    private val pressure = phrases(
        "account suspended", "account will be suspended", "account will be locked",
        "account is locked", "parcel on hold", "delivery failed", "return your parcel",
        "অ্যাকাউন্ট বন্ধ", "পার্সেল আটকে", "حسابك معلق", "سيتم إيقاف حسابك",
        "حساب شما مسدود", "بسته شما متوقف"
    )
    private val urgency = phrases(
        "act now", "immediately", "within 24 hours", "final warning", "urgent", "last chance",
        "এখনই", "জরুরি", "فورا", "عاجل", "فوری", "همین حالا"
    )
    private val lure = phrases(
        "you have won", "you won", "lottery winner", "claim your prize", "guaranteed profit",
        "double your money", "guaranteed return", "inheritance claim", "inheritance funds",
        "pre approved loan", "loan approved", "claim your refund", "claim your cashback",
        "crypto investment", "লটারি জিতেছেন", "নিশ্চিত লাভ", "جائزة نقدية", "ربح مضمون",
        "جایزه نقدی", "سود تضمینی"
    )
    private val payment = phrases(
        "pay a fee", "pay the fee", "pay now", "transfer money", "processing fee",
        "advance payment", "release fee", "delivery fee", "redelivery fee",
        "ফি দিন", "টাকা পাঠান", "ادفع الرسوم", "حول المال", "هزینه را پرداخت", "واریز کنید"
    )
    private val promotion = phrases("sale", "free trial", "special offer", "discount", "unsubscribe", "ছাড়", "خصم", "تخفیف")
    private val verification = phrases("verification code", "one time password", "security code", "otp", "যাচাইকরণ কোড", "رمز التحقق", "کد تایید")
    private val transaction = phrases("credited", "debited", "receipt", "appointment", "tracking number", "delivered", "জমা হয়েছে", "تم الإيداع", "واریز شد")
    private val digits = Regex("""\b[0-9]{4,8}\b""")
    private val shortHosts = setOf("bit.ly", "tinyurl.com", "t.co", "is.gd", "cutt.ly")
    private val protectedDomains = setOf("paypal.com", "apple.com", "microsoft.com", "ups.com", "dhl.com")
    private val webIp = Regex("""[0-9]{1,3}(?:\.[0-9]{1,3}){3}""")
    private val confusable = mapOf('а' to 'a', 'е' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'х' to 'x', 'і' to 'i', 'у' to 'y')

    fun assess(
        body: String,
        sensitivity: SpamSensitivity,
        allowed: Boolean = false,
        priorReports: Int = 0,
        priorCorrections: Int = 0,
        replied: Boolean = false,
        model: SpamModelSignal? = null
    ): SpamAssessment {
        val original = body.take(8_192)
        val text = normalize(original)
        val indicators = linkedSetOf<SpamIndicator>()
        link.findAll(text).take(12).forEach {
            indicators += SpamIndicator.LINK
            indicators += examineUrl(it.value)
        }
        val spaced = spacedSecrets.containsMatchIn(text)
        val capitalCount = original.count { it in 'A'..'Z' }
        val latinCount = capitalCount + original.count { it in 'a'..'z' }
        val credential = request.containsMatchIn(text) || spaced && secretContext.containsMatchIn(text)
        val urgent = urgency.containsMatchIn(text)
        val pressured = pressure.containsMatchIn(text)
        val financial = lure.containsMatchIn(text)
        val pay = payment.containsMatchIn(text)
        val promotional = promotion.containsMatchIn(text)
        val verify = verification.containsMatchIn(text) && digits.containsMatchIn(text)
        val transactional = transaction.containsMatchIn(text)
        val established = replied || priorCorrections > priorReports
        val reported = priorReports >= 2 && priorReports > priorCorrections
        if (credential) indicators += SpamIndicator.CREDENTIAL_REQUEST
        if (urgent) indicators += SpamIndicator.URGENCY
        if (pressured) indicators += SpamIndicator.ACCOUNT_PRESSURE
        if (financial) indicators += SpamIndicator.FINANCIAL_LURE
        if (pay) indicators += SpamIndicator.PAYMENT_REQUEST
        if (promotional) indicators += SpamIndicator.PROMOTION
        if (spaced || decoration.containsMatchIn(original)) indicators += SpamIndicator.OBFUSCATION
        if (repeatedPunctuation.containsMatchIn(original) || latinCount >= 20 && capitalCount * 4 >= latinCount * 3) {
            indicators += SpamIndicator.EMPHASIS
        }
        if (reported) indicators += SpamIndicator.REPORTED_SENDER
        if (established) indicators += SpamIndicator.ESTABLISHED_SENDER
        if (model?.elevated == true) indicators += SpamIndicator.MODEL_SIGNAL

        val linked = SpamIndicator.LINK in indicators
        val deceptive = SpamIndicator.DECEPTIVE_LINK in indicators
        val shortened = SpamIndicator.SHORT_LINK in indicators
        val phishing = linked && (credential && (pressured || deceptive || urgent) || pressured && deceptive)
        val scam = financial && pay
        val strong = phishing || scam
        val contextual = !verify && !transactional &&
            (credential && linked || pressured && pay && linked || financial && urgent && (linked || reported))
        val modelSupported = model?.elevated == true && linked && (pay || pressured)
        val weaker = !verify && !transactional &&
            (credential && reported || pressured && (shortened || urgent) && linked || modelSupported)
        val warn = strong || !established && when (sensitivity) {
            SpamSensitivity.CONSERVATIVE -> false
            SpamSensitivity.BALANCED -> contextual
            SpamSensitivity.AGGRESSIVE -> contextual || weaker
        }
        val category = when {
            phishing -> SpamCategory.PHISHING
            scam -> SpamCategory.FINANCIAL_SCAM
            verify -> SpamCategory.VERIFICATION
            transactional -> SpamCategory.TRANSACTIONAL
            contextual || weaker -> SpamCategory.SUSPECTED_SPAM
            promotional -> SpamCategory.PROMOTIONAL
            text.isBlank() || text.none { it in 'a'..'z' } -> SpamCategory.UNKNOWN
            else -> SpamCategory.NORMAL
        }
        return SpamAssessment(
            category, when {
                strong -> SpamRisk.ELEVATED
                contextual || weaker -> SpamRisk.UNCERTAIN
                else -> SpamRisk.LOW
            }, indicators, warn && !allowed, modelVersion = model?.version
        )
    }

    private fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(decoration, "").replace('ي', 'ی').replace('ى', 'ی')
        .replace('ك', 'ک').map { ch -> ch.digitToIntOrNull()?.let { '0' + it } ?: ch }
        .joinToString("").replace(whitespace, " ").trim()

    private fun phrases(vararg values: String): Regex = values.joinToString("|", "(?<![\\p{L}\\p{N}])(?:", ")(?![\\p{L}\\p{N}])") {
        Regex.escape(normalize(it))
    }.toRegex()

    private fun examineUrl(value: String): Set<SpamIndicator> {
        val url = value.trimEnd('.', ',', ')', '!', '?', '،', '؛')
        val uri = runCatching { URI(if (url.startsWith("http")) url else "https://$url") }.getOrNull()
        val authority = uri?.rawAuthority ?: return emptySet()
        val host = authority.substringAfterLast('@').let {
            if (it.startsWith('[')) it.substringBefore(']') + "]" else it.substringBefore(':')
        }.trimEnd('.')
        if (host.startsWith('[')) return setOf(SpamIndicator.DECEPTIVE_LINK)
        val ascii = runCatching { IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES) }.getOrNull() ?: return emptySet()
        val unicode = IDN.toUnicode(ascii)
        val folded = unicode.map { confusable[it] ?: it }.joinToString("")
        val misleading = protectedDomains.any { domain ->
            (folded == domain && ascii != domain) || ".$folded.".contains(".$domain.") &&
                folded != domain && !folded.endsWith(".$domain")
        }
        return buildSet {
            if (ascii in shortHosts) add(SpamIndicator.SHORT_LINK)
            if ('@' in authority || webIp.matches(ascii) || misleading ||
                ascii.count { it == '.' } >= 5) add(SpamIndicator.DECEPTIVE_LINK)
        }
    }
}
