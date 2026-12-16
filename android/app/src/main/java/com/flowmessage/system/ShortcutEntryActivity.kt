package com.flowmessage.system

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.flowmessage.MainActivity

internal const val NEW_MESSAGE_SHORTCUT_ACTION = "com.axeon.flowmessage.action.SHORTCUT_NEW_MESSAGE"
internal const val OPEN_CONVERSATION_SHORTCUT_ACTION = "com.axeon.flowmessage.action.SHORTCUT_OPEN_CONVERSATION"

/** Keeps the static shortcut's system-added CLEAR_TASK flag away from MainActivity. */
class ShortcutEntryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == NEW_MESSAGE_SHORTCUT_ACTION) {
            startActivity(Intent(this, MainActivity::class.java)
                .setAction(NEW_MESSAGE_SHORTCUT_ACTION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        }
        finish()
    }
}
