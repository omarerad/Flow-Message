package com.flowmessage.system

import android.app.KeyguardManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle

internal object OtpClipboard {
    fun clip(code: String): ClipData = ClipData.newPlainText("Verification code", code.copyableOtp()).apply {
        description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }

    fun copy(context: Context, code: String, confirmed: () -> Unit) {
        if (context.getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false) return
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        try {
            clipboard.setPrimaryClip(clip(code))
            if (Build.VERSION.SDK_INT < 33) confirmed()
        } catch (_: SecurityException) {
            // Some devices disallow clipboard access from background receivers.
        }
    }
}
