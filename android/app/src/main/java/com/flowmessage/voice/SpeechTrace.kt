package com.flowmessage.voice

import android.os.SystemClock
import android.util.Log

/** Opt in via log.tag.FlowSpeech=DEBUG. Only static stage names and counters. */
class SpeechTrace(private val start: Long = SystemClock.elapsedRealtimeNanos()) {
    private val enabled = Log.isLoggable("FlowSpeech", Log.DEBUG)
    internal fun mark(stage: String) {
        if (enabled) Log.d("FlowSpeech", "t=$start $stage us=${(SystemClock.elapsedRealtimeNanos()-start)/1000}")
    }
}
