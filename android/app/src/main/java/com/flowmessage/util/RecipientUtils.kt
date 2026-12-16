package com.flowmessage.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import com.flowmessage.data.model.Conversation
import java.util.Locale

enum class RecipientType {
    PERSONAL,
    BUSINESS,
    SERVICE,
    SHORTCODE,
    UNKNOWN
}

data class RecipientAnalysis(
    val rawAddress: String,
    val dialableNumber: String?,
    val whatsAppNumber: String?,
    val displayName: String,
    val secondaryText: String? = null,
    val recipientType: RecipientType,
    val isWhatsAppEligible: Boolean,
    val isDialable: Boolean,
    val ineligibilityReason: String? = null
)

object RecipientUtils {

    private val LETTER_REGEX = Regex("[a-zA-Z]")
    private val DIGIT_REGEX = Regex("\\d")
    private val NON_DIGIT_REGEX = Regex("\\D")
    private val NON_DIALABLE_REGEX = Regex("[^\\d#*]")

    private val BUSINESS_KEYWORDS = listOf(
        "bank", "shop", "store", "tech", "care", "customer", "service", "express",
        "mart", "ltd", "inc", "corp", "company", "hospital", "clinic", "pharmacy",
        "hotel", "restaurant", "pizza", "courier", "logistics", "office", "agency",
        "travel", "telecom", "support", "helpdesk", "enterprise"
    )

    fun isAlphanumericSenderId(address: String?): Boolean {
        if (address.isNullOrBlank()) return false
        return LETTER_REGEX.containsMatchIn(address.trim())
    }

    fun isShortcode(digitsOnly: String?): Boolean {
        if (digitsOnly.isNullOrBlank()) return false
        return digitsOnly.length in 3..6
    }

    /**
     * Normalizes an international phone number for WhatsApp deep-linking:
     * - Strips non-digits and leading "00" exit code
     * - Normalizes Bangladesh 11-digit "01xxxxxxxxx" or 10-digit "1xxxxxxxxx" to "8801xxxxxxxxx"
     * - Returns null for alphanumeric IDs, shortcodes (<7 digits), or >15 digits.
     */
    fun formatWhatsAppNumber(rawPhone: String?): String? {
        if (rawPhone.isNullOrBlank()) return null
        val trimmed = rawPhone.trim()
        if (isAlphanumericSenderId(trimmed)) return null

        val sanitized = if (trimmed.startsWith("00")) trimmed.substring(2) else trimmed
        val digitsOnly = sanitized.replace(NON_DIGIT_REGEX, "")

        if (digitsOnly.length < 7 || digitsOnly.length > 15) return null

        if (digitsOnly.length == 11 && digitsOnly.startsWith("01")) {
            return "880${digitsOnly.substring(1)}"
        }
        if (digitsOnly.length == 10 && digitsOnly.startsWith("1")) {
            return "880$digitsOnly"
        }
        return digitsOnly
    }

    fun extractDialableNumber(rawPhone: String?): String? {
        if (rawPhone.isNullOrBlank()) return null
        val trimmed = rawPhone.trim()
        if (isAlphanumericSenderId(trimmed)) return null

        val hasPlus = trimmed.startsWith("+")
        val cleanDigits = trimmed.replace(NON_DIALABLE_REGEX, "")
        if (cleanDigits.length < 3) return null

        return if (hasPlus) "+$cleanDigits" else cleanDigits
    }

    fun resolveRecipientDetails(rawAddress: String?): RecipientAnalysis {
        if (rawAddress.isNullOrBlank()) {
            return RecipientAnalysis(
                rawAddress = "",
                dialableNumber = null,
                whatsAppNumber = null,
                displayName = "Unknown",
                recipientType = RecipientType.UNKNOWN,
                isWhatsAppEligible = false,
                isDialable = false,
                ineligibilityReason = "No recipient provided"
            )
        }

        val raw = rawAddress.trim()
        val hasLetters = isAlphanumericSenderId(raw)
        val dialable = extractDialableNumber(raw)
        val waNumber = formatWhatsAppNumber(raw)
        val digits = raw.replace(NON_DIGIT_REGEX, "")

        if (hasLetters) {
            return RecipientAnalysis(
                rawAddress = raw,
                dialableNumber = null,
                whatsAppNumber = null,
                displayName = raw,
                recipientType = RecipientType.SERVICE,
                isWhatsAppEligible = false,
                isDialable = false,
                ineligibilityReason = "Alphanumeric service sender ID cannot receive WhatsApp messages"
            )
        }

        if (isShortcode(digits)) {
            return RecipientAnalysis(
                rawAddress = raw,
                dialableNumber = dialable,
                whatsAppNumber = null,
                displayName = raw,
                recipientType = RecipientType.SHORTCODE,
                isWhatsAppEligible = false,
                isDialable = dialable != null,
                ineligibilityReason = "Special service number/shortcode cannot receive WhatsApp messages"
            )
        }

        val isEligible = waNumber != null
        return RecipientAnalysis(
            rawAddress = raw,
            dialableNumber = dialable,
            whatsAppNumber = waNumber,
            displayName = raw,
            recipientType = RecipientType.PERSONAL,
            isWhatsAppEligible = isEligible,
            isDialable = dialable != null,
            ineligibilityReason = if (isEligible) null else "Invalid phone number format for WhatsApp"
        )
    }

    fun resolveRecipientDetails(conversation: Conversation?): RecipientAnalysis {
        if (conversation == null) return resolveRecipientDetails(null as String?)
        return resolveRecipientDetails(
            title = conversation.title,
            subtitle = conversation.subtitle,
            phoneNumber = conversation.phoneNumber
        )
    }

    fun resolveRecipientDetails(
        title: String?,
        subtitle: String? = null,
        phoneNumber: String? = null
    ): RecipientAnalysis {
        val cleanTitle = title.orEmpty().trim()
        val cleanSubtitle = subtitle.orEmpty().trim()
        val explicitPhone = phoneNumber.orEmpty().trim()

        var candidateNumber = ""
        var displayName = cleanTitle.ifEmpty { "Unknown" }
        var secondaryText: String? = cleanSubtitle.ifEmpty { null }

        if (explicitPhone.isNotEmpty()) {
            candidateNumber = explicitPhone
            if (cleanTitle.isNotEmpty() && cleanTitle != explicitPhone) {
                displayName = cleanTitle
                secondaryText = explicitPhone
            }
        }

        if (candidateNumber.isEmpty()) {
            val subtitleHasDigits = DIGIT_REGEX.containsMatchIn(cleanSubtitle)
            val titleHasDigits = DIGIT_REGEX.containsMatchIn(cleanTitle)
            val titleHasLetters = LETTER_REGEX.containsMatchIn(cleanTitle)
            val subtitleHasLetters = LETTER_REGEX.containsMatchIn(cleanSubtitle)

            when {
                cleanSubtitle.isNotEmpty() && subtitleHasDigits && !subtitleHasLetters -> {
                    candidateNumber = cleanSubtitle
                    displayName = cleanTitle.ifEmpty { cleanSubtitle }
                    secondaryText = cleanSubtitle
                }
                cleanTitle.isNotEmpty() && titleHasDigits && !titleHasLetters -> {
                    candidateNumber = cleanTitle
                    displayName = cleanTitle
                    secondaryText = cleanSubtitle.ifEmpty { null }
                }
                cleanSubtitle.isNotEmpty() && subtitleHasDigits -> {
                    candidateNumber = cleanSubtitle
                    displayName = cleanTitle.ifEmpty { cleanSubtitle }
                    secondaryText = cleanSubtitle
                }
                cleanTitle.isNotEmpty() && titleHasDigits -> {
                    candidateNumber = cleanTitle
                    displayName = cleanTitle
                }
                else -> {
                    candidateNumber = explicitPhone.ifEmpty { cleanSubtitle.ifEmpty { cleanTitle } }
                    displayName = cleanTitle.ifEmpty { "Unknown" }
                }
            }
        }

        val rawAddress = candidateNumber.ifEmpty { cleanTitle.ifEmpty { "Unknown" } }
        val hasLetters = isAlphanumericSenderId(candidateNumber)
        val digits = candidateNumber.replace(NON_DIGIT_REGEX, "")
        val dialable = extractDialableNumber(candidateNumber)
        val waNumber = formatWhatsAppNumber(candidateNumber)

        if (hasLetters && dialable == null) {
            return RecipientAnalysis(
                rawAddress = rawAddress,
                dialableNumber = null,
                whatsAppNumber = null,
                displayName = displayName,
                secondaryText = secondaryText,
                recipientType = RecipientType.SERVICE,
                isWhatsAppEligible = false,
                isDialable = false,
                ineligibilityReason = "Alphanumeric service sender ID cannot receive WhatsApp messages"
            )
        }

        if (isShortcode(digits)) {
            return RecipientAnalysis(
                rawAddress = rawAddress,
                dialableNumber = dialable,
                whatsAppNumber = null,
                displayName = displayName,
                secondaryText = secondaryText,
                recipientType = RecipientType.SHORTCODE,
                isWhatsAppEligible = false,
                isDialable = dialable != null,
                ineligibilityReason = "Special service number/shortcode cannot receive WhatsApp messages"
            )
        }

        val lowerName = displayName.lowercase(Locale.US)
        val isBusiness = BUSINESS_KEYWORDS.any { lowerName.contains(it) }
        val recipientType = if (isBusiness) RecipientType.BUSINESS else RecipientType.PERSONAL
        val isEligible = waNumber != null

        return RecipientAnalysis(
            rawAddress = rawAddress,
            dialableNumber = dialable,
            whatsAppNumber = waNumber,
            displayName = displayName,
            secondaryText = secondaryText,
            recipientType = recipientType,
            isWhatsAppEligible = isEligible,
            isDialable = dialable != null,
            ineligibilityReason = if (isEligible) {
                null
            } else {
                "Recipient does not have a valid WhatsApp-compatible telephone number"
            }
        )
    }

    fun buildDialIntent(dialableNumber: String): Intent {
        return Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(dialableNumber)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildWhatsAppIntent(whatsAppNumber: String): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse("whatsapp://send?phone=$whatsAppNumber")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildWhatsAppWebIntent(whatsAppNumber: String): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$whatsAppNumber")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildViewContactIntent(context: Context, phoneNumber: String): Intent {
        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        runCatching {
            context.contentResolver.query(
                lookupUri,
                arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.LOOKUP_KEY),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    val key = cursor.getString(1)
                    val contactUri = ContactsContract.Contacts.getLookupUri(id, key)
                    if (contactUri != null) {
                        return Intent(Intent.ACTION_VIEW, contactUri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                }
            }
        }
        return Intent(
            ContactsContract.Intents.SHOW_OR_CREATE_CONTACT,
            Uri.fromParts("tel", phoneNumber, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openDialer(
        context: Context,
        conversation: Conversation,
        onToast: ((String) -> Unit)? = null
    ): Boolean = openDialer(context, resolveRecipientDetails(conversation), onToast)

    fun openDialer(
        context: Context,
        rawAddress: String,
        onToast: ((String) -> Unit)? = null
    ): Boolean = openDialer(context, resolveRecipientDetails(rawAddress), onToast)

    fun openDialer(
        context: Context,
        analysis: RecipientAnalysis,
        onToast: ((String) -> Unit)? = null
    ): Boolean {
        val number = analysis.dialableNumber
        if (!analysis.isDialable || number.isNullOrBlank()) {
            onToast?.invoke("Cannot dial service sender \"${analysis.displayName}\"")
            return false
        }
        return runCatching {
            context.startActivity(buildDialIntent(number))
            true
        }.getOrElse {
            onToast?.invoke("Failed to call ${analysis.displayName}")
            false
        }
    }

    fun openWhatsApp(
        context: Context,
        conversation: Conversation,
        onToast: ((String) -> Unit)? = null
    ): Boolean = openWhatsApp(context, resolveRecipientDetails(conversation), onToast)

    fun openWhatsApp(
        context: Context,
        rawAddress: String,
        onToast: ((String) -> Unit)? = null
    ): Boolean = openWhatsApp(context, resolveRecipientDetails(rawAddress), onToast)

    fun openWhatsApp(
        context: Context,
        analysis: RecipientAnalysis,
        onToast: ((String) -> Unit)? = null
    ): Boolean {
        val phone = analysis.whatsAppNumber
        if (!analysis.isWhatsAppEligible || phone.isNullOrBlank()) {
            val errorMsg = if (analysis.recipientType == RecipientType.SERVICE ||
                analysis.recipientType == RecipientType.SHORTCODE
            ) {
                "Cannot open WhatsApp for service sender \"${analysis.displayName}\""
            } else {
                "Cannot open WhatsApp: invalid phone number for \"${analysis.displayName}\""
            }
            onToast?.invoke(errorMsg)
            return false
        }

        val nativeIntent = buildWhatsAppIntent(phone)
        if (nativeIntent.resolveActivity(context.packageManager) != null) {
            return runCatching {
                context.startActivity(nativeIntent)
                true
            }.getOrDefault(false)
        }

        return runCatching {
            context.startActivity(buildWhatsAppWebIntent(phone))
            true
        }.getOrElse {
            onToast?.invoke("WhatsApp is not installed on this device")
            false
        }
    }

    fun openContact(
        context: Context,
        conversation: Conversation,
        onToast: ((String) -> Unit)? = null
    ): Boolean {
        val analysis = resolveRecipientDetails(conversation)
        val number = analysis.dialableNumber ?: analysis.rawAddress.takeIf { it.isNotBlank() }
        if (number.isNullOrBlank() || !analysis.isDialable) {
            onToast?.invoke("No contact number available for \"${analysis.displayName}\"")
            return false
        }
        return runCatching {
            context.startActivity(buildViewContactIntent(context, number))
            true
        }.getOrElse {
            onToast?.invoke("Could not open contacts app")
            false
        }
    }
}
