package com.flowmessage.util

import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

object StartupProfiler {
    private const val TAG = "StartupPerf"

    @Volatile
    var processStartMs: Long = SystemClock.elapsedRealtime()
        private set

    private val firstActivityFrameLogged = AtomicBoolean(false)
    private val firstComposeLogged = AtomicBoolean(false)
    private val firstItemLogged = AtomicBoolean(false)
    private val listPopulatedLogged = AtomicBoolean(false)
    private val cleanFrameLogged = AtomicBoolean(false)
    private val interactiveLogged = AtomicBoolean(false)

    fun markProcessStart() {
        processStartMs = SystemClock.elapsedRealtime()
        firstActivityFrameLogged.set(false)
        firstComposeLogged.set(false)
        firstItemLogged.set(false)
        listPopulatedLogged.set(false)
        cleanFrameLogged.set(false)
        interactiveLogged.set(false)
    }

    fun logStage(stage: String, durationMs: Long? = null, extra: String = "") {
        val sinceStart = SystemClock.elapsedRealtime() - processStartMs
        val durPart = if (durationMs != null) " dur=${durationMs}ms" else ""
        val extraPart = if (extra.isNotEmpty()) " $extra" else ""
        Log.i(TAG, "stage=$stage t+${sinceStart}ms$durPart$extraPart")
    }

    fun logFirstActivityFrameIfNeeded() {
        if (firstActivityFrameLogged.compareAndSet(false, true)) {
            logStage("first_activity_frame")
        }
    }

    fun logFirstComposeIfNeeded() {
        if (firstComposeLogged.compareAndSet(false, true)) {
            logStage("first_compose_frame")
        }
    }

    fun logFirstConvItemIfNeeded(convId: String) {
        if (firstItemLogged.compareAndSet(false, true)) {
            logStage("first_conv_item_composed", extra = "id=$convId")
        }
    }

    fun logListPopulatedIfNeeded(count: Int) {
        if (listPopulatedLogged.compareAndSet(false, true)) {
            logStage("conv_list_populated", extra = "convs=$count")
        }
    }

    fun logCleanFrameIfNeeded() {
        if (cleanFrameLogged.compareAndSet(false, true)) {
            logStage("first_clean_frame")
        }
    }

    fun logInteractiveIfNeeded(conversationCount: Int) {
        if (interactiveLogged.compareAndSet(false, true)) {
            logStage("conversation_list_interactive", extra = "convs=$conversationCount")
        }
    }
}
