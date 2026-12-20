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
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.data.model.PendingAttachment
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
    private val transport: MmsTransport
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
        settings: AppSettings,
        retry: Message? = null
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

        val subId = capabilityChecker.resolveActiveSubId(requestedSubId, simSlot)
        require(subId > 0) { "Select an active MMS SIM." }
        val caps = transport.capabilities(capabilityChecker, subId)
        if (!caps.isSupported) {
            error(caps.reasonIfUnsupported ?: "MMS is not supported on this SIM/device.")
        }
        if (cleanRecipients.size > caps.recipientLimit) {
            error("Recipient limit exceeded (max ${caps.recipientLimit}).")
        }
        if (cleanRecipients.size > 1 && (!caps.groupMmsEnabled || !settings.mmsGroupMessaging)) {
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
                    contentType = att.mimeType.substringBefore(";").trim().lowercase().also {
                        require(it.matches(Regex("[a-z0-9.+_-]+/[a-z0-9.+_-]+")))
                    },
                    contentId = "<part_$idx>",
                    fileName = "part_${idx}_" + att.displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").takeLast(100),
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
        val pduSize = mmsPduCodec.composeSendRequest(outgoing, context.contentResolver, pduFile).onFailure { pduFile.delete() }.getOrThrow()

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

        val message = try {
            if (retry != null) mmsProviderRepository.retryOutgoing(retry, txId, subId)
            else mmsProviderRepository.insertOutgoingMms(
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
        } catch (e: Exception) {
            pduFile.delete()
            throw e
        }
        val mmsId = message.mmsId ?: message.id.removePrefix("mms_")
        try {
            dispatch(mmsId, subId, pduFile, null, txId)
        } catch (e: Exception) {
            pduFile.delete()
            mmsProviderRepository.markOutgoingFailed(mmsId, "Failed to dispatch MMS")
            throw com.flowmessage.data.model.StoredSendFailure("mms_$mmsId", body, e)
        }
        message
    }

    // Only retry an explicit platform retry request. Reuse the same transaction and row.
    internal fun retrySend(id: String, sub: Int, file: File, tx: String): Boolean {
        if (!NotificationHelper.isDefaultSmsApp(context) || !file.isFile) return false
        val retry = File(file.parent, "retry_${UUID.randomUUID()}.pdu")
        return runCatching {
            file.copyTo(retry)
            dispatch(id, sub, retry, null, tx, retrying = true)
        }.onFailure { retry.delete() }.isSuccess
    }

    private fun dispatch(
        id: String, sub: Int, file: File, location: String?, tx: String?, retrying: Boolean = false
    ) {
        require(sub > 0) { "Select an active MMS SIM." }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val download = location != null
        // Android's MMS broker grants the service/carrier app access to this URI.
        val callback = Intent(context, MmsTransferReceiver::class.java).apply {
            action = if (download) MmsTransferReceiver.ACTION_MMS_DOWNLOADED else MmsTransferReceiver.ACTION_MMS_SENT
            data = uri
            putExtra(MmsTransferReceiver.EXTRA_MMS_ID, id)
            putExtra(MmsTransferReceiver.EXTRA_SUB_ID, sub)
            putExtra(MmsTransferReceiver.EXTRA_PDU_PATH, file.absolutePath)
            putExtra(MmsTransferReceiver.EXTRA_TX, tx)
            putExtra(MmsTransferReceiver.EXTRA_RETRY, retrying)
        }
        val flags = PendingIntent.FLAG_ONE_SHOT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val pending = PendingIntent.getBroadcast(context, 0, callback, flags)
        try {
            MmsDeadline.arm(context, callback, transport.deadlineSeconds)
            Log.d(TAG, "Dispatch download=$download retry=$retrying sub=$sub bytes=${file.length()}")
            transport.dispatch(context, capabilityChecker.resolveSmsManager(sub), uri, location, pending)
        } catch (e: Exception) {
            pending.cancel()
            MmsDeadline.disarm(context, id, file.absolutePath)
            Log.w(TAG, "Dispatch failed: ${e.javaClass.simpleName}")
            throw e
        }
    }

    fun startDownload(
        mmsId: String,
        contentLocation: String,
        requestedSubId: Int = -1
    ): Result<Unit> = runCatching {
        check(NotificationHelper.isDefaultSmsApp(context)) { "Default SMS role required" }
        require(contentLocation.isNotBlank()) { "MMS content location URL is missing" }
        val subId = capabilityChecker.resolveActiveSubId(requestedSubId)

        val dlFile = File(mmsProviderRepository.getTransferDir(), "dl_${UUID.randomUUID()}.pdu")
        val localState = mmsProviderRepository.getLocalState(mmsId)
        mmsProviderRepository.setLocalState(
            mmsId = mmsId,
            status = MmsRetrievalStatus.DOWNLOADING,
            errorReason = null,
            contentLocation = contentLocation,
            subId = subId,
            threadId = localState.threadId
        )

        try {
            dispatch(mmsId, subId, dlFile, contentLocation, null)
        } catch (e: Exception) {
            dlFile.delete()
            mmsProviderRepository.setLocalState(
                mmsId = mmsId,
                status = MmsRetrievalStatus.FAILED,
                errorReason = "Failed starting MMS download",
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
