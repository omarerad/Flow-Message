package com.flowmessage.system

import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.flowmessage.MainActivity
import com.flowmessage.R
import com.flowmessage.data.model.ChannelImportanceLevel
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.data.model.NotificationDiagnostics
import kotlin.math.abs

internal fun Context.notificationResources() =
    AppLocales.localizedContext(this).resources

object NotificationHelper {
    internal fun attachShortcut(
        context: Context, builder: NotificationCompat.Builder, threadId: String, label: String, sender: Person, group: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT < 30 || threadId.toLongOrNull() == null) return
        runCatching {
            val shortcut = ShortcutInfoCompat.Builder(context, "chat_$threadId")
                .setShortLabel(label)
                .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(Intent(context, MainActivity::class.java)
                    .setAction(Intent.ACTION_VIEW).setData(Uri.parse("flowmessage://chat/$threadId"))
                    .apply { if (!group) putExtra("shareRecipient", sender.key) })
                .setPerson(sender)
                .setLongLived(true)
                .apply { if (!group) setCategories(setOf("com.axeon.flowmessage.SHARE_TEXT")) }
                .build()
            if (ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)) {
                builder.setShortcutId(shortcut.id)
            }
        }
    }

    internal fun postProtectedConversationNotification(
        context: Context, threadId: String, channelId: String, allowLockScreen: Boolean,
        mmsId: String? = null, update: Boolean = false
    ) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val id = BASE_NOTIFICATION_ID + (abs(threadId.hashCode()) % 10000)
        val open = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.Builder().scheme("flowmessage").authority("chat").appendPath(threadId).build()
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("threadId", threadId)
        }
        val pending = PendingIntent.getActivity(
            context, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val resources = context.notificationResources()
        val message = if (context.flowPrivacy().state.value.notificationTargetsLockedChat(threadId)) {
            resources.getString(R.string.notification_locked_conversation)
        } else {
            resources.getString(R.string.notification_open_message)
        }
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(com.flowmessage.R.drawable.ic_notification)
            .setContentTitle(resources.getString(R.string.new_message))
            .setContentText(message)
            .setVisibility(if (allowLockScreen) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_SECRET)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPublicVersion(publicVersion(context, channelId))
            .setOnlyAlertOnce(update)
            .apply {
                if (update || channelId == SILENT_CHANNEL_ID) setSilent(true)
                if (mmsId != null) extras.putString("pending_mms", mmsId)
            }
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        manager.notify("conversation_$threadId", id, notification)
        Log.i(TAG, "Protected notification submitted")
    }
    const val TAG = "FlowMessage_Notif"

    // Existing installations retain the channel selected by earlier versions, including user overrides.
    const val CHANNEL_ID = "incoming_messages_v5"
    private const val CHANNEL_PREFS_NAME = "flow_notif_channels"
    private const val KEY_ACTIVE_INCOMING_CHANNEL = "active_incoming_channel_id"
    const val DEFAULT_SETTINGS_GROUP_ID = "flowmessage_default_settings_group"
    const val SILENT_CHANNEL_ID = "incoming_messages_silent_v1"
    const val SCHEDULED_CHANNEL_ID = "flow_message_scheduled_sms"
    const val GROUP_KEY = "com.flowmessage.SMS_CONVERSATIONS"

    const val SUMMARY_NOTIFICATION_ID = 90001
    const val BASE_NOTIFICATION_ID = 10001

    // Distinct double-pulse pattern: [delay 0ms, buzz 250ms, pause 250ms, buzz 250ms]
    val DEFAULT_VIBRATION_PATTERN = longArrayOf(0, 250, 250, 250)

    fun getActiveIncomingChannelId(context: Context): String {
        val prefs = context.getSharedPreferences(CHANNEL_PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ACTIVE_INCOMING_CHANNEL, CHANNEL_ID) ?: CHANNEL_ID
    }

    private fun saveActiveIncomingChannelId(context: Context, channelId: String) {
        context.getSharedPreferences(CHANNEL_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_INCOMING_CHANNEL, channelId)
            .apply()
    }

    private val notificationAudio = AudioAttributes.Builder()
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .build()

    private fun getNotificationSoundUri(): Uri =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: Settings.System.DEFAULT_NOTIFICATION_URI

    fun createNotificationChannels(context: Context) {
        runCatching { initializeChannels(context) }
            .onFailure { Log.w(TAG, "Channel initialization failed: ${it.javaClass.simpleName}") }
    }

    private fun initializeChannels(context: Context) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: run {
                Log.e(TAG, "NotificationManager service unavailable during channel creation")
                return
            }

        val resources = context.notificationResources()

        runCatching {
            notificationManager.createNotificationChannelGroup(
                NotificationChannelGroup(DEFAULT_SETTINGS_GROUP_ID, resources.getString(R.string.notification_default_settings))
            )
        }

        val incomingId = getActiveIncomingChannelId(context)
        val createdIncoming = ensureMessageChannel(
            notificationManager, incomingId,
            resources.getString(R.string.incoming_messages),
            resources.getString(R.string.incoming_messages_description)
        )
        if (createdIncoming) saveActiveIncomingChannelId(context, incomingId)

        if (!refreshChannelText(notificationManager, SILENT_CHANNEL_ID,
                resources.getString(R.string.notification_silent_messages),
                resources.getString(R.string.notification_silent_messages_description))) {
            val silentChannel = NotificationChannel(
                SILENT_CHANNEL_ID,
                resources.getString(R.string.notification_silent_messages),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = resources.getString(R.string.notification_silent_messages_description)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
                setShowBadge(true)
            }
            notificationManager.createNotificationChannel(silentChannel)
        }

        ensureMessageChannel(
            notificationManager, SCHEDULED_CHANNEL_ID,
            resources.getString(R.string.scheduled_messages),
            resources.getString(R.string.notification_scheduled_messages_description)
        )
    }

    internal const val BACKUP_CHANNEL = "flowmessage_backup"

    internal fun ensureBackupChannel(context: Context, manager: NotificationManager) {
        val name = context.getString(R.string.automatic_backup)
        if (manager.getNotificationChannel(BACKUP_CHANNEL)?.name != name) {
            manager.createNotificationChannel(NotificationChannel(BACKUP_CHANNEL, name, NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    internal fun ensureReminderChannel(context: Context, manager: NotificationManager) {
        val resources = context.notificationResources()
        val id = ReminderNotifications.CHANNEL
        val name = resources.getString(R.string.reminders)
        val description = resources.getString(R.string.notification_reminders_description)
        if (refreshChannelText(manager, id, name, description)) return
        val incoming = manager.getNotificationChannel(getActiveIncomingChannelId(context))
        val channel = NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
            this.description = description
            setSound(if (incoming == null) getNotificationSoundUri() else incoming.sound,
                incoming?.audioAttributes ?: notificationAudio)
            if (incoming == null) vibrationPattern = DEFAULT_VIBRATION_PATTERN
            else if (incoming.shouldVibrate()) vibrationPattern = incoming.vibrationPattern
            enableVibration(incoming?.shouldVibrate() ?: true)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun refreshChannelText(
        manager: NotificationManager,
        channelId: String,
        name: String,
        description: String
    ): Boolean {
        val channel = manager.getNotificationChannel(channelId) ?: return false
        if (channel.name != name || channel.description != description) {
            channel.name = name
            channel.description = description
            manager.createNotificationChannel(channel)
        }
        return true
    }

    // Share first-install defaults only. Android owns each channel's settings after creation.
    private fun ensureMessageChannel(
        manager: NotificationManager, id: String, name: String, description: String
    ): Boolean {
        if (refreshChannelText(manager, id, name, description)) return false

        val channel = NotificationChannel(
            id,
            name,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            this.description = description
            group = DEFAULT_SETTINGS_GROUP_ID
            enableLights(true)
            lightColor = 0xFF10B981.toInt()
            enableVibration(true)
            vibrationPattern = DEFAULT_VIBRATION_PATTERN
            setShowBadge(true)
            setSound(getNotificationSoundUri(), notificationAudio)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            setBypassDnd(false)
        }

        manager.createNotificationChannel(channel)
        return true
    }

    fun hasPostPermission(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun isGroupBlocked(manager: NotificationManager, channel: NotificationChannel): Boolean? {
        if (Build.VERSION.SDK_INT < 28 || channel.group == null) return null
        return runCatching { manager.getNotificationChannelGroup(channel.group)?.isBlocked }.getOrNull()
    }

    internal fun postingChannel(context: Context, manager: NotificationManager, silent: Boolean): String? {
        if (!hasPostPermission(context) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return null
        val id = if (silent) SILENT_CHANNEL_ID else getActiveIncomingChannelId(context)
        val channel = manager.getNotificationChannel(id) ?: run {
            createNotificationChannels(context)
            manager.getNotificationChannel(id)
        } ?: return null
        return id.takeIf { channel.importance != NotificationManager.IMPORTANCE_NONE && isGroupBlocked(manager, channel) != true }
    }

    fun postTest(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        val id = postingChannel(context, manager, false) ?: return false
        val resources = context.notificationResources()
        manager.notify("notification_test", 0, NotificationCompat.Builder(context, id)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(resources.getString(R.string.sound_test_sms))
            .setContentText(resources.getString(R.string.notification_test_explanation))
            .setAutoCancel(true)
            .setTimeoutAfter(30000)
            .build())
        return true
    }

    internal fun clearConversations(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.activeNotifications.filter { it.tag?.startsWith("conversation_") == true }.forEach {
            manager.cancel(it.tag, it.id)
        }
        manager.cancel(SUMMARY_NOTIFICATION_ID)
        clearConversationShortcuts(context)
        SmsReceiver.clearAllHistory()
    }

    internal fun clearConversationShortcuts(context: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            val ids = ShortcutManagerCompat.getShortcuts(context,
                ShortcutManagerCompat.FLAG_MATCH_DYNAMIC or ShortcutManagerCompat.FLAG_MATCH_CACHED)
                .map { it.id }.filter { it.startsWith("chat_") }
            if (ids.isNotEmpty()) ShortcutManagerCompat.removeLongLivedShortcuts(context, ids)
        }
    }

    internal fun publicVersion(context: Context, channel: String): Notification =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.notificationResources().getString(R.string.new_message))
            .build()

    fun updateGroupSummary(context: Context, notificationManager: NotificationManager) {
        try {
            val activeNotifications: Array<StatusBarNotification> =
                notificationManager.activeNotifications ?: emptyArray()
            val activeChildren = activeNotifications.filter {
                it.id != SUMMARY_NOTIFICATION_ID && it.notification.group == GROUP_KEY
            }

            if (activeChildren.size >= 2) {
                val summaryIntent = Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_MAIN
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val summaryPendingIntent = PendingIntent.getActivity(
                    context,
                    SUMMARY_NOTIFICATION_ID,
                    summaryIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val resources = context.notificationResources()
                val count = activeChildren.size
                val summary = NotificationCompat.Builder(context, SILENT_CHANNEL_ID)
                    .setSmallIcon(R.drawable.hi_message02)
                    .setColor(0xFF10B981.toInt())
                    .setContentTitle(resources.getString(R.string.app_name))
                    .setContentText(resources.getQuantityString(R.plurals.new_message_count, count, count))
                    .setGroup(GROUP_KEY)
                    .setGroupSummary(true)
                    .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                    .setSilent(true)
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(true)
                    .setContentIntent(summaryPendingIntent)
                    .build()

                notificationManager.notify(SUMMARY_NOTIFICATION_ID, summary)
            } else {
                notificationManager.cancel(SUMMARY_NOTIFICATION_ID)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed updating group summary: ${e.message}")
        }
    }

    fun isDefaultSmsApp(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                    return roleManager.isRoleHeld(RoleManager.ROLE_SMS)
                }
            }
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        } catch (_: Exception) {
            false
        }
    }

    fun getNotificationDiagnostics(context: Context): NotificationDiagnostics {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val areEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val hasPostPermission = hasPostPermission(context)
        val isDefaultSms = isDefaultSmsApp(context)

        val channel = nm?.getNotificationChannel(getActiveIncomingChannelId(context))
        val importance = channel?.importance ?: -1
        val importanceLevel = when (importance) {
            NotificationManager.IMPORTANCE_HIGH, NotificationManager.IMPORTANCE_MAX -> ChannelImportanceLevel.HIGH
            NotificationManager.IMPORTANCE_DEFAULT -> ChannelImportanceLevel.DEFAULT
            NotificationManager.IMPORTANCE_LOW -> ChannelImportanceLevel.LOW
            NotificationManager.IMPORTANCE_MIN -> ChannelImportanceLevel.MIN
            NotificationManager.IMPORTANCE_NONE -> ChannelImportanceLevel.NONE
            else -> ChannelImportanceLevel.UNKNOWN
        }
        val soundUri = channel?.sound?.toString()
        val vibrationEnabled = channel?.shouldVibrate() == true
        val headsUpEligible = areEnabled && hasPostPermission && importance >= NotificationManager.IMPORTANCE_HIGH &&
            (soundUri != null || vibrationEnabled)

        val names = listOf(Build.MANUFACTURER, Build.BRAND).map { it.lowercase() }
        val groupBlocked = if (nm != null && channel != null) isGroupBlocked(nm, channel) else null
        return NotificationDiagnostics(
            areNotificationsEnabled = areEnabled,
            hasPostNotificationPermission = hasPostPermission,
            isDefaultSms = isDefaultSms,
            channelId = getActiveIncomingChannelId(context),
            channelExists = channel != null,
            channelImportance = importance,
            channelImportanceLevel = importanceLevel,
            channelSoundUri = soundUri,
            channelSoundConfigured = soundUri != null,
            channelVibration = vibrationEnabled,
            channelVibrationPattern = channel?.vibrationPattern?.joinToString(","),
            headsUpEligible = headsUpEligible && groupBlocked != true,
            isXiaomi = names.any { it in setOf("xiaomi", "redmi", "poco") },
            isOppoFamily = names.any { it in setOf("oppo", "oneplus", "realme") },
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            badge = channel?.canShowBadge(),
            lockscreenVisibility = channel?.lockscreenVisibility,
            groupBlocked = groupBlocked,
            userSetImportance = if (Build.VERSION.SDK_INT >= 29) channel?.hasUserSetImportance() else null,
            userSetSound = if (Build.VERSION.SDK_INT >= 30) channel?.hasUserSetSound() else null,
            batteryExempt = runCatching {
                context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName)
            }.getOrNull(),
            backgroundRestricted = if (Build.VERSION.SDK_INT >= 28) runCatching {
                context.getSystemService(android.app.ActivityManager::class.java)?.isBackgroundRestricted
            }.getOrNull() else null,
            interruptionFilter = runCatching { nm?.currentInterruptionFilter }.getOrNull(),
            ringerMode = runCatching { context.getSystemService(android.media.AudioManager::class.java)?.ringerMode }.getOrNull()
        )
    }

    internal fun updateFailedMms(context: Context, mmsId: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val pending = manager.activeNotifications.firstOrNull {
            it.notification.extras.getString("pending_mms") == mmsId
        } ?: return
        val previous = pending.notification
        val failed = NotificationCompat.Builder(context, previous.channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.notificationResources().getString(R.string.notification_mms_failed))
            .setContentIntent(previous.contentIntent)
            .setVisibility(previous.visibility)
            .setPublicVersion(publicVersion(context, previous.channelId))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .apply { extras.putString("pending_mms", mmsId) }
            .build()
        manager.notify(pending.tag, pending.id, failed)
    }

    fun showIncomingMmsNotification(
        context: Context,
        threadId: String,
        senderAddress: String,
        mmsId: String,
        text: String,
        subject: String?,
        attachments: List<MmsAttachment>,
        retrievalStatus: MmsRetrievalStatus,
        timestamp: Long,
        silent: Boolean,
        lockScreenPublic: Boolean,
        group: Boolean = false
    ) {
        val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
        val channelId = postingChannel(context, notificationManager, silent) ?: return
        val update = retrievalStatus == MmsRetrievalStatus.SUCCESS || retrievalStatus == MmsRetrievalStatus.FAILED
        if (update) {
            val pending = notificationManager.activeNotifications.firstOrNull {
                it.notification.extras.getString("pending_mms") == mmsId
            } ?: return // dismissed, read, muted at arrival, or superseded by another message
            if (pending.tag != "conversation_$threadId") {
                notificationManager.cancel(pending.tag, pending.id)
                if (notificationManager.activeNotifications.any { it.tag == "conversation_$threadId" }) return
            }
        }
        if (context.flowPrivacy().state.value.redactNotification(threadId, senderAddress)) {
            postProtectedConversationNotification(context, threadId, channelId, lockScreenPublic, mmsId, update)
            return
        }
        val contactName = resolveContactDisplayName(context, senderAddress) ?: senderAddress
        val firstAttachment = attachments.firstOrNull()
        val resources = context.notificationResources()
        val summaryLine = when {
            retrievalStatus == MmsRetrievalStatus.DOWNLOADING -> resources.getString(R.string.notification_mms_new)
            retrievalStatus == MmsRetrievalStatus.PENDING -> resources.getString(R.string.notification_mms_pending)
            retrievalStatus == MmsRetrievalStatus.FAILED -> resources.getString(R.string.notification_mms_failed)
            text.isNotBlank() && firstAttachment != null -> {
                val prefix = when {
                    firstAttachment.mimeType.startsWith("image/") -> "📷 "
                    firstAttachment.mimeType.startsWith("video/") -> "🎬 "
                    firstAttachment.mimeType.startsWith("audio/") -> "🎵 "
                    else -> "📎 "
                }
                "$prefix$text"
            }
            text.isNotBlank() -> text
            !subject.isNullOrBlank() -> subject
            firstAttachment?.mimeType?.startsWith("image/") == true -> "📷 Photo"
            firstAttachment?.mimeType?.startsWith("video/") == true -> "🎬 Video"
            firstAttachment?.mimeType?.startsWith("audio/") == true -> "🎵 Audio"
            firstAttachment != null -> "📎 ${firstAttachment.fileName ?: "Attachment"}"
            else -> resources.getString(R.string.notification_mms_new)
        }

        val convoTag = "conversation_$threadId"
        val convoNotifId = BASE_NOTIFICATION_ID + (abs(threadId.hashCode()) % 10000)

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("flowmessage://chat/$threadId")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("threadId", threadId)
            putExtra("address", senderAddress)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            convoNotifId,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markReadIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            data = Uri.parse("flowmessage://action/$threadId")
            action = NotificationActionReceiver.ACTION_MARK_AS_READ
            putExtra(NotificationActionReceiver.EXTRA_THREAD_ID, threadId)
            putExtra(NotificationActionReceiver.EXTRA_MSG_ID, "mms_$mmsId")
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, convoNotifId)
            putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_TAG, convoTag)
        }
        val markReadPendingIntent = PendingIntent.getBroadcast(
            context,
            convoNotifId * 31 + 1,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deleteIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            data = Uri.parse("flowmessage://action/$threadId")
            action = NotificationActionReceiver.ACTION_DELETE
            putExtra(NotificationActionReceiver.EXTRA_MSG_ID, "mms_$mmsId")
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

        val sender = Person.Builder().setName(contactName).setKey(senderAddress).build()
        val self = Person.Builder().setName(resources.getString(R.string.notification_you)).setKey("self").build()
        val style = NotificationCompat.MessagingStyle(self).setGroupConversation(group)
            .addMessage(summaryLine, timestamp, sender)
        if (group) style.conversationTitle = resources.getString(R.string.notification_mms_new)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.hi_message02)
            .setColor(0xFF10B981.toInt())
            .setContentTitle(contactName)
            .setContentText(summaryLine)
            .setWhen(timestamp)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(if (silent) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setVisibility(if (lockScreenPublic) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_SECRET)
            .setPublicVersion(publicVersion(context, channelId))
            .setShowWhen(true)
            .setStyle(style)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setGroup(GROUP_KEY)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setOnlyAlertOnce(update || silent)
        builder.extras.putString("pending_mms", mmsId)
        if (context.flowPrivacy().state.value.allowNotificationAction(threadId, senderAddress)) {
            builder.addAction(0, resources.getString(R.string.mark_as_read), markReadPendingIntent)
            builder.addAction(0, resources.getString(R.string.delete), deletePendingIntent)
        }

        if (silent || update) builder.setSilent(true)
        if (retrievalStatus == MmsRetrievalStatus.SUCCESS) {
            val image = attachments.firstOrNull { it.mimeType.startsWith("image/") }
            image?.uri?.let { decodeNotificationBitmap(context, Uri.parse(it)) }?.let { builder.setLargeIcon(it) }
            if (!silent && contactName != senderAddress &&
                ReplyCapabilityDetector().normalize(senderAddress)?.kind == SmsSenderKind.PHONE_NUMBER &&
                context.flowPrivacy().state.value.allowNotificationAction(threadId, senderAddress)) {
                attachShortcut(context, builder, threadId, if (group) resources.getString(R.string.notification_mms_new) else contactName, sender, group)
            }
        }

        val notification = builder.build()
        notificationManager.notify(convoTag, convoNotifId, notification)
        updateGroupSummary(context, notificationManager)
    }

    private fun decodeNotificationBitmap(context: Context, uri: Uri): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            openStream(context, uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

    private fun openStream(context: Context, uri: Uri) =
        if (uri.scheme == "file") {
            java.io.File(uri.path.orEmpty()).takeIf { it.exists() }?.inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        }

    internal fun resolveContactDisplayName(context: Context, phoneNumber: String): String? {
        if (phoneNumber.isBlank()) return null
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(phoneNumber))
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() }?.trim() else null
            }
        }.getOrNull()
    }
}
