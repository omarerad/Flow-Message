package com.flowmessage.data.model

import com.flowmessage.util.BlocklistUtils

internal fun List<Conversation>.findConversationForRoute(value: String): Conversation? {
    firstOrNull { it.id == value || it.tempId == value }?.let { return it }
    val normalized = BlocklistUtils.normalizePhoneNumber(value)
    if (normalized.isEmpty()) return null
    return firstOrNull {
        BlocklistUtils.normalizePhoneNumber(it.phoneNumber) == normalized ||
            BlocklistUtils.normalizePhoneNumber(it.subtitle) == normalized
    }
}
