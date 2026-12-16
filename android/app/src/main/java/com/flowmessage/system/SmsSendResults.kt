package com.flowmessage.system

import android.app.Activity
import android.os.SystemClock

/** Collects the carrier's callbacks for the separate parts of one outgoing message. */
internal class SmsSendResults(private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime) {
    data class Outcome(val resultCode: Int, val anySent: Boolean)

    private data class Progress(
        val startedAt: Long,
        val count: Int,
        val parts: MutableMap<Int, Int> = mutableMapOf(),
        var reported: Boolean = false
    )

    private val pending = mutableMapOf<String, Progress>()

    fun record(id: String, part: Int, count: Int, result: Int): Int? =
        collect(id, part, count, result)?.resultCode

    @Synchronized
    fun collect(id: String, part: Int, count: Int, result: Int, waitForAll: Boolean = false): Outcome? {
        if (part !in 0 until count) return null
        if (count == 1) return Outcome(result, result == Activity.RESULT_OK)
        val now = elapsedRealtime()
        pending.entries.removeAll { now - it.value.startedAt > 15 * 60_000L }
        val progress = pending.getOrPut(id) { Progress(now, count) }
        if (progress.reported || progress.count != count) return null

        progress.parts.putIfAbsent(part, result)
        if (waitForAll && progress.parts.size != count) return null
        val failure = progress.parts.values.firstOrNull { it != Activity.RESULT_OK }
        val finalResult = failure ?: Activity.RESULT_OK.takeIf { progress.parts.size == count } ?: return null
        progress.reported = true
        val anySent = Activity.RESULT_OK in progress.parts.values
        progress.parts.clear()
        return Outcome(finalResult, anySent)
    }
}
