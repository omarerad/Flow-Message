package com.flowmessage.system

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.flowmessage.data.local.DeletedTombstoneEntity
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.flow.first

internal object OtpNotification {
    const val ACTION = "com.flowmessage.COPY_VERIFICATION_CODE"
    const val TIME = "otp_time"
    const val MESSAGE = "otp_message_id"

    fun invalidate(context: Context, thread: String? = null, ids: Set<String>? = null) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            for (item in manager.activeNotifications) {
                val id = item.notification.extras.getString(MESSAGE) ?: continue
                if (thread != null && item.tag != "conversation_$thread") continue
                if (ids != null && "msg_$id" !in ids) continue
                manager.cancel(item.tag, item.id)
                SmsReceiver.clearThreadHistory(item.tag.removePrefix("conversation_"))
            }
            NotificationHelper.updateGroupSummary(context, manager)
        }
    }

    suspend fun copy(context: Context, intent: Intent, thread: String, confirmed: () -> Unit) {
        val id = intent.getStringExtra(NotificationActionReceiver.EXTRA_MSG_ID)?.toLongOrNull() ?: return
        val time = intent.getLongExtra(TIME, -1)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val privacy = context.flowPrivacy()
        privacy.state.first { it.ready }
        val entry = EntryPointAccessors.fromApplication(context.applicationContext, SystemEntryPoint::class.java)
        val settings = entry.settingsDataStore().getSettings()
        val key = "msg_$id"
        if ("$key:$time" in settings.hiddenOtpMessages) return
        val metadata = entry.threadMetadataDao().getByThreadId(thread)
        if (metadata?.isBlocked == true || metadata?.isMuted == true || entry.spamProtection().warns(key, time)) return
        val deleted = entry.deletedTombstoneDao()
        if (key in deleted.getTargetIdsByType(DeletedTombstoneEntity.TYPE_MESSAGE) ||
            thread in deleted.getTargetIdsByType(DeletedTombstoneEntity.TYPE_CONVERSATION)) return
        if (!NotificationHelper.isDefaultSmsApp(context)) return
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf("body", "address"),
            "_id=? AND thread_id=? AND date=? AND read=0", arrayOf(id.toString(), thread, time.toString()), null
        )?.use { row ->
            if (!row.moveToFirst()) return
            val address = row.getString(1) ?: return
            if (NotificationActionReceiver.isContactMuted(context, address, thread) ||
                BlocklistEvaluator.evaluateSmsBlockStatus(address, settings.blockedEntries,
                    settings.exceptionEntries, BlockAddress.region(context)).isBlocked) return
            val code = OtpExtractor.detectOtp(row.getString(0) ?: return).otpCode ?: return
            if (!privacy.state.value.allowNotificationAction(thread, address)) return
            if (manager.activeNotifications.none { it.tag == "conversation_$thread" &&
                    it.notification.extras.getString(MESSAGE) == id.toString() }) return
            OtpClipboard.copy(context, code, confirmed)
        }
    }
}
