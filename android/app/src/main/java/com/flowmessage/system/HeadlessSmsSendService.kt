package com.flowmessage.system

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.SubscriptionManager
import com.flowmessage.FlowMessageApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class HeadlessSmsSendService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scope.launch {
            try {
                if (intent?.action != android.telephony.TelephonyManager.ACTION_RESPOND_VIA_MESSAGE || !NotificationHelper.isDefaultSmsApp(application)) return@launch
                val uri = intent.data ?: return@launch
                if (uri.scheme !in setOf("sms", "smsto", "mms", "mmsto")) return@launch
                val address = uri.schemeSpecificPart?.substringBefore('?') ?: return@launch
                val recipient = ReplyCapabilityDetector().normalize(address) ?: return@launch
                if (recipient.kind == SmsSenderKind.ALPHANUMERIC) return@launch
                val body = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() } ?: return@launch
                val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
                    intent.getIntExtra("subscription", -1))
                (application as FlowMessageApp).smsRepository.sendSms(recipient.key, body, subId = subId)
            } finally {
                stopSelfResult(startId)
            }
        }
        return START_NOT_STICKY
    }
}
