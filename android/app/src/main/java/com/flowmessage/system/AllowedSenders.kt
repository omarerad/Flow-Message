package com.flowmessage.system

import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.ExceptionEntry
import java.text.DateFormat
import java.util.Date
import java.util.UUID

internal fun AppSettings.withAllowedSenders(addresses: List<String>, name: String?, region: String?): AppSettings {
    val known = exceptionEntries.mapTo(hashSetOf()) { BlockAddress.key(it.number, region) }
    val today = DateFormat.getDateInstance(DateFormat.SHORT).format(Date())
    val added = addresses.mapNotNull { address ->
        if (!(BlockAddress.number(address) != null || BlockAddress.isSender(address))) return@mapNotNull null
        if (!known.add(BlockAddress.key(address, region))) return@mapNotNull null
        ExceptionEntry(
            id = UUID.randomUUID().toString(),
            number = address,
            name = name?.trim()?.takeIf { addresses.size == 1 && it.isNotEmpty() },
            addedAt = today
        )
    }
    return if (added.isEmpty()) this else copy(exceptionEntries = exceptionEntries + added)
}
