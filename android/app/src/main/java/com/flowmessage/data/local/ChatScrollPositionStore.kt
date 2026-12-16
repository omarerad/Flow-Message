package com.flowmessage.data.local

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight persisted per-conversation scroll position store.
 * Stores [anchorMessageId], [firstVisibleItemIndex], and [firstVisibleItemScrollOffset]
 * keyed by [threadId] in SharedPreferences so positions survive app restarts.
 */
object ChatScrollPositionStore {
    private const val PREFS_NAME = "flow_chat_scroll_positions"
    private const val MAX_ENTRIES = 200

    data class SavedPosition(
        val anchorMessageId: String?,
        val index: Int,
        val offset: Int
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(
        context: Context,
        threadId: String,
        anchorMessageId: String?,
        index: Int,
        offset: Int
    ) {
        if (threadId.isBlank()) return
        val p = prefs(context)
        val encoded = "${index.coerceAtLeast(0)}|${offset.coerceAtLeast(0)}|${anchorMessageId.orEmpty()}"
        val editor = p.edit().putString(threadId, encoded)
        if (p.all.size > MAX_ENTRIES) {
            val oldest = p.all.keys.firstOrNull { it != threadId }
            if (oldest != null) editor.remove(oldest)
        }
        editor.apply()
    }

    fun get(context: Context, threadId: String): SavedPosition? {
        if (threadId.isBlank()) return null
        val raw = prefs(context).getString(threadId, null) ?: return null
        val parts = raw.split("|", limit = 3)
        if (parts.size < 2) return null
        val idx = parts[0].toIntOrNull()?.coerceAtLeast(0) ?: return null
        val off = parts[1].toIntOrNull()?.coerceAtLeast(0) ?: 0
        val anchorId = parts.getOrNull(2)?.takeIf { it.isNotBlank() }
        return SavedPosition(anchorMessageId = anchorId, index = idx, offset = off)
    }

    fun clear(context: Context, threadId: String) {
        if (threadId.isBlank()) return
        prefs(context).edit().remove(threadId).apply()
    }
}
