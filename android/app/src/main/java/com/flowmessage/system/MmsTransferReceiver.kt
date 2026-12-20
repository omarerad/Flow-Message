package com.flowmessage.system

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.flowmessage.data.local.DeletedTombstoneEntity
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.BlocklistNotificationOption
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.data.repository.SmsEvent
import dagger.hilt.android.EntryPointAccessors
import java.io.File

class MmsTransferReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "MmsTransferReceiver"
        const val ACTION_MMS_SENT = "com.flowmessage.ACTION_MMS_SENT"
        const val ACTION_MMS_DOWNLOADED = "com.flowmessage.ACTION_MMS_DOWNLOADED"

        const val EXTRA_MMS_ID = "extra_mms_id"
        const val EXTRA_RETRY = "mms_retry"
        const val EXTRA_TX = "mms_transaction"
        const val EXTRA_SUB_ID = "extra_sub_id"
        const val EXTRA_PDU_PATH = "extra_pdu_path"


        // Named in newer platform documentation, absent from compileSdk 36.
        private val passiveDeviceError by lazy {
            runCatching { SmsManager::class.java.getField("MMS_ERROR_MULTI_DEVICE_PASSIVE").getInt(null) }.getOrNull()
        }

        fun mapMmsError(resultCode: Int, httpStatus: Int = 0): String = when (resultCode) {
            MmsDeadline.TIMEOUT -> "MMS timed out. Check status before retrying."
            Activity.RESULT_CANCELED -> "MMS transfer canceled."
            SmsManager.MMS_ERROR_UNSPECIFIED -> "Unspecified MMS transfer error."
            SmsManager.MMS_ERROR_INVALID_SUBSCRIPTION_ID -> "Invalid SIM subscription."
            passiveDeviceError -> "MMS unavailable on a passive device."
            SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS ->
                "Unable to connect to MMS network. Check mobile data and APN settings."
            SmsManager.MMS_ERROR_HTTP_FAILURE -> when (httpStatus) {
                404, 410 -> "MMS expired or no longer available on carrier server (HTTP $httpStatus)."
                else -> if (httpStatus > 0) "Carrier server returned HTTP $httpStatus." else "MMS HTTP transfer failed."
            }
            SmsManager.MMS_ERROR_IO_ERROR ->
                "Network I/O error during MMS transfer."
            SmsManager.MMS_ERROR_RETRY ->
                "Carrier requested retry; check signal and try again."
            SmsManager.MMS_ERROR_CONFIGURATION_ERROR ->
                "Carrier MMS configuration error."
            SmsManager.MMS_ERROR_NO_DATA_NETWORK ->
                "No mobile data network available for MMS."
            SmsManager.MMS_ERROR_INVALID_APN ->
                "Invalid carrier MMS APN."
            SmsManager.MMS_ERROR_INACTIVE_SUBSCRIPTION ->
                "SIM card is inactive."
            SmsManager.MMS_ERROR_DATA_DISABLED ->
                "Mobile data is disabled."
            SmsManager.MMS_ERROR_MMS_DISABLED_BY_CARRIER ->
                "MMS is disabled by your carrier."
            else -> if (httpStatus > 0) {
                "MMS transfer failed (code $resultCode, HTTP $httpStatus)."
            } else {
                "MMS transfer failed (code $resultCode)."
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != ACTION_MMS_SENT && action != ACTION_MMS_DOWNLOADED) return

        val capturedResultCode = resultCode
        val appContext = context.applicationContext
        receiveAsync {
            complete(appContext, intent, capturedResultCode)
        }
    }

    internal suspend fun complete(context: Context, intent: Intent, code: Int) {
        MmsDeadline.finish(context, intent) {
            Log.d(TAG, "Callback action=${intent.action} result=$code http=${intent.getIntExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, 0)}")
            when (intent.action) {
                ACTION_MMS_SENT -> handleMmsSent(context, intent, code)
                ACTION_MMS_DOWNLOADED -> handleMmsDownloaded(context, intent, code)
            }
        }
    }

    private fun handleMmsSent(context: Context, intent: Intent, resultCode: Int) {
        val mmsId = intent.getStringExtra(EXTRA_MMS_ID) ?: return
        val pduPath = intent.getStringExtra(EXTRA_PDU_PATH)
        val httpStatus = intent.getIntExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, 0)
        val mmsData = intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)

        val entryPoint = EntryPointAccessors.fromApplication(context, SystemEntryPoint::class.java)
        val tx = intent.getStringExtra(EXTRA_TX)
        if (resultCode == SmsManager.MMS_ERROR_RETRY && !intent.getBooleanExtra(EXTRA_RETRY, false) &&
            tx != null && pduPath != null && entryPoint.mmsSender().retrySend(
                mmsId, intent.getIntExtra(EXTRA_SUB_ID, -1), File(pduPath), tx
            )
        ) return
        val codec = entryPoint.mmsPduCodec()
        val providerRepo = entryPoint.mmsProviderRepository()
        val eventBus = entryPoint.smsEventBus()

        val sendConf = mmsData?.let { codec.parseSendConf(it).getOrNull() }
        // Some carrier services return only RESULT_OK. Supplied bytes must validate.
        val responseOk = mmsData == null || (sendConf != null &&
            sendConf.transactionId == intent.getStringExtra(EXTRA_TX) &&
            sendConf.responseStatus == com.flowmessage.system.pdu.PduHeaders.RESPONSE_STATUS_OK &&
            !sendConf.messageId.isNullOrBlank())

        if (resultCode == Activity.RESULT_OK && responseOk) {
            providerRepo.markOutgoingSent(mmsId, sendConf?.messageId)
            eventBus.tryEmit(
                SmsEvent.MessageStatusChanged(
                    id = "mms_$mmsId",
                    status = MessageStatus.SENT
                )
            )
            entryPoint.hapticController().feedback(HapticAction.MESSAGE_SENT)
            Log.i(TAG, "MMS sent successfully")
        } else {
            val reason = when {
                resultCode != Activity.RESULT_OK -> mapMmsError(resultCode, httpStatus)
                sendConf == null || sendConf.transactionId != intent.getStringExtra(EXTRA_TX) ||
                    sendConf.responseStatus == 0x80 -> "Invalid MMS confirmation."
                else -> "Carrier rejected MMS (status 0x${sendConf.responseStatus.toString(16)})"
            }
            providerRepo.markOutgoingFailed(mmsId, reason)
            eventBus.tryEmit(
                SmsEvent.MessageStatusChanged(
                    id = "mms_$mmsId",
                    status = MessageStatus.FAILED,
                    error = reason
                )
            )
            entryPoint.hapticController().feedback(HapticAction.MESSAGE_SEND_FAILED)
            Log.w(TAG, "MMS send failed with callback result $resultCode")
        }
    }

    private suspend fun handleMmsDownloaded(context: Context, intent: Intent, resultCode: Int) {
        val mmsId = intent.getStringExtra(EXTRA_MMS_ID) ?: return
        val subId = intent.getIntExtra(EXTRA_SUB_ID, SubscriptionManager.INVALID_SUBSCRIPTION_ID)
        val pduPath = intent.getStringExtra(EXTRA_PDU_PATH)
        val httpStatus = intent.getIntExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, 0)

        val entryPoint = EntryPointAccessors.fromApplication(context, SystemEntryPoint::class.java)
        val codec = entryPoint.mmsPduCodec()
        val providerRepo = entryPoint.mmsProviderRepository()
        val eventBus = entryPoint.smsEventBus()
        val settingsDataStore = entryPoint.settingsDataStore()
        val threadMetadataDao = entryPoint.threadMetadataDao()
        val deletedTombstoneDao = entryPoint.deletedTombstoneDao()

        val pduFile = pduPath?.let(::File)
        val localState = providerRepo.getLocalState(mmsId)
        if (localState.status == MmsRetrievalStatus.SUCCESS) return
        val fallbackThreadId = localState.threadId.orEmpty()

        if (resultCode != Activity.RESULT_OK || pduFile == null || !pduFile.exists() || pduFile.length() == 0L) {
            runCatching { pduFile?.delete() }
            val reason = if (resultCode == Activity.RESULT_OK) "Missing MMS download data." else mapMmsError(resultCode, httpStatus)
            providerRepo.setLocalState(
                mmsId = mmsId,
                status = MmsRetrievalStatus.FAILED,
                errorReason = reason,
                contentLocation = localState.contentLocation,
                subId = subId,
                threadId = fallbackThreadId
            )
            eventBus.tryEmit(
                SmsEvent.IncomingMms(
                    threadId = fallbackThreadId,
                    mmsId = mmsId,
                    from = "",
                    retrievalStatus = MmsRetrievalStatus.FAILED,
                    errorReason = reason
                )
            )
            NotificationHelper.updateFailedMms(context, mmsId)
            return
        }

        val staging = File(providerRepo.getTransferDir(), pduFile.name + ".parts")
        val parsedResult = runCatching {
            val parsed = pduFile.inputStream().use { codec.parseMessage(it, staging).getOrThrow() }
            require(parsed.messageType == com.flowmessage.system.pdu.PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF)
            parsed
        }

        val settings = runCatching { settingsDataStore.getSettings() }.getOrDefault(AppSettings())
        val ownNumbers = readOwnPhoneNumbers(context)
        val (parsed, threadId) = parsedResult.mapCatching {
            it to providerRepo.persistDownloadedMms(mmsId, it, settings, ownNumbers)
        }.also { staging.deleteRecursively() }.getOrElse {
            val reason = "Unable to decode or save downloaded MMS."
            providerRepo.setLocalState(
                mmsId = mmsId,
                status = MmsRetrievalStatus.FAILED,
                errorReason = reason,
                contentLocation = localState.contentLocation,
                subId = subId,
                threadId = fallbackThreadId
            )
            eventBus.tryEmit(
                SmsEvent.IncomingMms(
                    threadId = fallbackThreadId,
                    mmsId = mmsId,
                    from = "",
                    retrievalStatus = MmsRetrievalStatus.FAILED,
                    errorReason = reason
                )
            )
            NotificationHelper.updateFailedMms(context, mmsId)
            return
        }

        runCatching {
            deletedTombstoneDao.deleteByTarget(threadId, DeletedTombstoneEntity.TYPE_CONVERSATION)
        }

        val senderAddress = parsed.from.orEmpty().ifBlank { "Unknown" }
        val blockEval = BlocklistEvaluator.evaluateSmsBlockStatus(
            senderOrNumber = senderAddress,
            blockedEntries = settings.blockedEntries,
            exceptionEntries = settings.exceptionEntries,
            region = BlockAddress.region(context)
        )
        val threadMeta = runCatching { threadMetadataDao.getByThreadId(threadId) }.getOrNull()
        val isBlocked = blockEval.isBlocked || threadMeta?.isBlocked == true
        val simSlot = resolveSimSlot(context, subId)
        val assessedMessage = if (settings.spamProtection && !isBlocked) {
            try {
                providerRepo.getMmsMessageById(mmsId, settings, mapOf(subId to simSlot))
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Log.w(TAG, "MMS text unavailable for local assessment")
                null
            }
        } else null
        if (assessedMessage != null) {
            entryPoint.spamProtection().inspect(
                assessedMessage.id, assessedMessage.dateTimestamp, threadId, senderAddress,
                listOfNotNull(assessedMessage.subject, assessedMessage.text).joinToString("\n"),
                settings, isBlocked, blockEval.matchedException != null
            )
        }
        eventBus.tryEmit(
            SmsEvent.IncomingMms(threadId, mmsId, senderAddress, retrievalStatus = MmsRetrievalStatus.SUCCESS)
        )
        val isMuted = (threadMeta?.isMuted == true) ||
            NotificationActionReceiver.isContactMuted(context, senderAddress, threadId)

        if (isMuted) return
        if (isBlocked && settings.blocklistNotifications == BlocklistNotificationOption.NONE) return

        val isViewingThread = SmsForegroundState.isAppInForeground &&
            SmsForegroundState.activeConversationId != null &&
            (SmsForegroundState.activeConversationId == threadId ||
                SmsForegroundState.activeConversationId == senderAddress)

        if (isViewingThread) return

        val silent = isBlocked && settings.blocklistNotifications == BlocklistNotificationOption.BLOCKED_ONLY
        val message = assessedMessage ?: providerRepo.getMmsMessageById(mmsId, settings, mapOf(subId to simSlot))
        NotificationHelper.showIncomingMmsNotification(
            context = context,
            threadId = threadId,
            senderAddress = senderAddress,
            mmsId = mmsId,
            text = message?.text.orEmpty(),
            subject = message?.subject,
            attachments = message?.attachments.orEmpty(),
            retrievalStatus = MmsRetrievalStatus.SUCCESS,
            // NotificationManager can discard updates with old carrier timestamps.
            timestamp = System.currentTimeMillis(),
            silent = silent,
            lockScreenPublic = settings.lockScreenNotifications,
            group = message?.groupRecipients?.isNotEmpty() == true
        )
    }

    private fun readOwnPhoneNumbers(context: Context): Set<String> {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptySet()
        }
        val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            ?: return emptySet()
        return runCatching {
            subManager.activeSubscriptionInfoList.orEmpty().mapNotNull { sub ->
                @Suppress("DEPRECATION")
                sub.number?.takeIf { it.isNotBlank() }
            }.toSet()
        }.getOrDefault(emptySet())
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
