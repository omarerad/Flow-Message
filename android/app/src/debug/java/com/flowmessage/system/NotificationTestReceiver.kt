package com.flowmessage.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class NotificationTestReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_TEST_NOTIFICATION = "com.flowmessage.TEST_NOTIFICATION"
        const val LEGACY_ACTION_TEST_NOTIFICATION = "com.hyper.messages.TEST_NOTIFICATION"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TEST_NOTIFICATION || intent.action == LEGACY_ACTION_TEST_NOTIFICATION) {
            receiveAsync { NotificationHelper.postTest(context.applicationContext) }
        }
    }
}
