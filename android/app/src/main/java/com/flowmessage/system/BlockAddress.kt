package com.flowmessage.system

import android.content.Context
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.flowmessage.util.SearchText
import java.util.Locale

internal object BlockAddress {
    private val separators = Regex("[\\r\\n,;،؛]+")
    private val phone = Regex("\\+?[0-9().\\-\\p{Zs}]+")
    private val sender = Regex("[A-Za-z0-9]{1,11}")
    private val idd = Regex("\\+[1-9][0-9]{6,14}")

    fun split(input: String): List<String> = input.split(separators).map(String::trim).filter(String::isNotEmpty)

    fun asciiDigits(value: String): String = buildString(value.length) {
        for (character in value) {
            val digit = character.digitToIntOrNull()
            append(if (digit == null) character else '0' + digit)
        }
    }

    fun region(context: Context): String? {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        return runCatching { telephony?.simCountryIso }.getOrNull()?.takeIf { it.length == 2 }
            ?.uppercase(Locale.ROOT)
            ?: runCatching { telephony?.networkCountryIso }.getOrNull()?.takeIf { it.length == 2 }
                ?.uppercase(Locale.ROOT)
    }

    fun number(value: String): String? {
        val ascii = asciiDigits(value.trim())
        if (!phone.matches(ascii)) return null
        val compact = ascii.filter { it in '0'..'9' || it == '+' }
        return compact.takeIf {
            if (it.startsWith('+')) idd.matches(it) else it.length in 2..15
        }
    }

    fun isSender(value: String): Boolean =
        sender.matches(value) && value.any { it in 'A'..'Z' || it in 'a'..'z' } &&
            !value.equals("Unknown", ignoreCase = true)

    fun e164(number: String, region: String?): String? {
        if (number.length < 7) return null
        // International input supplies its own calling code.
        val country = region ?: if (number.startsWith('+')) "ZZ" else return null
        return PhoneNumberUtils.formatNumberToE164(number, country)
    }

    fun key(value: String, region: String?): String {
        val number = number(value)
        return if (number != null) e164(number, region) ?: number
        else BlocklistEvaluator.normalizePhoneNumber(value).lowercase(Locale.ROOT)
    }

    fun matchesSearch(value: String, name: String?, query: String, region: String?): Boolean {
        val text = SearchText(query)
        if (text.matches(value) || name?.let(text::matches) == true) return true
        val digits = asciiDigits(query).filter(Char::isDigit)
        if (digits.isEmpty() || !phone.matches(asciiDigits(query))) return false
        return asciiDigits(value).filter(Char::isDigit).contains(digits) || key(value, region).contains(digits)
    }
}
