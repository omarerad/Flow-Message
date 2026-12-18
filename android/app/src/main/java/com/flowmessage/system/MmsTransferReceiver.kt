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
        const val EXTRA_THREAD_ID = "extra_thread_id"
        const val EXTRA_SUB_ID = "extra_sub_id"
        const val EXTRA_PDU_PATH = "extra_pdu_path"


        fun mapMmsError(resultCode: Int, httpStatus: Int = 0): String = when (resultCode) {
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
            if (!NotificationHelper.isDefaultSmsApp(appContext)) return@receiveAsync
            when (action) {
                ACTION_MMS_SENT -> handleMmsSent(appContext, intent, capturedResultCode)
                ACTION_MMS_DOWNLOADED -> handleMmsDownloaded(appContext, intent, capturedResultCode)
            }
        }
    }

    private fun handleMmsSent(context: Context, intent: Intent, resultCode: Int) {
        val mmsId = intent.getStringExtra(EXTRA_MMS_ID) ?: return
        val pduPath = intent.getStringExtra(EXTRA_PDU_PATH)
        val httpStatus = intent.getIntExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, 0)
        val mmsData = intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)

        if (!pduPath.isNullOrBlank()) {
            runCatching { File(pduPath).delete() }
        }

        val entryPoint = EntryPointAccessors.fromApplication(context, SystemEntryPoint::class.java)
        val codec = entryPoint.mmsPduCodec()
        val providerRepo = entryPoint.mmsProviderRepository()
        val eventBus = entryPoint.smsEventBus()

        val sendConf = mmsData?.let { codec.parseSendConf(it).getOrNull() }
        val responseOk = sendConf == null || sendConf.responseStatus == com.flowmessage.system.pdu.PduHeaders.RESPONSE_STATUS_OK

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
            val reason = if (!responseOk && sendConf != null) {
                sendConf.responseText?.takeIf { it.isNotBlank() }
                    ?: "Carrier rejected MMS (status 0x${sendConf.responseStatus.toString(16)})"
            } else {
                mapMmsError(resultCode, httpStatus)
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
            val reason = mapMmsError(resultCode, httpStatus)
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

        val mediaDir = providerRepo.getMediaDir(mmsId)
        val parsedResult = pduFile.inputStream().use { input ->
            codec.parseMessage(input, mediaDir)
        }
        runCatching { pduFile.delete() }

        val parsed = parsedResult.getOrElse { err ->
            val reason = "Unable to decode downloaded MMS (${err.message ?: "malformed PDU"})."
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

        val settings = runCatching { settingsDataStore.getSettings() }.getOrDefault(AppSettings())
        val ownNumbers = readOwnPhoneNumbers(context)
        val threadId = providerRepo.persistDownloadedMms(mmsId, parsed, settings, ownNumbers)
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
            timestamp = message?.dateTimestamp ?: System.currentTimeMillis(),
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
