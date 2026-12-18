package com.flowmessage.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log
import com.flowmessage.FlowMessageApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

private val broadcasts = CoroutineScope(SupervisorJob() + Dispatchers.IO)

// Completion runs even if dispatch rejects the job or cancellation wins before its body starts.
internal fun BroadcastReceiver.receiveAsync(work: suspend () -> Unit) {
    val result = goAsync()
    val job = try {
        broadcasts.launch {
            try {
                withTimeout(8_500) { work() }
            } catch (failure: Exception) {
                Log.e(NotificationHelper.TAG, "Broadcast processing failed: ${failure.javaClass.simpleName}")
            }
        }
    } catch (failure: Exception) {
        result.finish()
        Log.e(NotificationHelper.TAG, "Broadcast dispatch failed")
        return
    }
    job.invokeOnCompletion { result.finish() }
}

class SmsRoleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.ACTION_DEFAULT_SMS_PACKAGE_CHANGED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as FlowMessageApp
        if (intent.action == Telephony.Sms.Intents.ACTION_DEFAULT_SMS_PACKAGE_CHANGED) {
            app.systemBlocklistProvider.get().invalidateAccess()
        }
        receiveAsync {
            if (app.smsRepository.refreshDefaultSmsStatus()) {
                NotificationHelper.createNotificationChannels(app)
            } else {
                NotificationHelper.clearConversations(app)
            }
        }
    }
}
