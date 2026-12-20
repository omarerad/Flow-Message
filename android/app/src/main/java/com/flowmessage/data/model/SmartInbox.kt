package com.flowmessage.data.model

import com.flowmessage.util.OtpExtractor
import java.math.BigDecimal
import java.text.Normalizer
import java.util.Locale

private val spaces = Regex("[\\s\\p{Z}]+")
private val invisible = Regex("\\p{Cf}")
internal fun normalized(text: String): String {
    val clean = Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
    return buildString(clean.length) {
        for (c in clean) append(when {
            c.isDigit() -> '0' + c.digitToInt()
            c == '٬' -> ','
            c == '٫' -> '.'
            else -> c
        })
    }.replace(invisible, "").replace(spaces, " ").trim()
}

internal class RuleMatcher(rule: InboxRule) {
    private fun terms(value: String) = value.split(',', '،', '，', '\n').map(::normalized).filter(String::isNotEmpty)
    private fun senderKey(value: String) = if (value.all { it.isDigit() || it in "+- ()" }) value.filter(Char::isDigit) else value
    private val senders = terms(rule.senders).map(::senderKey).toSet()
    private val includes = terms(rule.include)
    private val excludes = terms(rule.exclude)
    private val all = rule.all
    private val sim = rule.subscription
    fun matches(sender: String, body: String, sub: Int?): Boolean {
        if (sim != null && sim != sub || excludes.any(body::contains)) return false
        val from = senderKey(normalized(sender)) in senders
        val words = includes.any(body::contains)
        return when {
            includes.isEmpty() && senders.isEmpty() -> sim != null || excludes.isNotEmpty()
            all -> (senders.isEmpty() || from) && (includes.isEmpty() || words)
            else -> from || words
        }
    }
}

internal object SmartInbox {
    const val VERSION = 4
    private val paymentCode = Regex("""(?i)\botp for (?:a )?payment of (?:tk|bdt|usd|inr|৳|₹) *[\d,.]+ is (\d{4,8})\b""")
    fun paymentOtp(text: String) = paymentCode.find(text)?.groupValues?.get(1)
    private val promo = Regex("""\b(cashback of|offer|discount|promo|sale|coupon|win now|limited time|shop now|offre|rabatt|oferta|sconto|indirim|скидка|diskon)\b|% *(off|cashback)|ছাড়|অফার|خصم|优惠|セール|할인|ऑफर|giảm giá|особлива пропозиція|скидки|promocja|reducere|korting|خصومات|промокод|προσφορά|sleva|kedvezmény|rabattkod|הנחה|تخفیف|رعایت|छुट|தள்ளுபடி|తగ్గింపు|सवलत|ડિસ્કાઉન્ટ|ਛੋਟ|കിഴിവ്|ರಿಯಾಯಿತಿ|වට්ටම්|ส่วนลด|diskaun|diskuwento|優惠""")
    private const val currencyCodes = "tk|bdt|usd|inr|eur|gbp|pkr|aed|sar|try|rub|idr|myr|php|jpy|cny|npr|lkr|ils|pln|czk|huf|sek|uah|ron|thb|vnd|krw|brl|cad|aud"
    internal val currencies = currencyCodes.split('|').toSet()
    private val money = Regex("""(?:\b(?:$currencyCodes)\b|[৳$€£₹₽₺₱฿₫₩]|টাকা)""")
    private val event = Regex("""\b(recharge|withdrawn|deposit|payment|debited|credited|charged|received|paid|spent|sent|purchase|withdrawal|debit|credit|cash out|add money|refund|refunded|reversed|transfer|transferred|salary|pago|paiement|zahlung|pagamento|оплата|pembayaran|ödeme)\b|পেমেন্ট|পেয়েছেন|ডেবিট|भुगतान|تم دفع|支付|決済|결제|thanh toán|কেটে নেওয়া|পেয়েছেন|peyechhen|зараховано|تم خصم|برداشت|भुक्तानी|ادائیگی|பணம்|చెల్లింపు|ચુકવણી|ਭੁਗਤਾਨ|പണമടയ്ക്കൽ|ಪಾವತಿ|ගෙවීම|שולם|betaling|płatność|plată|πληρωμή|platba|fizetés|betalning|bayaran|bayad|ชำระเงิน|付款""")
    private val evidence = Regex("""\b(successful(?:ly)?|completed|confirmed|failed|declined|pending|unsuccessful|trxid|txn|balance|account|card|debited|credited|charged|paid|spent|refunded|reversed|salary|withdrawn)\b|সফল|পেয়েছেন|পেয়েছেন|peyechhen|কেটে নেওয়া|ব্যালেন্স|نجاح|成功|완료|सफल|موفق|کامیاب|வெற்றி|విజయవంతం|સફળ|ਸਫਲ|വിജയിച്ചു|ಯಶಸ್ವಿ|සාර්ථක|בהצלחה|başarılı|успешно|успішно|erfolgreich|réussi|exitoso|sucesso|riuscito|geslaagd|udana|reușită|επιτυχής|úspěšná|sikeres|genomförd|berhasil|berjaya|matagumpay|thành công|สำเร็จ|完了""")
    private val bill = Regex("""\b(bill|invoice|outstanding|due date|amount due|overdue|pay before|facture|factura|rechnung|fatura|счёт)\b|বিল|فاتورة|账单|請求書|बिल""")
    private val paid = Regex("""\b(paid|payment received|payment successful|paid successfully|payment of .+ successful)\b""")
    private val subjects = listOf(
        Triple(HomeMessageFilter.SECURITY, Regex("login|sign.in|password|device|security|connexion|anmeldung|вход|登录|লগইন|تسجيل الدخول"), Regex("new|detected|suspicious|attempt|changed|reset|alert|unknown|blocked|নতুন|جديد|异常")),
        Triple(HomeMessageFilter.TRAVEL, Regex("flight|boarding|airline|train|hotel|journey|pnr|volo|vuelo|flug|рейс|航班|ফ্লাইট|رحلة"), Regex("book|confirm|ticket|gate|depart|cancel|delay|pnr|seat|check.in|নিশ্চিত|تأكيد|确认")),
        Triple(HomeMessageFilter.APPOINTMENTS, Regex("appointment|clinic|doctor|consultation|rendez.vous|termin|cita|অ্যাপয়েন্টমেন্ট|موعد|预约"), Regex("confirm|scheduled|remind|book|cancel|reschedul|tomorrow|নিশ্চিত|تأكيد|确认")),
        Triple(HomeMessageFilter.ORDERS, Regex("order|parcel|shipment|courier|package|tracking|commande|pedido|bestellung|заказ|অর্ডার|طلب|订单"), Regex("deliver|shipped|dispatch|confirm|cancel|tracking|transit|arriv|livr|enviado|versand|достав|ডেলিভারি|شحن|发货")),
        Triple(HomeMessageFilter.TELECOM, Regex("""recharge|airtime|mobile data|validity|[0-9] *(?:gb|mb)\b|রিচার্জ|رصيد|流量"""), Regex("balance|success|expir|remaining|pack|valid|used|সফল|剩余")),
        Triple(HomeMessageFilter.UPDATES, Regex("service|account|system|subscription|server"), Regex("maintenance|unavailable|updated|activated|suspended|interruption|restored"))
    )
    private val conversational = Regex("""\b(hey|hi|bro|hello|thanks|can you|are you|see you|meet me|love you|how are|hola|salut|привет)\b|কেমন|তুমি|你好|مرحبا""")
    private val automated = Regex("do not reply|unsubscribe|automated|no.reply|https?://")
    val link = Regex("""(?i)\b(?:https?://|www\.)[\p{L}0-9-]+(?:\.[\p{L}0-9-]+)*\.[\p{L}]{2,}(?:[/?#]\S*)?""")

    // Only discard unambiguous ASCII negatives. Unicode may contain currency symbols,
    // invisible separators or compatibility forms, so leave it to the full classifier.
    fun couldContainCurrency(text: String): Boolean {
        var start = 0
        for (i in 0..text.length) {
            val c = if (i == text.length) ' ' else text[i]
            if (c > '\u007f' || c == '$') return true
            if (c in 'a'..'z' || c in 'A'..'Z') continue
            if (i - start in 2..3 && text.substring(start, i).lowercase(Locale.ROOT) in currencies) return true
            start = i + 1
        }
        return false
    }

    fun classify(body: String, known: Boolean, outgoing: Boolean, replyable: Boolean): HomeMessageFilter? {
        if (body.isBlank()) return null
        if (!outgoing && (OtpExtractor.extractOtp(body).isOtp || paymentOtp(body) != null)) return HomeMessageFilter.OTP
        if (promo.containsMatchIn(body)) return HomeMessageFilter.PROMOTIONS
        val financial = money.containsMatchIn(body) && event.containsMatchIn(body) && evidence.containsMatchIn(body) &&
            !("recharge" in body && "balance" in body && body.indexOf("balance") < (money.find(body)?.range?.first ?: 0))
        if (bill.containsMatchIn(body) && !paid.containsMatchIn(body) && !financial) return HomeMessageFilter.BILLS
        val scores = mutableMapOf<HomeMessageFilter, Int>()
        for ((category, subject, action) in subjects) {
            if (subject.containsMatchIn(body) && action.containsMatchIn(body)) scores[category] = 80
        }
        if (financial) scores[HomeMessageFilter.TRANSACTIONS] = 90
        if (replyable && !automated.containsMatchIn(body)) {
            val score = (if (known || outgoing) 55 else 15) + (if (conversational.containsMatchIn(body)) 45 else 0) +
                (if ('?' in body) 10 else 0)
            if (score >= 55) scores[HomeMessageFilter.PERSONAL] = score.coerceAtMost(70)
        }
        val best = scores.maxByOrNull { it.value } ?: return null
        return best.key.takeUnless { scores.any { it.key != best.key && best.value - it.value < 8 } }
    }
}

data class Movement(
    val currency: String, val amount: BigDecimal, val expense: BigDecimal, val income: BigDecimal,
    val out: BigDecimal, val reference: String?, val refund: Boolean,
    val fees: BigDecimal, val incoming: Boolean, val withdrawal: Boolean
)

internal object FinancialParser {
    private val units = java.util.Currency.getAvailableCurrencies().map { it.currencyCode.lowercase(Locale.ROOT) }.toSet()
    private val amount = Regex("""(?<!\p{L})([a-z]{3}|tk|[৳$€£₹₽₺₱฿₫₩])\.? *(\d{1,18}(?:[., ]\d{3}){0,5}(?:[.,]\d{1,2})?|\d{1,2}(?:,\d{2}){1,4},\d{3}(?:\.\d{1,2})?)(?!\d|[.,]\d)|(?<!\d)(\d{1,18}(?:[., ]\d{3}){0,5}(?:[.,]\d{1,2})?) *(টাকা|[a-z]{3}\b)""")
    private val rejected = Regex("""not yet|not debited|not received|has not|cannot|unsuccessful|fail|unsuccess|declin|pending|rejected|cancel|not (?:been )?(?:successful|paid|completed|charged|debited)|on hold|request|will be|due tomorrow|please pay|otp|verification code|অসম্পূর্ণ|ব্যর্থ""")
    private val complete = Regex("""\b(successful(?:ly)?|completed|debited|credited|received|charged|spent|paid|refunded|reversed|withdrawn|transferred)\b|সফল|পেয়েছেন|পেয়েছেন|peyechhen|কেটে নেওয়া""")
    private val secondary = Regex("""balance|available|credit limit|reward|cashback|ব্যালেন্স""")
    private val fee = Regex("""fee|service charge|commission|ফি""")
    private val purchase = Regex("""\b(payment|purchase|spent|paid|charged|pos|recharge|subscription)\b|পেমেন্ট|রিচার্জ""")
    private val incoming = Regex("""credited|received|add money|deposit|salary|payroll|পেয়েছেন|পেয়েছেন|peyechhen""")
    private val reversal = Regex("""refund|reversal|reversed""")
    private val outgoing = Regex("""কেটে নেওয়া|debited|withdraw|cash out|transferred|money sent|send money""")
    private val ref = Regex("""\b(?:trxid|txnid|txn(?: id)?|ref(?:erence)?(?: no)?|transaction id)\b[: #.-]*([a-z0-9-]{5,})""")
    fun parse(body: String): Movement? {
        if (rejected.containsMatchIn(body) || !complete.containsMatchIn(body)) return null
        var principal: BigDecimal? = null
        var currency: String? = null
        var fees = BigDecimal.ZERO
        var end = 0
        for (match in amount.findAll(body)) {
            val unit = match.groupValues[1].ifEmpty { match.groupValues[4] }
            if (unit.length == 3 && unit !in units) continue
            val context = body.substring(end, match.range.first).takeLast(42)
            end = match.range.last + 1
            if (secondary.containsMatchIn(context)) continue
            val code = when (unit) {
                "টাকা", "tk", "৳" -> "BDT"
                "₽" -> "RUB"
                "₺" -> "TRY"
                "₱" -> "PHP"
                "฿" -> "THB"
                "₫" -> "VND"
                "₩" -> "KRW"
                "$" -> if ("usd" in body) "USD" else return null
                "€" -> "EUR"
                "£" -> "GBP"
                "₹" -> "INR"
                else -> unit.uppercase(Locale.ROOT)
            }
            if (currency != null && currency != code) return null
            currency = code
            val raw = match.groupValues[2].ifEmpty { match.groupValues[3] }.replace(" ", "")
            val split = raw.indexOfLast { it == '.' || it == ',' }
            val decimal = split >= 0 && raw.length - split <= 3
            val number = raw.filter(Char::isDigit).toBigDecimalOrNull()?.movePointLeft(if (decimal) raw.length - split - 1 else 0) ?: return null
            if (number.precision() > 18) return null
            if (fee.containsMatchIn(context)) fees += number
            else if (principal == null) principal = number else return null
        }
        val zero = BigDecimal.ZERO
        val value = principal ?: if (fees > zero) zero else return null
        val refund = reversal.containsMatchIn(body)
        val credit = incoming.containsMatchIn(body) || refund
        val spend = !credit && purchase.containsMatchIn(body) && "cash out" !in body
        if (!credit && !spend && !outgoing.containsMatchIn(body) && fees == zero) return null
        return Movement(currency ?: return null, value, fees + if (spend) value else zero,
            if (credit && !refund && ("salary" in body || "payroll" in body)) value else zero,
            fees + if (credit) zero else value, ref.find(body)?.groupValues?.get(1), refund, fees, credit,
            "cash out" in body || "withdraw" in body)
    }
}
