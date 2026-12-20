package com.flowmessage.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.flowmessage.data.local.DeletedTombstoneEntity
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.BlocklistNotificationOption
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.data.repository.SmsEvent
import dagger.hilt.android.EntryPointAccessors

class MmsReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "MmsReceiver"
        private const val MIME_MMS = "application/vnd.wap.mms-message"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val type = intent.type?.lowercase()
        if (action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) {
            Log.d(TAG, "Ignoring non-WAP_PUSH_DELIVER action")
            return
        }
        if (type != MIME_MMS) {
            Log.d(TAG, "Ignoring non-MMS WAP push type")
            return
        }

        val pduData = intent.getByteArrayExtra("data")
        if (pduData == null || pduData.isEmpty()) {
            Log.w(TAG, "WAP_PUSH_DELIVER missing MMS notification PDU data")
            return
        }

        val subId = intent.getIntExtra(
            SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX,
            intent.getIntExtra("subscription", SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        )
        val appContext = context.applicationContext
        receiveAsync {
            if (NotificationHelper.isDefaultSmsApp(appContext)) handleIncomingMmsNotification(appContext, pduData, subId)
        }
    }

    internal suspend fun handleIncomingMmsNotification(
        context: Context,
        pduData: ByteArray,
        subId: Int
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(context, SystemEntryPoint::class.java)
        val codec = entryPoint.mmsPduCodec()
        val providerRepo = entryPoint.mmsProviderRepository()
        val mmsSender = entryPoint.mmsSender()
        val settingsDataStore = entryPoint.settingsDataStore()
        val eventBus = entryPoint.smsEventBus()
        val threadMetadataDao = entryPoint.threadMetadataDao()
        val deletedTombstoneDao = entryPoint.deletedTombstoneDao()

        val notification = codec.parseNotification(pduData).getOrElse { err ->
            Log.e(TAG, "Failed parsing M-Notification.ind")
            return
        }

        Log.d(TAG, "Parsed MMS notification bytes=${pduData.size} sub=$subId")
        val settings = runCatching { settingsDataStore.getSettings() }.getOrDefault(AppSettings())
        val isRoaming = isDeviceRoaming(context, subId)
        val shouldAutoRetrieve = settings.mmsAutoRetrieve && (!isRoaming || settings.mmsAutoRetrieveRoaming)

        val initialStatus = if (shouldAutoRetrieve) MmsRetrievalStatus.DOWNLOADING else MmsRetrievalStatus.PENDING
        val inserted = providerRepo.insertPendingIncomingMms(
            notification = notification,
            subId = subId,
            initialStatus = initialStatus
        ) ?: run {
            Log.e(TAG, "Could not insert pending MMS record into provider")
            return
        }

        runCatching {
            deletedTombstoneDao.deleteByTarget(inserted.threadId, DeletedTombstoneEntity.TYPE_CONVERSATION)
        }

        val senderAddress = notification.from.ifBlank { "Unknown" }

        if (inserted.duplicate) return
        eventBus.tryEmit(SmsEvent.IncomingMms(
            threadId = inserted.threadId, mmsId = inserted.mmsId,
            from = senderAddress, retrievalStatus = initialStatus
        ))

        // A failed or suppressed alert must never prevent native download.
        runCatching {
            val policy = BlocklistEvaluator.evaluateSmsBlockStatus(
                senderOrNumber = senderAddress, blockedEntries = settings.blockedEntries,
                exceptionEntries = settings.exceptionEntries,
                region = BlockAddress.region(context)
            )
            val meta = threadMetadataDao.getByThreadId(inserted.threadId)
            val blocked = policy.isBlocked || meta?.isBlocked == true
            val viewing = SmsForegroundState.isAppInForeground &&
                SmsForegroundState.activeConversationId in listOf(inserted.threadId, senderAddress)
            if (!viewing && meta?.isMuted != true &&
                !NotificationActionReceiver.isContactMuted(context, senderAddress, inserted.threadId) &&
                !(blocked && settings.blocklistNotifications == BlocklistNotificationOption.NONE)) {
                NotificationHelper.showIncomingMmsNotification(
                    context, inserted.threadId, senderAddress, inserted.mmsId, "", null, emptyList(),
                    initialStatus, System.currentTimeMillis(),
                    blocked && settings.blocklistNotifications == BlocklistNotificationOption.BLOCKED_ONLY,
                    settings.lockScreenNotifications
                )
            }
        }.onFailure { Log.w(TAG, "MMS notification failed") }

        if (shouldAutoRetrieve) {
            mmsSender.startDownload(inserted.mmsId, notification.contentLocation, subId).onFailure {
                providerRepo.setLocalState(inserted.mmsId, MmsRetrievalStatus.FAILED,
                    "Unable to start MMS download", notification.contentLocation, subId, inserted.threadId)
                eventBus.tryEmit(SmsEvent.IncomingMms(
                    threadId = inserted.threadId, mmsId = inserted.mmsId, from = senderAddress,
                    retrievalStatus = MmsRetrievalStatus.FAILED, errorReason = "Unable to start MMS download"
                ))
                NotificationHelper.updateFailedMms(context, inserted.mmsId)
            }
        }
    }

    private fun isDeviceRoaming(context: Context, subId: Int): Boolean {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return false
        return runCatching {
            if (subId > 0) tm.createForSubscriptionId(subId).isNetworkRoaming else tm.isNetworkRoaming
        }.getOrDefault(false)
    }

    private fun resolveSimSlot(context: Context, subId: Int): Int {
        if (subId <= 0) return 1
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return 1
        }
        return runCatching {
            val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val info = subManager?.activeSubscriptionInfoList?.firstOrNull { it.subscriptionId == subId }
            if (info != null) info.simSlotIndex + 1 else 1
        }.getOrDefault(1)
    }
}
