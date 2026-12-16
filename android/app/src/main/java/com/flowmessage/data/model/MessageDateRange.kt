package com.flowmessage.data.model

import java.time.LocalDate
import java.time.ZoneId

data class MessageDateRange(val start: LocalDate, val end: LocalDate? = null) {
    init {
        require(end == null || !end.isBefore(start))
    }

    fun bounds(zone: ZoneId): MessageDateBounds = MessageDateBounds(
        start.atStartOfDay(zone).toInstant().toEpochMilli(),
        (end ?: start).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    )
}

data class MessageDateBounds(val startMillis: Long, val endExclusiveMillis: Long) {
    // MMS providers normally store seconds. Round up to preserve the half-open bounds.
    val startSeconds: Long get() = ceilSeconds(startMillis)
    val endExclusiveSeconds: Long get() = ceilSeconds(endExclusiveMillis)

    private fun ceilSeconds(millis: Long): Long =
        Math.floorDiv(millis, 1_000L) + if (millis % 1_000L == 0L) 0 else 1
}
