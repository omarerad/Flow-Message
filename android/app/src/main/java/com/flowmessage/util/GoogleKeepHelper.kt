package com.flowmessage.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import com.flowmessage.data.model.Message

data class KeepNotePayload(
    val title: String,
    val body: String
)

object GoogleKeepHelper {
    const val ACTION_CREATE_NOTE = "com.google.android.gms.actions.CREATE_NOTE"
    const val EXTRA_NAME = "com.google.android.gms.actions.extra.NAME"
    const val EXTRA_TEXT = "com.google.android.gms.actions.extra.TEXT"
    const val KEEP_PACKAGE = "com.google.android.keep"

    private const val LAUNCH_DEBOUNCE_MS = 600L

    @Volatile
    private var lastLaunchMs: Long = 0L

    fun buildKeepNotePayload(
        messages: List<Message>,
        conversationTitle: String?,
        conversationPhone: String?,
        isSingleConversation: Boolean = true
    ): KeepNotePayload {
        val ordered = messages
            .distinctBy { it.id }
            .sortedWith(compareBy<Message> { it.dateTimestamp }.thenBy { it.id })

        val resolvedTitle = if (isSingleConversation) {
            conversationTitle?.takeIf { it.isNotBlank() }
                ?: conversationPhone?.takeIf { it.isNotBlank() }
                ?: if (ordered.size > 1) "Saved Messages" else "Saved Message"
        } else {
            "Saved Messages"
        }

        val resolvedBody = ordered.joinToString("\n\n") { msg ->
            msg.text.takeIf { it.isNotBlank() }
                ?: msg.subject?.takeIf { it.isNotBlank() }
                ?: if (msg.attachments.isNotEmpty()) "[Attachment]" else "[Empty message]"
        }

        return KeepNotePayload(
            title = resolvedTitle,
            body = resolvedBody
        )
    }

    fun buildCreateNoteIntent(payload: KeepNotePayload, targetPackage: String? = KEEP_PACKAGE): Intent {
        return Intent(ACTION_CREATE_NOTE).apply {
            type = "text/plain"
            putExtra(EXTRA_NAME, payload.title)
            putExtra(EXTRA_TEXT, payload.body)
            putExtra(Intent.EXTRA_SUBJECT, payload.title)
            putExtra(Intent.EXTRA_TEXT, payload.body)
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildShareFallbackIntent(payload: KeepNotePayload): Intent {
        val shareText = if (payload.title.isNotBlank() && payload.body.isNotBlank()) {
            "${payload.title}\n\n${payload.body}"
        } else {
            payload.body.ifBlank { payload.title }
        }
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, payload.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        return Intent.createChooser(baseIntent, "Add to Keep").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun openInGoogleKeepOrShare(
        context: Context,
        payload: KeepNotePayload,
        onError: (String) -> Unit = {}
    ): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastLaunchMs < LAUNCH_DEBOUNCE_MS) {
            return false
        }
        lastLaunchMs = now

        val pm = context.packageManager

        val keepIntent = buildCreateNoteIntent(payload, targetPackage = KEEP_PACKAGE)
        if (canResolve(pm, keepIntent)) {
            val launched = runCatching {
                context.startActivity(keepIntent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }

        val genericNoteIntent = buildCreateNoteIntent(payload, targetPackage = null)
        if (canResolve(pm, genericNoteIntent)) {
            val launched = runCatching {
                context.startActivity(genericNoteIntent)
                true
            }.getOrDefault(false)
            if (launched) return true
        }

        val shareIntent = buildShareFallbackIntent(payload)
        return try {
            context.startActivity(shareIntent)
            true
        } catch (_: ActivityNotFoundException) {
            onError("No app available to save note")
            false
        } catch (_: Exception) {
            onError("Unable to open Google Keep or share sheet")
            false
        }
    }

    private fun canResolve(pm: PackageManager, intent: Intent): Boolean {
        return runCatching {
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
        }.getOrDefault(false)
    }
}
