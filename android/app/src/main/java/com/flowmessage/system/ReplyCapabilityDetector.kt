package com.flowmessage.system

import java.util.Locale
import javax.inject.Inject
import kotlinx.serialization.Serializable

enum class ReplyCapability { REPLY_AVAILABLE, ONE_WAY_CONFIRMED, UNKNOWN }

internal enum class SmsSenderKind { PHONE_NUMBER, ALPHANUMERIC, SHORT_CODE, UNKNOWN }

internal data class SmsSenderIdentity(val key: String, val kind: SmsSenderKind)

@Serializable
internal enum class VerifiedSmsCategory { GOVERNMENT, BANK, OPERATOR, OTP, AUTOMATED, OTHER }

@Serializable
internal data class VerifiedSmsSender(
    val senderId: String,
    val displayName: String,
    val category: VerifiedSmsCategory,
    val verificationSource: String,
    val oneWayConfirmed: Boolean
)

class ReplyCapabilityDetector @Inject constructor() {
    internal fun detect(replyPathPresent: Boolean?, verifiedOneWay: Boolean): ReplyCapability = when {
        replyPathPresent == true -> ReplyCapability.REPLY_AVAILABLE
        replyPathPresent == false && verifiedOneWay -> ReplyCapability.ONE_WAY_CONFIRMED
        else -> ReplyCapability.UNKNOWN
    }

    internal fun normalize(address: String?): SmsSenderIdentity? {
        val raw = address?.trim()?.takeIf(String::isNotEmpty) ?: return null
        if (numericAddress.matches(raw)) {
            val digits = raw.filter { it in '0'..'9' }
            if (digits.length !in 1..15) return null
            val international = raw.startsWith('+')
            val kind = if (!international && digits.length <= 6) SmsSenderKind.SHORT_CODE else SmsSenderKind.PHONE_NUMBER
            return SmsSenderIdentity(if (international) "+$digits" else digits, kind)
        }
        if (raw.equals("unknown", ignoreCase = true) ||
            !alphanumericAddress.matches(raw) || raw.none { it in 'A'..'Z' || it in 'a'..'z' }
        ) return null
        return SmsSenderIdentity(raw.uppercase(Locale.ROOT), SmsSenderKind.ALPHANUMERIC)
    }

    internal fun multipartReplyPath(
        format: String?,
        complete: Boolean,
        parts: List<Pair<String?, Boolean?>>
    ): Boolean? {
        if (format != "3gpp" || !complete || parts.isEmpty()) return null
        val firstSender = normalize(parts.first().first) ?: return null
        if (parts.any { normalize(it.first) != firstSender || it.second == null }) return null
        return parts.any { it.second == true }
    }

    private companion object {
        val numericAddress = Regex("[+]?[0-9(). -]+")
        val alphanumericAddress = Regex("[a-zA-Z0-9][a-zA-Z0-9 ._-]{0,31}")
    }
}

data class ReplyComposerState(
    val capability: ReplyCapability = ReplyCapability.UNKNOWN,
    val manuallyEnabled: Boolean = false
) {
    val disabled: Boolean get() = capability == ReplyCapability.ONE_WAY_CONFIRMED && !manuallyEnabled
}
