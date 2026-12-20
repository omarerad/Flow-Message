package com.flowmessage.system

import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SmsMessage
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.text.BidiFormatter
import androidx.core.content.ContextCompat
import com.flowmessage.MainActivity
import com.flowmessage.R
import com.flowmessage.data.local.ScheduledSmsDao
import com.flowmessage.data.local.ScheduledSmsEntity
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.withSmsSignature
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.SmsFeedbackBatch
import com.flowmessage.data.model.ScheduledMessage
import com.flowmessage.data.model.ScheduledMessageStatus
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ScheduledSmsReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "ScheduledSmsReceiver"
        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        const val ACTION_TRIGGER_SCHEDULED_SMS = "com.flowmessage.ACTION_TRIGGER_SCHEDULED_SMS"
        const val ACTION_SMS_SENT = "com.flowmessage.ACTION_SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.flowmessage.ACTION_SMS_DELIVERED"

        const val LEGACY_ACTION_TRIGGER_SCHEDULED_SMS = "com.hyper.messages.ACTION_TRIGGER_SCHEDULED_SMS"
        const val LEGACY_ACTION_SMS_SENT = "com.hyper.messages.ACTION_SMS_SENT"
        const val LEGACY_ACTION_SMS_DELIVERED = "com.hyper.messages.ACTION_SMS_DELIVERED"

        const val EXTRA_SCHEDULED_ID = "scheduled_id"
        internal const val EXTRA_SCHEDULE_REVISION = "schedule_revision"
        internal const val EXTRA_ALLOW_LATE = "allow_late"
        const val EXTRA_ATTEMPT = "attempt"

        const val EXTRA_NORMAL_MSG_ID = "EXTRA_NORMAL_MSG_ID"
        const val EXTRA_NORMAL_DEST = "EXTRA_NORMAL_DEST"
        const val EXTRA_NORMAL_BODY = "EXTRA_NORMAL_BODY"
        internal const val EXTRA_SMS_ROW_ID = "sms_row_id"
        const val EXTRA_NORMAL_PART = "EXTRA_NORMAL_PART"
        const val EXTRA_NORMAL_PART_COUNT = "EXTRA_NORMAL_PART_COUNT"
        const val EXTRA_FEEDBACK_BATCH_ID = "feedback_batch_id"
        const val EXTRA_FEEDBACK_BATCH_INDEX = "feedback_batch_index"
        const val EXTRA_FEEDBACK_BATCH_SIZE = "feedback_batch_size"
        const val EXTRA_SEND_ATTEMPT = "sms_send_attempt"
        private val multipartResults = SmsSendResults()
        private val deliveryResults = SmsSendResults()
        private val earlyScheduledDelivery = android.util.LruCache<String, Boolean>(128)
        private val earlySmsDelivery = android.util.LruCache<String, Int>(128)
        private val batchResults = SmsSendResults()

        internal fun partCallbacks(context: Context, intent: Intent, key: String, count: Int): ArrayList<PendingIntent> =
            ArrayList(List(count) { index ->
                val partIntent = Intent(intent).apply {
                    data = Uri.fromParts("flowmessage-sms", "${intent.action}/$key/$index", null)
                    putExtra(EXTRA_NORMAL_PART, index)
                    putExtra(EXTRA_NORMAL_PART_COUNT, count)
                }
                val flags = if (intent.action == ACTION_SMS_DELIVERED) {
                    // Telephony fills in the status-report PDU and may report a temporary state first.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                } else PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
                PendingIntent.getBroadcast(context, 0, partIntent, flags)
            })

        internal fun playSendResult(context: Context, batch: SmsFeedbackBatch?, result: Int) {
            val finalResult = if (batch == null) result
                else batchResults.record(batch.id, batch.index, batch.size, result) ?: return
            EntryPointAccessors.fromApplication(context, SystemEntryPoint::class.java).hapticController()
                .feedback(if (finalResult == Activity.RESULT_OK) HapticAction.MESSAGE_SENT else HapticAction.MESSAGE_SEND_FAILED)
        }

        const val RETRY_INTERVAL_MILLIS = 10 * 60 * 1000L // 10 minutes
        const val MAX_ATTEMPTS = 6
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val capturedResultCode = resultCode
        Log.d(TAG, "onReceive action: $action")

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        receiverScope.launch {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(appContext, SystemEntryPoint::class.java)
                val dao = entryPoint.scheduledSmsDao()
                val eventBus = entryPoint.smsEventBus()
                val settingsDataStore = entryPoint.settingsDataStore()

                ScheduledSmsManager.coordinate {
                    when (action) {
                        ACTION_TRIGGER_SCHEDULED_SMS, LEGACY_ACTION_TRIGGER_SCHEDULED_SMS -> {
                            val settings = runCatching { settingsDataStore.getSettings() }.getOrDefault(AppSettings())
                            handleTriggerScheduledSms(appContext, intent, dao, eventBus, settings)
                        }
                        ACTION_SMS_SENT, LEGACY_ACTION_SMS_SENT -> {
                            handleSmsSent(appContext, intent, capturedResultCode, dao, eventBus)
                        }
                        ACTION_SMS_DELIVERED, LEGACY_ACTION_SMS_DELIVERED -> {
                            handleSmsDelivered(appContext, intent, capturedResultCode, dao, eventBus)
                        }
                        AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                            ScheduledSmsManager.rescheduleAllPending(appContext, dao, eventBus, markOverdueMissed = false)
                        Intent.ACTION_BOOT_COMPLETED,
                        Intent.ACTION_MY_PACKAGE_REPLACED,
                        Intent.ACTION_TIME_CHANGED,
                        Intent.ACTION_TIMEZONE_CHANGED,
                        "android.intent.action.TIME_SET" -> {
                            Log.i(TAG, "System event: restoring all pending scheduled alarms")
                            ScheduledSmsManager.rescheduleAllPending(appContext, dao, eventBus)
                        }
                        else -> Log.w(TAG, "Unhandled action: $action")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling $action", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleTriggerScheduledSms(
        context: Context,
        intent: Intent,
        dao: ScheduledSmsDao,
        eventBus: SmsEventBus,
        settings: AppSettings
    ) {
        val id = intent.getStringExtra(EXTRA_SCHEDULED_ID) ?: return
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "flowmessage:ScheduledSmsWakeLock")
        wakeLock?.acquire(20000L)

        try {
            val entity = dao.getById(id) ?: run {
                Log.w(TAG, "Scheduled message $id not found in DB")
                return
            }
            val item = entity.toDomain()
            val now = System.currentTimeMillis()
            val expectedRevision = if (intent.hasExtra(EXTRA_SCHEDULE_REVISION)) {
                intent.getLongExtra(EXTRA_SCHEDULE_REVISION, Long.MIN_VALUE)
            } else {
                null
            }
            if (!ScheduledSmsManager.canDispatch(item, expectedRevision, now)) return

            // Overdue check: if initial attempt and overdue by > 15 minutes
            if (!intent.getBooleanExtra(EXTRA_ALLOW_LATE, false) && item.attemptCount == 0 &&
                now - item.scheduledTime > ScheduledSmsManager.OVERDUE_THRESHOLD_MILLIS
            ) {
                Log.w(TAG, "Message $id missed schedule window (>15m). Marking as missed.")
                val missedEntity = entity.copy(
                    status = ScheduledMessageStatus.MISSED.id,
                    nextRetryTime = 0L,
                    lastError = "Device was powered off during scheduled time",
                    updatedAt = now
                )
                dao.upsert(missedEntity)
                ScheduledSmsManager.cancelAlarm(context, id)
                eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(missedEntity.toDomain()))
                return
            }

            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.SEND_SMS
            ) == PackageManager.PERMISSION_GRANTED

            if (!hasPermission || !NotificationHelper.isDefaultSmsApp(context)) {
                Log.e(TAG, "SEND_SMS permission not granted. Permanent failure.")
                val contactName = item.recipientName ?: getContactName(context, item.recipientAddress) ?: item.recipientAddress
                val failedEntity = entity.copy(
                    status = ScheduledMessageStatus.FAILED.id,
                    attemptCount = item.attemptCount + 1,
                    nextRetryTime = 0L,
                    lastError = "Missing SMS permission or default role",
                    updatedAt = now
                )
                dao.upsert(failedEntity)
                ScheduledSmsManager.cancelAlarm(context, id)
                showFailureNotification(context, id, item.conversationId, item.recipientAddress, contactName, "Missing SMS permission or default role")
                eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(failedEntity.toDomain()))
                return
            }

            val nextAttempt = item.attemptCount + 1
            Log.d(TAG, "Executing attempt $nextAttempt of $MAX_ATTEMPTS for message $id")

            val sendingEntity = entity.copy(
                status = ScheduledMessageStatus.SENDING.id,
                attemptCount = nextAttempt,
                nextRetryTime = 0L,
                lastError = "Sending attempt $nextAttempt of $MAX_ATTEMPTS...",
                updatedAt = maxOf(now, entity.updatedAt + 1)
            )
            dao.upsert(sendingEntity)
            eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(sendingEntity.toDomain()))

            val smsManager = resolveSmsManager(context, item.simSlot, item.subId)

            val outgoingBody = settings.withSmsSignature(item.messageBody)
            val sentIntent = Intent(context, ScheduledSmsReceiver::class.java).apply {
                action = ACTION_SMS_SENT
                putExtra(EXTRA_SCHEDULED_ID, id)
                putExtra(EXTRA_ATTEMPT, nextAttempt)
                putExtra(EXTRA_SCHEDULE_REVISION, sendingEntity.updatedAt)
                putExtra(EXTRA_NORMAL_BODY, outgoingBody)
            }
            val parts = smsManager.divideMessage(outgoingBody)
            val key = "$id:${sendingEntity.updatedAt}"
            val sentIntents = partCallbacks(context, sentIntent, key, parts.size)
            val deliveryIntents = if (settings.deliveryReportsEnabled) {
                val deliveryIntent = Intent(sentIntent).apply {
                    action = ACTION_SMS_DELIVERED
                    removeExtra(EXTRA_NORMAL_BODY)
                }
                partCallbacks(context, deliveryIntent, key, parts.size)
            } else {
                null
            }

            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(
                    item.recipientAddress,
                    null,
                    parts,
                    sentIntents,
                    deliveryIntents
                )
            } else {
                smsManager.sendTextMessage(
                    item.recipientAddress,
                    null,
                    outgoingBody,
                    sentIntents.single(),
                    deliveryIntents?.single()
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during handleTriggerScheduledSms for $id", e)
            val entity = dao.getById(id)
            if (entity != null) {
                handleSendFailure(context, entity, entity.attemptCount, "Error: ${e.message}", dao, eventBus)
            }
        } finally {
            try {
                if (wakeLock?.isHeld == true) {
                    wakeLock.release()
                }
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun handleSmsSent(
        context: Context,
        intent: Intent,
        resultCode: Int,
        dao: ScheduledSmsDao,
        eventBus: SmsEventBus
    ) {
        val normalMsgId = intent.getStringExtra(EXTRA_NORMAL_MSG_ID)
        if (!normalMsgId.isNullOrBlank()) {
            val result = multipartResults.record(
                intent.getStringExtra(EXTRA_SEND_ATTEMPT) ?: normalMsgId, intent.getIntExtra(EXTRA_NORMAL_PART, 0),
                intent.getIntExtra(EXTRA_NORMAL_PART_COUNT, 1), resultCode
            ) ?: return
            handleNormalSmsSent(context, intent, normalMsgId, result, eventBus)
            val batch = intent.getStringExtra(EXTRA_FEEDBACK_BATCH_ID)?.let { id ->
                SmsFeedbackBatch(id, intent.getIntExtra(EXTRA_FEEDBACK_BATCH_INDEX, 0),
                    intent.getIntExtra(EXTRA_FEEDBACK_BATCH_SIZE, 1))
            }
            playSendResult(context, batch, result)
            return
        }

        val id = intent.getStringExtra(EXTRA_SCHEDULED_ID) ?: return
        val attempt = intent.getIntExtra(EXTRA_ATTEMPT, 1)
        val entity = dao.getById(id) ?: return

        val revision = intent.getLongExtra(EXTRA_SCHEDULE_REVISION, entity.updatedAt)
        if (entity.status != ScheduledMessageStatus.SENDING.id ||
            entity.attemptCount != attempt || entity.updatedAt != revision) return
        val key = "$id:$revision"
        val outcome = multipartResults.collect(key, intent.getIntExtra(EXTRA_NORMAL_PART, 0),
            intent.getIntExtra(EXTRA_NORMAL_PART_COUNT, 1), resultCode, waitForAll = true) ?: return

        val contactName = entity.recipientName ?: getContactName(context, entity.recipientAddress) ?: entity.recipientAddress

        if (outcome.resultCode == Activity.RESULT_OK) {
            val now = System.currentTimeMillis()
            ScheduledSmsManager.cancelAlarm(context, id)
            val delivered = earlyScheduledDelivery.remove(key) == true

            val successNote = "Sent successfully on attempt $attempt of $MAX_ATTEMPTS"
            val resolvedSubId = resolveSubIdForSlot(context, entity.simSlot, entity.subId)
            var insertedId = "msg_$now"
            var threadId = entity.conversationId

            try {
                val values = ContentValues().apply {
                    put("address", entity.recipientAddress)
                    put("body", intent.getStringExtra(EXTRA_NORMAL_BODY) ?: entity.messageBody)
                    put("date", now)
                    put("read", 1)
                    put("type", 2) // MESSAGE_TYPE_SENT
                    put("status", if (delivered) Telephony.Sms.STATUS_COMPLETE else Telephony.Sms.STATUS_NONE)
                    if (resolvedSubId > 0) put("sub_id", resolvedSubId)
                }
                val uri = context.contentResolver.insert(Uri.parse("content://sms/sent"), values)
                if (uri != null) {
                    uri.lastPathSegment?.let { insertedId = "msg_$it" }
                    context.contentResolver.query(uri, arrayOf("thread_id"), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            threadId = cursor.getString(0) ?: threadId
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to insert into content://sms/sent", e)
            }

            if (threadId.isEmpty()) {
                threadId = try {
                    Telephony.Threads.getOrCreateThreadId(context, entity.recipientAddress).toString()
                } catch (_: Exception) {
                    entity.recipientAddress
                }
            }

            val updatedEntity = entity.copy(
                conversationId = threadId,
                status = if (delivered) ScheduledMessageStatus.DELIVERED.id else ScheduledMessageStatus.SENT.id,
                attemptCount = attempt,
                nextRetryTime = 0L,
                sentTime = now,
                lastError = successNote,
                deliveredTime = if (delivered) now else 0L
            )
            dao.upsert(updatedEntity)

            if (!SmsForegroundState.isAppInForeground) {
                showSuccessNotification(context, id, threadId, entity.recipientAddress, contactName)
            }

            eventBus.tryEmit(SmsEvent.ScheduledMessageSent(updatedEntity.toDomain(), insertedId))
        } else {
            earlyScheduledDelivery.remove(key)
            val errorReason = mapCarrierError(outcome.resultCode)
            Log.w(TAG, "Attempt $attempt failed for message $id: $errorReason")
            handleSendFailure(context, entity, attempt, errorReason, dao, eventBus, retry = !outcome.anySent)
        }
    }

    private suspend fun handleSendFailure(
        context: Context,
        entity: ScheduledSmsEntity,
        attempt: Int,
        errorReason: String,
        dao: ScheduledSmsDao,
        eventBus: SmsEventBus,
        retry: Boolean = true
    ) {
        val contactName = entity.recipientName ?: getContactName(context, entity.recipientAddress) ?: entity.recipientAddress
        val now = System.currentTimeMillis()

        if (retry && attempt < MAX_ATTEMPTS) {
            val nextRetry = now + RETRY_INTERVAL_MILLIS
            val retryNote = "Attempt $attempt of $MAX_ATTEMPTS failed ($errorReason). Retrying in 10 minutes."

            val retryingEntity = entity.copy(
                status = ScheduledMessageStatus.SCHEDULED.id,
                attemptCount = attempt,
                nextRetryTime = nextRetry,
                lastError = retryNote,
                updatedAt = now
            )
            dao.upsert(retryingEntity)

            val domain = retryingEntity.toDomain()
            ScheduledSmsManager.scheduleAlarm(context, domain)
            eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(domain))
        } else {
            val finalNote = if (retry) "Could not be sent after $attempt attempts: $errorReason"
                else "Some parts could not be sent: $errorReason"
            val failedEntity = entity.copy(
                status = ScheduledMessageStatus.FAILED.id,
                attemptCount = attempt,
                nextRetryTime = 0L,
                lastError = finalNote,
                updatedAt = now
            )
            dao.upsert(failedEntity)
            ScheduledSmsManager.cancelAlarm(context, entity.id)

            showFailureNotification(
                context,
                entity.id,
                entity.conversationId,
                entity.recipientAddress,
                contactName,
                finalNote
            )
            eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(failedEntity.toDomain()))
        }
    }

    private suspend fun handleSmsDelivered(
        context: Context,
        intent: Intent,
        resultCode: Int,
        dao: ScheduledSmsDao,
        eventBus: SmsEventBus
    ) {
        val format = intent.getStringExtra("format")
        val reportResult = if (resultCode != Activity.RESULT_OK) resultCode else {
            val pdu = intent.getByteArrayExtra("pdu") ?: return
            if (format != "3gpp" && format != "3gpp2") return
            val report = SmsMessage.createFromPdu(pdu, format) ?: return
            if (!report.isStatusReportMessage) return
            val status = report.status
            val cdma = format == "3gpp2"
            if ((!cdma && status in 0x20..0x3f) || (cdma && (status ushr 24) and 3 == 2)) return
            if (status == if (cdma) 2 shl 16 else 0) Activity.RESULT_OK else SmsManager.RESULT_ERROR_GENERIC_FAILURE
        }
        val part = intent.getIntExtra(EXTRA_NORMAL_PART, 0)
        val count = intent.getIntExtra(EXTRA_NORMAL_PART_COUNT, 1)
        // Android's CDMA dispatcher requests a delivery acknowledgement only for the last segment.
        if (format == "3gpp2" && part != count - 1) return
        val reportPart = if (format == "3gpp2") 0 else part
        val reportCount = if (format == "3gpp2") 1 else count
        val normalMsgId = intent.getStringExtra(EXTRA_NORMAL_MSG_ID)
        if (!normalMsgId.isNullOrBlank()) {
            val result = deliveryResults.record(intent.getStringExtra(EXTRA_SEND_ATTEMPT) ?: normalMsgId, reportPart, reportCount, reportResult) ?: return
            handleNormalSmsDelivered(context, intent, normalMsgId, result, eventBus)
            return
        }

        val id = intent.getStringExtra(EXTRA_SCHEDULED_ID) ?: return
        val entity = dao.getById(id) ?: return
        val revision = intent.getLongExtra(EXTRA_SCHEDULE_REVISION, entity.updatedAt)
        if (entity.updatedAt != revision || entity.status !in
            setOf(ScheduledMessageStatus.SENDING.id, ScheduledMessageStatus.SENT.id)) return
        val key = "$id:$revision"
        val result = deliveryResults.record(key, reportPart, reportCount, reportResult) ?: return
        if (result == Activity.RESULT_OK) {
            if (entity.status == ScheduledMessageStatus.SENDING.id) {
                earlyScheduledDelivery.put(key, true)
                return
            }
            val now = System.currentTimeMillis()
            val deliveredEntity = entity.copy(
                status = ScheduledMessageStatus.DELIVERED.id,
                deliveredTime = now,
                updatedAt = now
            )
            dao.upsert(deliveredEntity)
            eventBus.tryEmit(SmsEvent.ScheduledMessageDelivered(id, ScheduledMessageStatus.DELIVERED.id))
            eventBus.tryEmit(SmsEvent.ScheduledMessageUpdated(deliveredEntity.toDomain()))
        }
    }

    private fun handleNormalSmsSent(
        context: Context,
        intent: Intent,
        msgId: String,
        resultCode: Int,
        eventBus: SmsEventBus
    ) {
        val sent = resultCode == Activity.RESULT_OK
        val values = ContentValues().apply {
            put("type", if (sent) Telephony.Sms.MESSAGE_TYPE_SENT else Telephony.Sms.MESSAGE_TYPE_FAILED)
            if (!sent) put("status", Telephony.Sms.STATUS_FAILED)
        }
        updateNormalSms(context, intent, msgId, values, "type IN (4, 6)")
        eventBus.tryEmit(SmsEvent.MessageStatusChanged(
            msgId, if (sent) MessageStatus.SENT else MessageStatus.FAILED,
            if (sent) null else mapCarrierError(resultCode)
        ))
        val earlyResult = earlySmsDelivery.remove(intent.getStringExtra(EXTRA_SEND_ATTEMPT) ?: msgId)
        if (sent && earlyResult != null) handleNormalSmsDelivered(context, intent, msgId, earlyResult, eventBus)
    }

    private fun handleNormalSmsDelivered(
        context: Context,
        intent: Intent,
        msgId: String,
        resultCode: Int,
        eventBus: SmsEventBus
    ) {
        val delivered = resultCode == Activity.RESULT_OK
        val values = ContentValues().apply {
            put("status", if (delivered) Telephony.Sms.STATUS_COMPLETE else Telephony.Sms.STATUS_FAILED)
        }
        if (!updateNormalSms(context, intent, msgId, values, "type = 2")) {
            earlySmsDelivery.put(intent.getStringExtra(EXTRA_SEND_ATTEMPT) ?: msgId, resultCode)
            return
        }
        eventBus.tryEmit(SmsEvent.MessageStatusChanged(
            msgId, if (delivered) MessageStatus.DELIVERED else MessageStatus.FAILED,
            if (delivered) null else "Carrier delivery report failed"
        ))
    }

    private fun updateNormalSms(
        context: Context,
        intent: Intent,
        msgId: String,
        values: ContentValues,
        expectedType: String
    ): Boolean {
        val explicitId = intent.getLongExtra(EXTRA_SMS_ROW_ID, -1L)
        val rowId = explicitId.takeIf { it > 0 }
            ?: msgId.removePrefix("msg_").toLongOrNull()?.takeIf { it > 0 } ?: return false
        val row = ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI, rowId)
        return try {
            val updated = if (explicitId > 0) {
                context.contentResolver.update(row, values, expectedType, null)
            } else {
                // Accept callbacks created by the previous version while an update was in flight.
                val destination = intent.getStringExtra(EXTRA_NORMAL_DEST) ?: return false
                val body = intent.getStringExtra(EXTRA_NORMAL_BODY) ?: return false
                context.contentResolver.update(row, values, "$expectedType AND address = ? AND body = ?",
                    arrayOf(destination, body))
            }
            updated > 0
        } catch (_: Exception) {
            Log.w(TAG, "Could not persist SMS callback")
            false
        }
    }
    private fun mapCarrierError(resultCode: Int): String = when (resultCode) {
        SmsManager.RESULT_ERROR_NO_SERVICE -> "No mobile service available"
        SmsManager.RESULT_ERROR_RADIO_OFF -> "Radio/Airplane mode is on"
        SmsManager.RESULT_ERROR_NULL_PDU -> "Null PDU"
        SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Generic carrier transmission failure"
        else -> "Carrier error (code $resultCode)"
    }

    private fun resolveSmsManager(context: Context, simSlot: Int, subId: Int): SmsManager {
        val resolvedSubId = resolveSubIdForSlot(context, simSlot, subId)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && resolvedSubId > 0) {
            context.getSystemService(SmsManager::class.java).createForSubscriptionId(resolvedSubId)
        } else if (resolvedSubId > 0) {
            @Suppress("DEPRECATION")
            SmsManager.getSmsManagerForSubscriptionId(resolvedSubId)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
    }

    private fun resolveSubIdForSlot(context: Context, simSlot: Int, fallbackSubId: Int): Int {
        var subId = fallbackSubId
        if (subId <= 0) {
            subId = SubscriptionManager.getDefaultSmsSubscriptionId()
        }
        val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        if (subManager != null) {
            try {
                val activeSubs = subManager.activeSubscriptionInfoList
                if (!activeSubs.isNullOrEmpty()) {
                    val targetSlot = if (simSlot > 1) 1 else 0
                    for (sub in activeSubs) {
                        if (sub.simSlotIndex == targetSlot) {
                            subId = sub.subscriptionId
                            break
                        }
                    }
                }
            } catch (_: SecurityException) {
            }
        }
        return subId
    }

    private fun showSuccessNotification(
        context: Context,
        scheduledId: String,
        threadId: String,
        address: String,
        contactName: String
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        NotificationHelper.createNotificationChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("threadId", threadId)
            putExtra("address", address)
            putExtra("openScheduled", true)
            putExtra("scheduledId", scheduledId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            scheduledId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val redact = context.flowPrivacy().state.value.redactNotification(threadId, address)
        val resources = context.notificationResources()
        val displayName = BidiFormatter.getInstance(resources.configuration.locales[0]).unicodeWrap(contactName)
        val body = if (redact) resources.getString(R.string.notification_delivery_private)
            else resources.getString(R.string.notification_scheduled_sent_details, displayName)
        val notification = NotificationCompat.Builder(context, NotificationHelper.SCHEDULED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF10B981.toInt())
            .setContentTitle(resources.getString(R.string.notification_scheduled_sent))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(scheduledId.hashCode(), notification)
    }

    private fun showFailureNotification(
        context: Context,
        scheduledId: String,
        threadId: String,
        address: String,
        contactName: String,
        details: String
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        NotificationHelper.createNotificationChannels(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("threadId", threadId)
            putExtra("address", address)
            putExtra("openScheduled", true)
            putExtra("scheduledId", scheduledId)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            scheduledId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val redact = context.flowPrivacy().state.value.redactNotification(threadId, address)
        val resources = context.notificationResources()
        val displayName = BidiFormatter.getInstance(resources.configuration.locales[0]).unicodeWrap(contactName)
        val body = if (redact) resources.getString(R.string.notification_delivery_private)
            else resources.getString(R.string.notification_scheduled_failed_details, displayName, MAX_ATTEMPTS)
        val notification = NotificationCompat.Builder(context, NotificationHelper.SCHEDULED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF10B981.toInt())
            .setContentTitle(resources.getString(R.string.notification_scheduled_failed))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (redact) body else "$body\n$details"))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        nm.notify(scheduledId.hashCode(), notification)
    }

    private fun getContactName(context: Context, phoneNumber: String): String? {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
