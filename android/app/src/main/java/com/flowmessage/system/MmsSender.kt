package com.flowmessage.system

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.data.model.PendingAttachment
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.impl.MmsProviderRepository
import com.flowmessage.system.pdu.PduHeaders
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MmsSender @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val capabilityChecker: MmsCapabilityChecker,
    private val mmsPduCodec: MmsPduCodec,
    private val mmsProviderRepository: MmsProviderRepository,
    private val smsEventBus: SmsEventBus
) {
    companion object {
        private const val TAG = "MmsSender"
    }

    fun sendMms(
        recipients: List<String>,
        body: String?,
        attachments: List<PendingAttachment>,
        subject: String? = null,
        simSlot: Int = 1,
        requestedSubId: Int = -1,
        threadId: String? = null,
        settings: AppSettings
    ): Result<Message> = runCatching {
        val cleanRecipients = recipients.map { PduHeaders.normalizeAddress(it) }.filter { it.isNotBlank() }.distinct()
        require(cleanRecipients.isNotEmpty()) { "At least one recipient is required for MMS" }
        require(!body.isNullOrBlank() || attachments.isNotEmpty() || !subject.isNullOrBlank()) {
            "MMS requires text, subject, or an attachment"
        }

        val isAirplaneMode = Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0
        ) != 0
        if (isAirplaneMode) {
            error("Airplane mode is active. Turn off airplane mode to send MMS.")
        }

        val subId = capabilityChecker.resolveActiveSubId(requestedSubId)
        val caps = capabilityChecker.check(subId)
        if (!caps.isSupported) {
            error(caps.reasonIfUnsupported ?: "MMS is not supported on this SIM/device.")
        }
        if (cleanRecipients.size > caps.recipientLimit) {
            error("Recipient limit exceeded (max ${caps.recipientLimit}).")
        }
        if (cleanRecipients.size > 1 && !caps.groupMmsEnabled && !settings.mmsGroupMessaging) {
            error("Group MMS is disabled by carrier or settings.")
        }

        val outgoingParts = mutableListOf<OutgoingMmsPart>()
        if (!body.isNullOrBlank()) {
            outgoingParts.add(
                OutgoingMmsPart(
                    contentType = "text/plain",
                    contentId = "<text_0>",
                    fileName = "body.txt",
                    textBody = body.trim(),
                    sizeBytes = body.trim().toByteArray().size.toLong()
                )
            )
        }
        attachments.forEachIndexed { idx, att ->
            outgoingParts.add(
                OutgoingMmsPart(
                    contentType = att.mimeType,
                    contentId = "<part_$idx>",
                    fileName = att.displayName.ifBlank { "attachment_$idx" },
                    stagedUri = att.stagedUri,
                    sizeBytes = att.sizeBytes
                )
            )
        }

        val txId = "T${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val outgoing = OutgoingMms(
            transactionId = txId,
            recipients = cleanRecipients,
            subject = subject?.trim()?.takeIf { it.isNotBlank() },
            dateSeconds = System.currentTimeMillis() / 1000L,
            deliveryReport = settings.deliveryReportsEnabled,
            readReport = false,
            parts = outgoingParts
        )

        val pduFile = File(mmsProviderRepository.getTransferDir(), "send_${UUID.randomUUID()}.pdu")
        val pduSize = mmsPduCodec.composeSendRequest(outgoing, context.contentResolver, pduFile).getOrThrow()

        val effectiveLimit = if (settings.mmsMaxSizeKb > 0) {
            minOf(settings.mmsMaxSizeKb * 1024, caps.maxMessageSizeBytes)
        } else {
            caps.maxMessageSizeBytes
        }
        if (pduSize > effectiveLimit) {
            pduFile.delete()
            val limitKb = effectiveLimit / 1024
            error("MMS size (${pduSize / 1024} KB) exceeds limit (${limitKb} KB).")
        }

        val message = mmsProviderRepository.insertOutgoingMms(
            recipients = cleanRecipients,
            body = body,
            attachments = attachments,
            subject = subject,
            transactionId = txId,
            subId = subId,
            simSlot = simSlot,
            totalSizeBytes = pduSize,
            explicitThreadId = threadId,
            settings = settings
        )
        val mmsId = message.mmsId ?: message.id.removePrefix("mms_")
        val resolvedThreadId = threadId?.takeIf { it.isNotBlank() }
            ?: mmsProviderRepository.getOrCreateThreadId(cleanRecipients)

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pduFile
        )
        runCatching {
            context.grantUriPermission(
                "com.android.mms.service",
                contentUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val pFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)

        val sentIntent = Intent(context, MmsTransferReceiver::class.java).apply {
            action = MmsTransferReceiver.ACTION_MMS_SENT
            putExtra(MmsTransferReceiver.EXTRA_MMS_ID, mmsId)
            putExtra(MmsTransferReceiver.EXTRA_THREAD_ID, resolvedThreadId)
            putExtra(MmsTransferReceiver.EXTRA_SUB_ID, subId)
            putExtra(MmsTransferReceiver.EXTRA_PDU_PATH, pduFile.absolutePath)
        }
        val sentPendingIntent = PendingIntent.getBroadcast(
            context,
            ("mms_sent_$mmsId").hashCode(),
            sentIntent,
            pFlags
        )

        val smsManager = capabilityChecker.resolveSmsManager(subId)
        try {
            smsManager.sendMultimediaMessage(
                context,
                contentUri,
                null,
                null,
                sentPendingIntent
            )
            Log.i(TAG, "Dispatched native sendMultimediaMessage mmsId=$mmsId, subId=$subId, size=$pduSize")
        } catch (e: Exception) {
            pduFile.delete()
            mmsProviderRepository.markOutgoingFailed(mmsId, e.message ?: "Failed to dispatch MMS")
            throw e
        }

        smsEventBus.tryEmit(SmsEvent.MessageStatusChanged(message.id, MessageStatus.SENDING))
        message
    }

    fun startDownload(
        mmsId: String,
        contentLocation: String,
        requestedSubId: Int = -1
    ): Result<Unit> = runCatching {
        check(NotificationHelper.isDefaultSmsApp(context)) { "Default SMS role required" }
        require(contentLocation.isNotBlank()) { "MMS content location URL is missing" }
        val subId = capabilityChecker.resolveActiveSubId(requestedSubId)

        val dlFile = File(mmsProviderRepository.getTransferDir(), "dl_${mmsId}_${System.currentTimeMillis()}.pdu")
        val dlUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            dlFile
        )
        runCatching {
            context.grantUriPermission(
                "com.android.mms.service",
                dlUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }

        val pFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)

        val downloadedIntent = Intent(context, MmsTransferReceiver::class.java).apply {
            action = MmsTransferReceiver.ACTION_MMS_DOWNLOADED
            putExtra(MmsTransferReceiver.EXTRA_MMS_ID, mmsId)
            putExtra(MmsTransferReceiver.EXTRA_SUB_ID, subId)
            putExtra(MmsTransferReceiver.EXTRA_PDU_PATH, dlFile.absolutePath)
        }
        val downloadedPendingIntent = PendingIntent.getBroadcast(
            context,
            ("mms_dl_$mmsId").hashCode(),
            downloadedIntent,
            pFlags
        )

        val localState = mmsProviderRepository.getLocalState(mmsId)
        mmsProviderRepository.setLocalState(
            mmsId = mmsId,
            status = MmsRetrievalStatus.DOWNLOADING,
            errorReason = null,
            contentLocation = contentLocation,
            subId = subId,
            threadId = localState.threadId
        )

        val smsManager = capabilityChecker.resolveSmsManager(subId)
        try {
            smsManager.downloadMultimediaMessage(
                context,
                contentLocation,
                dlUri,
                null,
                downloadedPendingIntent
            )
            Log.i(TAG, "Dispatched native downloadMultimediaMessage mmsId=$mmsId, subId=$subId")
        } catch (e: Exception) {
            dlFile.delete()
            mmsProviderRepository.setLocalState(
                mmsId = mmsId,
                status = MmsRetrievalStatus.FAILED,
                errorReason = e.message ?: "Failed starting MMS download",
                contentLocation = contentLocation,
                subId = subId,
                threadId = localState.threadId
            )
            throw e
        }
    }

    fun retrieveMms(mmsId: String, requestedSubId: Int = -1): Result<List<MmsAttachment>> = runCatching {
        val cleanId = mmsId.removePrefix("mms_")
        val (location, storedSubId) = mmsProviderRepository.getPendingDownloadLocation(cleanId)
        val effectiveLocation = location?.takeIf { it.isNotBlank() }
            ?: error("MMS content location is unavailable for retry")
        val subId = if (requestedSubId > 0) requestedSubId else storedSubId
        startDownload(cleanId, effectiveLocation, subId).getOrThrow()
        emptyList()
    }
}
