package com.flowmessage.system

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.flowmessage.MainActivity
import com.flowmessage.R
import com.flowmessage.data.local.DeletedTombstoneEntity
import com.flowmessage.data.model.BlocklistNotificationOption
import com.flowmessage.data.model.ReadOutLoudOption
import com.flowmessage.data.repository.SmsEvent
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

class SmsReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = NotificationHelper.TAG

        private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        // Message history per threadId so consecutive messages display in MessagingStyle
        private val threadMessageHistory = ConcurrentHashMap<String, MutableList<Pair<Long, String>>>()

        // In-memory deduplication cache: key -> timestamp (TTL 15 seconds)
        private val recentProcessedSms = ConcurrentHashMap<String, Long>()

        private val deliveryMutex = kotlinx.coroutines.sync.Mutex()
        private val alerts = kotlinx.coroutines.sync.Mutex()

        internal fun clearAllHistory() = threadMessageHistory.clear()

        fun clearThreadHistory(threadId: String) {
            threadMessageHistory.remove(threadId)
        }

        fun showNotificationDirectly(
            context: Context,
            threadId: String,
            contactName: String,
            address: String,
            body: String,
            msgId: String,
            silent: Boolean = false,
            lockScreenPublic: Boolean = true,
            allowCode: Boolean = false
        ) {
            SmsReceiver().showNotification(
                context = context,
                threadId = threadId,
                contactName = contactName,
                address = address,
                body = body,
                msgId = msgId,
                timestamp = System.currentTimeMillis(),
                silent = silent,
                lockScreenPublic = lockScreenPublic,
                allowCode = allowCode
            )
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
        val started = SystemClock.elapsedRealtime()
        val app = context.applicationContext
        receiveAsync {
            Log.i(TAG, "SMS delivery received")
            decodeAndStore(app, intent, started)
        }
    }

    private suspend fun decodeAndStore(context: Context, intent: Intent, started: Long) {
        val decoded = try {
            Telephony.Sms.Intents.getMessagesFromIntent(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed extracting PDUs")
            return
        }
        val messages = decoded?.filterNotNull().orEmpty()
        if (decoded?.size != messages.size) return
        if (messages.isEmpty()) {
            Log.w(TAG, "No SMS messages found in intent extras")
            return
        }

        val firstMsg = messages[0]
        val originatingAddress = firstMsg.displayOriginatingAddress ?: firstMsg.originatingAddress ?: "Unknown"
        if (messages.any { it.originatingAddress != firstMsg.originatingAddress }) return
        val format = intent.getStringExtra("format")
        val replyPath = if (format == "3gpp") {
            val detector = ReplyCapabilityDetector()
            val original = firstMsg.originatingAddress
            if (detector.normalize(original) != detector.normalize(originatingAddress)) null else {
                detector.multipartReplyPath(
                    format = format,
                    complete = decoded?.size == messages.size,
                    parts = messages.map { part ->
                        part.originatingAddress to runCatching { part.isReplyPathPresent }.getOrNull()
                    }
                )
            }
        } else null
        val timestamp = System.currentTimeMillis()
        val sentAt = firstMsg.timestampMillis.takeIf { it > 0 } ?: timestamp
        val body = buildString {
            for (msg in messages) {
                append(msg.displayMessageBody ?: msg.messageBody ?: "")
            }
        }

        val subId = intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra("subscription", SubscriptionManager.INVALID_SUBSCRIPTION_ID))
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        messages.forEach { digest.update(it.pdu ?: return) }
        val dedupKey = "$subId:" + android.util.Base64.encodeToString(digest.digest(), android.util.Base64.NO_WRAP)
        processIncomingSms(context, originatingAddress, body, timestamp, sentAt, subId, replyPath, dedupKey, started)
    }

    private suspend fun processIncomingSms(
        context: Context, originatingAddress: String, body: String, timestamp: Long, sentAt: Long,
        subId: Int, replyPathPresent: Boolean?, dedupKey: String, started: Long
    ) {
        val values = ContentValues().apply {
            put("address", originatingAddress)
            put("body", body)
            put("date", timestamp)
            put("date_sent", sentAt)
            put("read", 0)
            put("seen", 0)
            put("type", Telephony.Sms.MESSAGE_TYPE_INBOX)
            if (subId >= 0) put("sub_id", subId)
        }
        if (!NotificationHelper.isDefaultSmsApp(context)) return
        val resolver = context.contentResolver
        // Never queue persistence behind contact lookup, shortcut publication or TTS.
        val uri = deliveryMutex.withLock {
            recentProcessedSms.entries.removeIf { started - it.value > 15_000L }
            if (recentProcessedSms.containsKey(dedupKey)) {
                Log.i(TAG, "SMS duplicate suppressed")
                return
            }
            checkNotNull(resolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)).also {
                recentProcessedSms[dedupKey] = SystemClock.elapsedRealtime()
            }
        }
        val persisted = SystemClock.elapsedRealtime()
        Log.i(TAG, "SMS persisted elapsedMs=${persisted - started}")
        val insertedMsgId = checkNotNull(uri.lastPathSegment)
        val threadId = runCatching {
            resolver.query(uri, arrayOf("thread_id"), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?:
            Telephony.Threads.getOrCreateThreadId(context, originatingAddress).toString()

        val entryPoint = EntryPointAccessors.fromApplication(context, SystemEntryPoint::class.java)
        val privacy = context.flowPrivacy()
        val settings = entryPoint.settingsDataStore().getSettings()
        val threadMetadataDao = entryPoint.threadMetadataDao()
        val threadMeta = threadMetadataDao.getByThreadId(threadId)
        Log.i(TAG, "SMS provider and policy lookupMs=${SystemClock.elapsedRealtime() - persisted}")
        val blockEval = BlocklistEvaluator.evaluateSmsBlockStatus(
            senderOrNumber = originatingAddress,
            blockedEntries = settings.blockedEntries,
            exceptionEntries = settings.exceptionEntries,
            region = BlockAddress.region(context)
        )
        val simSlot = resolveSimSlot(context, subId)
        val eventBus = entryPoint.smsEventBus()
        val timeFmt = if (settings.use24HourTime) "HH:mm" else "h:mm a"
        val formattedTime = SimpleDateFormat(timeFmt, Locale.getDefault()).format(Date(timestamp))
        val eventMsgId = if (insertedMsgId.isNotEmpty()) "msg_$insertedMsgId" else "msg_$timestamp"

        val isBlocked = blockEval.isBlocked || threadMeta?.isBlocked == true
        entryPoint.spamProtection().inspect(
            eventMsgId, timestamp, threadId, originatingAddress, body, settings,
            isBlocked, blockEval.matchedException != null
        )
        val detection = OtpExtractor.detectOtp(body)
        val isMuted = threadMeta?.isMuted == true ||
            NotificationActionReceiver.isContactMuted(context, originatingAddress, threadId)
        val viewing = SmsForegroundState.isAppInForeground &&
            SmsForegroundState.activeConversationId in listOf(threadId, originatingAddress)
        val alert = !isMuted && !viewing &&
            (!isBlocked || settings.blocklistNotifications != BlocklistNotificationOption.NONE)
        val contactName = if (alert) getContactName(context, originatingAddress) ?: originatingAddress else originatingAddress
        if (alert && NotificationHelper.isDefaultSmsApp(context)) {
            withTimeoutOrNull(250) { privacy.state.first { it.ready } }
            runCatching {
                alerts.withLock {
                    showNotification(context, threadId, contactName, originatingAddress, body,
                        insertedMsgId, timestamp,
                        isBlocked && settings.blocklistNotifications == BlocklistNotificationOption.BLOCKED_ONLY,
                        settings.lockScreenNotifications, subId, detection,
                        detection.otpCode != null &&
                            !isBlocked && !entryPoint.spamProtection().warns(eventMsgId, timestamp))
                }
            }.onFailure { Log.w(TAG, "SMS post failed: ${it.javaClass.simpleName}") }
            Log.i(TAG, "SMS notification stage elapsedMs=${SystemClock.elapsedRealtime() - persisted}")
        } else Log.i(TAG, "SMS suppressed by conversation policy or role")

        runCatching {
            entryPoint.deletedTombstoneDao().deleteByTarget(threadId, DeletedTombstoneEntity.TYPE_CONVERSATION)
            if (threadMeta?.isArchived == true) {
                threadMetadataDao.upsert(threadMeta.copy(isArchived = false, updatedAt = System.currentTimeMillis()))
            }
        }
        if (replyPathPresent != null) runCatching {
            entryPoint.replyCapabilityStore().record(
                eventMsgId, threadId, originatingAddress, timestamp, body, replyPathPresent
            )
        }
        eventBus.tryEmit(
            SmsEvent.IncomingSms(
                id = eventMsgId,
                address = originatingAddress,
                body = body,
                threadId = threadId,
                dateTimestamp = timestamp,
                timestamp = formattedTime,
                simSlot = simSlot
            )
        )

        if (alert && !isBlocked && settings.readOutLoud != ReadOutLoudOption.OFF &&
            privacy.state.value.allowNotificationAction(threadId, originatingAddress)) {
            val ttsController = entryPoint.ttsController()
            val shouldSpeak = when (settings.readOutLoud) {
                ReadOutLoudOption.ALWAYS -> true
                ReadOutLoudOption.HEADPHONES -> ttsController.isHeadphonesConnected()
                ReadOutLoudOption.OFF -> false
            }
            if (shouldSpeak && !detection.isOtp) {
                receiverScope.launch(Dispatchers.Main) {
                    runCatching {
                        ttsController.speak(
                            text = context.notificationResources().getString(R.string.incoming_speech, contactName, body),
                            incomingBody = body,
                            headphonesOnly = settings.readOutLoud == ReadOutLoudOption.HEADPHONES,
                            rate = settings.ttsRate
                        )
                    }
                }
            }
        }
    }

    private fun showNotification(
        context: Context,
        threadId: String,
        contactName: String,
        address: String,
        body: String,
        msgId: String,
        timestamp: Long,
        silent: Boolean,
        lockScreenPublic: Boolean,
        subId: Int = -1,
        detection: OtpDetectionResult = OtpExtractor.detectOtp(body),
        allowCode: Boolean = false
    ) {
        val buildStart = SystemClock.elapsedRealtime()
        val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
        val channelId = NotificationHelper.postingChannel(context, notificationManager, silent) ?: run {
            Log.i(TAG, "SMS notification suppressed by system settings")
            return
        }
        val protection = context.flowPrivacy().state.value
        if (protection.redactNotification(threadId, address)) {
            NotificationHelper.postProtectedConversationNotification(context, threadId, channelId, lockScreenPublic)
            return
        }
        val isOtp = detection.isOtp
        val preview = if (isOtp) context.notificationResources().getString(R.string.home_otp_verification) else body
        val allowActions = protection.allowNotificationAction(threadId, address)
        val convoTag = "conversation_$threadId"
        val convoNotifId = NotificationHelper.BASE_NOTIFICATION_ID + (abs(threadId.hashCode()) % 10000)

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("flowmessage://chat/$threadId")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("threadId", threadId)
            putExtra("address", address)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            convoNotifId,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val messages = threadMessageHistory.getOrPut(threadId) { Collections.synchronizedList(mutableListOf()) }
        val history = synchronized(messages) {
            messages.add(timestamp to preview)
            messages.sortBy { it.first }
            while (messages.size > 7) messages.removeAt(0)
            messages.toList()
        }

        val resources = context.notificationResources()
        val userPerson = Person.Builder()
            .setName(resources.getString(R.string.notification_you))
            .setKey("current_user")
            .build()

        val senderPerson = Person.Builder()
            .setName(contactName)
            .setKey(address)
            .build()

        val messagingStyle = NotificationCompat.MessagingStyle(userPerson)
            .setConversationTitle(contactName)
            .setGroupConversation(false)

        for (item in history) {
            messagingStyle.addMessage(
                NotificationCompat.MessagingStyle.Message(
                    item.second,
                    item.first,
                    senderPerson
                )
            )
        }

        // Action 1: Mark as Read
        val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            data = Uri.parse("flowmessage://action/$threadId")
            action = NotificationActionReceiver.ACTION_MARK_AS_READ
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
            putExtra(NotificationActionReceiver.EXTRA_MSG_ID, msgId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, convoNotifId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, convoTag)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            convoNotifId * 31 + 1,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action 2: Smart Copy (OTP / Link / Phone / Text)
        val (copyTarget, copyValue) = if (isOtp) OtpExtractor.CopyTarget.CODE to ""
            else OtpExtractor.extractCopyableEntity(body, detection)
        val copyActionLabel = when (copyTarget) {
            OtpExtractor.CopyTarget.CODE -> resources.getString(R.string.chat_copy_code)
            OtpExtractor.CopyTarget.NUMBER -> resources.getString(R.string.notification_copy_number)
            OtpExtractor.CopyTarget.LINK -> resources.getString(R.string.notification_copy_link)
            OtpExtractor.CopyTarget.TEXT -> resources.getString(R.string.notification_copy_text)
        }
        val copyIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            data = Uri.parse(if (isOtp) "flowmessage://otp/$threadId/$msgId/$timestamp" else "flowmessage://action/$threadId")
            action = if (isOtp) OtpNotification.ACTION else NotificationActionReceiver.ACTION_COPY
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
            if (isOtp) {
                putExtra(NotificationActionReceiver.EXTRA_MSG_ID, msgId)
                putExtra(OtpNotification.TIME, timestamp)
            } else if (allowActions) {
                putExtra(NotificationActionReceiver.EXTRA_COPY_TEXT, copyValue)
                putExtra(NotificationActionReceiver.EXTRA_COPY_LABEL, copyActionLabel)
            }
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, convoNotifId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, convoTag)
        }
        val copyPendingIntent = PendingIntent.getBroadcast(
            context,
            convoNotifId * 31 + 2,
            copyIntent,
            PendingIntent.FLAG_IMMUTABLE or if (isOtp) PendingIntent.FLAG_ONE_SHOT else PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Action 3: Delete
        val deleteIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            data = Uri.parse("flowmessage://action/$threadId")
            action = NotificationActionReceiver.ACTION_DELETE
            putExtra(NotificationActionReceiver.EXTRA_MSG_ID, msgId)
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, convoNotifId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, convoTag)
        }
        val deletePendingIntent = PendingIntent.getBroadcast(
            context,
            convoNotifId * 31 + 3,
            deleteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Action 4: Mute
        val muteIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            data = Uri.parse("flowmessage://action/$threadId")
            action = NotificationActionReceiver.ACTION_MUTE
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
            putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address)
            putExtra(NotificationActionReceiver.EXTRA_CONTACT_NAME, contactName)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, convoNotifId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, convoTag)
        }
        val mutePendingIntent = PendingIntent.getBroadcast(
            context,
            convoNotifId * 31 + 4,
            muteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canReply = !silent && !isOtp && allowActions &&
            ReplyCapabilityDetector().normalize(address)?.kind == SmsSenderKind.PHONE_NUMBER
        val personal = canReply && contactName != address

        val notificationBuilder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF10B981.toInt())
            .setContentTitle(contactName)
            .setContentText(preview)
            .setAllowSystemGeneratedContextualActions(!isOtp)
            .addExtras(android.os.Bundle().apply {
                if (isOtp) putString(OtpNotification.MESSAGE, msgId)
            })
            .setStyle(messagingStyle)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setVisibility(if (lockScreenPublic) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_SECRET)
            .setPublicVersion(NotificationHelper.publicVersion(context, channelId))
            .setWhen(history.last().first)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setGroup(NotificationHelper.GROUP_KEY)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setOnlyAlertOnce(silent)

        if (silent) notificationBuilder.setSilent(true)
        if (personal) {
            NotificationHelper.attachShortcut(context, notificationBuilder, threadId)
        }
        if (canReply) {
            val reply = Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_REPLY
                data = Uri.parse("flowmessage://reply/$threadId")
                putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
                putExtra(NotificationActionReceiver.EXTRA_ADDRESS, address)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, convoNotifId)
                putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, convoTag)
                putExtra("subscription", subId)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val label = resources.getString(R.string.reply)
            notificationBuilder.addAction(NotificationCompat.Action.Builder(0, label,
                PendingIntent.getBroadcast(context, convoNotifId, reply, flags))
                .addRemoteInput(androidx.core.app.RemoteInput.Builder("reply").setLabel(label).build())
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                .setAuthenticationRequired(true)
                .build())
        }

        if (allowActions && isOtp) {
            if (allowCode) notificationBuilder.addAction(
                NotificationCompat.Action.Builder(0, copyActionLabel, copyPendingIntent)
                    .setAuthenticationRequired(true).build()
            )
            notificationBuilder.addAction(0, resources.getString(R.string.mark_as_read), markReadPendingIntent)
            notificationBuilder.addAction(0, resources.getString(R.string.notification_mute), mutePendingIntent)
            notificationBuilder.addAction(0, resources.getString(R.string.delete), deletePendingIntent)
        } else if (allowActions) {
            notificationBuilder.addAction(0, resources.getString(R.string.mark_as_read), markReadPendingIntent)
            notificationBuilder.addAction(0, copyActionLabel, copyPendingIntent)
            notificationBuilder.addAction(0, resources.getString(R.string.notification_mute), mutePendingIntent)
            notificationBuilder.addAction(0, resources.getString(R.string.delete), deletePendingIntent)
        }

        val notification = notificationBuilder.build()
        notificationManager.notify(convoTag, convoNotifId, notification)
        Log.i(TAG, "SMS submitted buildMs=${SystemClock.elapsedRealtime() - buildStart}")

        NotificationHelper.updateGroupSummary(context, notificationManager)
    }

    private fun resolveSimSlot(context: Context, subId: Int): Int {
        if (subId <= 0) return 1
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return 1
        }
        return try {
            val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val info = subManager?.activeSubscriptionInfoList?.firstOrNull { it.subscriptionId == subId }
            if (info != null) info.simSlotIndex + 1 else 1
        } catch (_: Exception) {
            1
        }
    }

    private suspend fun getContactName(context: Context, address: String): String? {
        val query = receiverScope.async { NotificationHelper.resolveContactDisplayName(context, address) }
        return withTimeoutOrNull(120) { query.await() }
    }
}
