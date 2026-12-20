package com.flowmessage.data.repository.impl

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.Telephony
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageDateBounds
import com.flowmessage.data.model.InboxMessageMatch
import com.flowmessage.data.model.InboxMessageType
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.data.model.PendingAttachment
import com.flowmessage.system.OtpExtractor
import com.flowmessage.data.model.OtpMessage
import com.flowmessage.system.ParsedMms
import com.flowmessage.system.ParsedMmsNotification
import com.flowmessage.system.pdu.PduHeaders
import com.flowmessage.util.BlocklistUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class PendingMmsInsertResult(
    val mmsId: String,
    val duplicate: Boolean = false,
    val threadId: String
)

data class MmsThreadSummary(
    val mmsId: String,
    val threadId: String,
    val addresses: List<String>,
    val snippet: String,
    val mediaType: String?, // "image", "video", "audio", "file", "pending", null
    val dateMillis: Long,
    val read: Boolean,
    val subId: Int
)

data class MmsLocalState(
    val status: MmsRetrievalStatus? = null,
    val errorReason: String? = null,
    val contentLocation: String? = null,
    val subId: Int = -1,
    val threadId: String? = null
)

@Singleton
class MmsProviderRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "MmsProviderRepo"
        private const val PREFS_NAME = "flow_mms_state"

        const val MESSAGE_BOX_INBOX = 1
        const val MESSAGE_BOX_SENT = 2
        const val MESSAGE_BOX_DRAFTS = 3
        private const val MMS_MILLIS_THRESHOLD = 100_000_000_000L
        const val MESSAGE_BOX_OUTBOX = 4
        const val MESSAGE_BOX_FAILED = 5

        private val MMS_CONTENT_URI = Uri.parse("content://mms")
        private val MMS_INBOX_URI = Uri.parse("content://mms/inbox")
        private val MMS_OUTBOX_URI = Uri.parse("content://mms/outbox")
        private val MMS_PART_URI = Uri.parse("content://mms/part")
    }

    private val statePrefs: SharedPreferences by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getMediaDir(mmsId: String): File =
        File(context.filesDir, "mms_media/$mmsId").apply { if (!exists()) mkdirs() }

    fun getTransferDir(): File =
        File(context.filesDir, "mms_transfer").apply { if (!exists()) mkdirs() }

    fun getOrCreateThreadId(recipients: List<String>): String {
        val clean = recipients.map { PduHeaders.normalizeAddress(it) }.filter { it.isNotBlank() }.toSet()
        if (clean.isEmpty()) return ""
        return try {
            Telephony.Threads.getOrCreateThreadId(context, clean).toString()
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve MMS thread ID")
            clean.first()
        }
    }

    fun getLocalState(mmsId: String): MmsLocalState {
        val statusStr = statePrefs.getString("status_$mmsId", null)
        return MmsLocalState(
            status = MmsRetrievalStatus.fromId(statusStr),
            errorReason = statePrefs.getString("err_$mmsId", null),
            contentLocation = statePrefs.getString("ctl_$mmsId", null),
            subId = statePrefs.getInt("sub_$mmsId", -1),
            threadId = statePrefs.getString("tid_$mmsId", null)
        )
    }

    fun setLocalState(
        mmsId: String,
        status: MmsRetrievalStatus?,
        errorReason: String? = null,
        contentLocation: String? = null,
        subId: Int? = null,
        threadId: String? = null
    ) {
        statePrefs.edit().apply {
            if (status != null) putString("status_$mmsId", status.id) else remove("status_$mmsId")
            if (!errorReason.isNullOrBlank()) putString("err_$mmsId", errorReason) else remove("err_$mmsId")
            if (!contentLocation.isNullOrBlank()) putString("ctl_$mmsId", contentLocation)
            if (subId != null && subId > 0) putInt("sub_$mmsId", subId)
            if (!threadId.isNullOrBlank()) putString("tid_$mmsId", threadId)
            apply()
        }
    }

    fun clearLocalState(mmsId: String) {
        statePrefs.edit()
            .remove("box_$mmsId")
            .remove("status_$mmsId")
            .remove("err_$mmsId")
            .remove("ctl_$mmsId")
            .remove("sub_$mmsId")
            .remove("tid_$mmsId")
            .apply()
    }

    @Synchronized
    fun insertPendingIncomingMms(
        notification: ParsedMmsNotification,
        subId: Int,
        initialStatus: MmsRetrievalStatus
    ): PendingMmsInsertResult? {
        // Deduplicate by transaction ID or content location if already present
        findExistingByTxOrLocation(notification.transactionId, notification.contentLocation, subId)?.let {
            return it.copy(duplicate = true)
        }

        val sender = notification.from.ifBlank { "Unknown" }
        val threadId = getOrCreateThreadId(listOf(sender))
        val numericThread = threadId.toLongOrNull()
        val nowSeconds = System.currentTimeMillis() / 1000L

        val values = ContentValues().apply {
            put("msg_box", MESSAGE_BOX_INBOX)
            if (numericThread != null && numericThread > 0L) put("thread_id", numericThread)
            put("date", nowSeconds)
            put("read", 0)
            put("seen", 0)
            put("m_type", PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND)
            put("tr_id", notification.transactionId)
            put("ct_l", notification.contentLocation)
            put("m_size", notification.messageSize)
            if (notification.expirySeconds > 0L) put("exp", notification.expirySeconds)
            if (!notification.subject.isNullOrBlank()) {
                put("sub", notification.subject)
                put("sub_cs", PduHeaders.CHARSET_UTF_8)
            }
            if (subId > 0) put("sub_id", subId)
        }

        val insertedUri = runCatching {
            context.contentResolver.insert(MMS_INBOX_URI, values)
        }.onFailure {
            Log.e(TAG, "Failed inserting pending MMS")
        }.getOrNull() ?: return null

        val mmsId = insertedUri.lastPathSegment ?: return null
        runCatching { insertAddress(mmsId, sender, PduHeaders.ADDR_TYPE_FROM) }
            .onFailure { Log.w(TAG, "Pending MMS address unavailable") }

        val finalThreadId = readThreadIdForMms(mmsId) ?: threadId
        setLocalState(
            mmsId = mmsId,
            status = initialStatus,
            errorReason = null,
            contentLocation = notification.contentLocation,
            subId = subId,
            threadId = finalThreadId
        )

        return PendingMmsInsertResult(mmsId = mmsId, threadId = finalThreadId)
    }

    fun persistDownloadedMms(
        mmsId: String,
        parsed: ParsedMms,
        settings: AppSettings,
        ownNumbers: Set<String>
    ): String {
        val mmsUri = ContentUris.withAppendedId(MMS_CONTENT_URI, mmsId.toLongOrNull() ?: 0L)
        val existingFrom = queryAddresses(mmsId).firstOrNull { it.first == PduHeaders.ADDR_TYPE_FROM }?.second
        val sender = parsed.from?.takeIf { it.isNotBlank() } ?: existingFrom ?: "Unknown"

        val normalizedOwn = ownNumbers.mapNotNull {
            BlocklistUtils.normalizePhoneNumber(it).takeIf { n -> n.length >= 4 }
        }.toSet()

        val otherRecipients = (parsed.to + parsed.cc)
            .map { PduHeaders.normalizeAddress(it) }
            .filter { addr ->
                addr.isNotBlank() &&
                    BlocklistUtils.normalizePhoneNumber(addr) !in normalizedOwn &&
                    BlocklistUtils.normalizePhoneNumber(addr) != BlocklistUtils.normalizePhoneNumber(sender)
            }
            .distinct()

        val targetRecipients = if (settings.mmsGroupMessaging && otherRecipients.isNotEmpty()) {
            (listOf(sender) + otherRecipients).distinct()
        } else {
            listOf(sender)
        }

        val resolvedThreadId = getOrCreateThreadId(targetRecipients)
        val numericThread = resolvedThreadId.toLongOrNull()

        val updateValues = ContentValues().apply {
            put("msg_box", MESSAGE_BOX_INBOX)
            put("m_type", PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF)
            if (parsed.dateSeconds > 0L) put("date", parsed.dateSeconds)
            if (!parsed.messageId.isNullOrBlank()) put("m_id", parsed.messageId)
            if (!parsed.subject.isNullOrBlank()) {
                put("sub", parsed.subject)
                put("sub_cs", PduHeaders.CHARSET_UTF_8)
            }
            put("retr_st", parsed.retrieveStatus)
            if (numericThread != null && numericThread > 0L) put("thread_id", numericThread)
        }

        // Update addresses before marking the notification as retrieved.
        context.contentResolver.delete(Uri.parse("content://mms/$mmsId/addr"), null, null)
        insertAddress(mmsId, sender, PduHeaders.ADDR_TYPE_FROM)
        parsed.to.distinct().forEach { insertAddress(mmsId, it, PduHeaders.ADDR_TYPE_TO) }
        parsed.cc.distinct().forEach { insertAddress(mmsId, it, PduHeaders.ADDR_TYPE_CC) }

        // Clear existing parts and persist decoded parts
        context.contentResolver.delete(Uri.parse("content://mms/$mmsId/part"), null, null)
        val mediaDir = getMediaDir(mmsId)
        val partUriBase = Uri.parse("content://mms/$mmsId/part")

        parsed.parts.forEachIndexed { idx, part ->
            val mime = part.contentType.lowercase()
            if (mime == "text/plain" || mime == "application/smil") {
                val partValues = ContentValues().apply {
                    put("seq", idx)
                    put("ct", mime)
                    put("chset", part.charset ?: PduHeaders.CHARSET_UTF_8)
                    put("name", part.name ?: if (mime == "application/smil") "smil.xml" else "body.txt")
                    if (!part.contentId.isNullOrBlank()) put("cid", part.contentId)
                    if (!part.contentLocation.isNullOrBlank()) put("cl", part.contentLocation)
                    put("text", part.text.orEmpty())
                }
                checkNotNull(context.contentResolver.insert(partUriBase, partValues))
            } else {
                val partValues = ContentValues().apply {
                    put("seq", idx)
                    put("ct", mime)
                    put("name", part.name ?: "attachment_$idx")
                    if (!part.contentId.isNullOrBlank()) put("cid", part.contentId)
                    put("cl", part.contentLocation ?: part.name ?: "attachment_$idx")
                }
                val insertedPartUri = checkNotNull(context.contentResolver.insert(partUriBase, partValues))
                val sourceFile = checkNotNull(part.file)
                checkNotNull(context.contentResolver.openOutputStream(insertedPartUri)).use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                }
                val partId = checkNotNull(insertedPartUri.lastPathSegment)
                val destCache = File(mediaDir, "${partId}_${sourceFile.name}")
                runCatching { sourceFile.copyTo(destCache, overwrite = true) }
                    .onFailure { destCache.delete() }
            }
        }

        check(context.contentResolver.update(mmsUri, updateValues, null, null) == 1)
        val finalThread = readThreadIdForMms(mmsId) ?: resolvedThreadId
        setLocalState(
            mmsId = mmsId,
            status = MmsRetrievalStatus.SUCCESS,
            errorReason = null,
            subId = getLocalState(mmsId).subId,
            threadId = finalThread
        )
        return finalThread
    }

    fun insertOutgoingMms(
        recipients: List<String>,
        body: String?,
        attachments: List<PendingAttachment>,
        subject: String?,
        transactionId: String,
        subId: Int,
        simSlot: Int,
        totalSizeBytes: Long,
        explicitThreadId: String?,
        settings: AppSettings
    ): Message {
        val cleanRecipients = recipients.map { PduHeaders.normalizeAddress(it) }.filter { it.isNotBlank() }
        val resolvedThreadId = explicitThreadId?.takeIf { it.isNotBlank() }
            ?: getOrCreateThreadId(cleanRecipients)
        val numericThread = resolvedThreadId.toLongOrNull()
        val nowMillis = System.currentTimeMillis()
        val nowSeconds = nowMillis / 1000L

        val values = ContentValues().apply {
            put("msg_box", MESSAGE_BOX_OUTBOX)
            if (numericThread != null && numericThread > 0L) put("thread_id", numericThread)
            put("date", nowSeconds)
            put("read", 1)
            put("seen", 1)
            put("m_type", PduHeaders.MESSAGE_TYPE_SEND_REQ)
            put("tr_id", transactionId)
            put("m_size", totalSizeBytes)
            if (!subject.isNullOrBlank()) {
                put("sub", subject.trim())
                put("sub_cs", PduHeaders.CHARSET_UTF_8)
            }
            if (subId > 0) put("sub_id", subId)
        }

        val insertedUri = runCatching {
            context.contentResolver.insert(MMS_OUTBOX_URI, values)
        }.onFailure {
            Log.e(TAG, "Failed inserting outgoing MMS")
        }.getOrNull()

        val mmsId = checkNotNull(insertedUri?.lastPathSegment) { "Unable to save MMS outbox row" }
        statePrefs.edit().remove("box_$mmsId").apply()
        try {
            insertAddress(mmsId, "insert-address-token", PduHeaders.ADDR_TYPE_FROM)
            cleanRecipients.forEach { addr -> insertAddress(mmsId, addr, PduHeaders.ADDR_TYPE_TO) }

            val mediaDir = getMediaDir(mmsId)
            val partUriBase = Uri.parse("content://mms/$mmsId/part")
            val domainAttachments = mutableListOf<MmsAttachment>()
            var seq = 0

            if (!body.isNullOrBlank()) {
                val textPart = ContentValues().apply {
                    put("seq", seq++)
                    put("ct", "text/plain")
                    put("chset", PduHeaders.CHARSET_UTF_8)
                    put("name", "body.txt")
                    put("cid", "<text_0>")
                    put("cl", "body.txt")
                    put("text", body.trim())
                }
                checkNotNull(context.contentResolver.insert(partUriBase, textPart))
            }

            attachments.forEachIndexed { idx, pending ->
                val currentSeq = seq++
                val partValues = ContentValues().apply {
                    put("seq", currentSeq)
                    put("ct", pending.mimeType)
                    put("name", pending.displayName)
                    put("cid", "<part_$idx>")
                    put("cl", pending.displayName)
                }
                val providerPartUri = checkNotNull(context.contentResolver.insert(partUriBase, partValues))
                val providerPartId = checkNotNull(providerPartUri.lastPathSegment)
                checkNotNull(context.contentResolver.openOutputStream(providerPartUri)).use { out ->
                    checkNotNull(openInputStreamForUri(pending.stagedUri)).use { input -> input.copyTo(out) }
                }

                // Copy to persistent mms_media dir so bubble displays immediately & offline
                val safeName = pending.displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "media_$idx" }
                val cachedFile = File(mediaDir, "${providerPartId}_$safeName")
                runCatching {
                    openInputStreamForUri(pending.stagedUri)?.use { input ->
                        FileOutputStream(cachedFile).use { out -> input.copyTo(out) }
                    }
                }

                val displayUri = when {
                    cachedFile.exists() -> Uri.fromFile(cachedFile).toString()
                    else -> providerPartUri.toString()
                }

                domainAttachments.add(
                    MmsAttachment(
                        id = providerPartId,
                        mimeType = pending.mimeType,
                        uri = displayUri,
                        fileName = pending.displayName,
                        sizeBytes = pending.sizeBytes,
                        width = pending.width,
                        height = pending.height,
                        durationMs = pending.durationMs
                    )
                )
            }

            setLocalState(
                mmsId = mmsId,
                status = MmsRetrievalStatus.SUCCESS,
                errorReason = null,
                subId = subId,
                threadId = resolvedThreadId
            )

            val timeStr = formatTimeOnly(nowMillis, settings.use24HourTime)
            return Message(
                id = "mms_$mmsId",
                sender = MessageSender.ME,
                text = body?.trim().orEmpty(),
                timestamp = timeStr,
                dateTimestamp = nowMillis,
                dateLabel = "TODAY, $timeStr",
                simSlot = simSlot,
                status = MessageStatus.SENDING,
                isMms = true,
                mmsId = mmsId,
                attachments = domainAttachments,
                subject = subject?.trim()?.takeIf { it.isNotBlank() },
                outgoingRecipients = cleanRecipients.toList(),
                groupRecipients = if (cleanRecipients.size > 1) cleanRecipients else emptyList(),
                mmsSize = totalSizeBytes,
                mmsRetrievalStatus = MmsRetrievalStatus.SUCCESS
            )
        } catch (e: Exception) {
            deleteMmsMessage(mmsId)
            throw e
        }
    }

    internal fun retryOutgoing(message: Message, transactionId: String, subId: Int): Message {
        require(message.status == MessageStatus.FAILED && message.isMms)
        val id = requireNotNull(message.mmsId).toLong()
        val values = ContentValues().apply {
            put("msg_box", MESSAGE_BOX_OUTBOX)
            put("date", System.currentTimeMillis() / 1000)
            put("tr_id", transactionId)
            put("sub_id", subId)
        }
        val updated = context.contentResolver.update(MMS_CONTENT_URI, values,
            "_id = ? AND (msg_box = 5 OR (msg_box = 4 AND date = ?))",
            arrayOf(id.toString(), (message.dateTimestamp / 1000).toString()))
        check(updated == 1) { "Message is no longer available for retry" }
        statePrefs.edit().remove("box_$id").apply()
        return message.copy(status = MessageStatus.SENDING, mmsErrorReason = null, lastError = null)
    }

    fun markOutgoingSent(mmsId: String, messageId: String?) {
        val idNum = mmsId.toLongOrNull() ?: return
        val mmsUri = ContentUris.withAppendedId(MMS_CONTENT_URI, idNum)
        val values = ContentValues().apply {
            put("msg_box", MESSAGE_BOX_SENT)
            if (!messageId.isNullOrBlank()) put("m_id", messageId)
            put("resp_st", PduHeaders.RESPONSE_STATUS_OK)
        }
        val updated = runCatching { context.contentResolver.update(mmsUri, values, null, null) }.getOrNull()
        if (updated != 1) {
            Log.w(TAG, "MMS status update failed")
            statePrefs.edit().putInt("box_$mmsId", values.getAsInteger("msg_box")).apply()
        }
        val prev = getLocalState(mmsId)
        setLocalState(mmsId = mmsId, status = MmsRetrievalStatus.SUCCESS, errorReason = null, subId = prev.subId, threadId = prev.threadId)
    }

    fun markOutgoingFailed(mmsId: String, errorReason: String) {
        val idNum = mmsId.toLongOrNull() ?: return
        val mmsUri = ContentUris.withAppendedId(MMS_CONTENT_URI, idNum)
        val values = ContentValues().apply {
            put("msg_box", MESSAGE_BOX_FAILED)
        }
        val updated = runCatching { context.contentResolver.update(mmsUri, values, null, null) }.getOrNull()
        if (updated != 1) {
            Log.w(TAG, "MMS status update failed")
            statePrefs.edit().putInt("box_$mmsId", values.getAsInteger("msg_box")).apply()
        }
        val prev = getLocalState(mmsId)
        setLocalState(mmsId = mmsId, status = MmsRetrievalStatus.FAILED, errorReason = errorReason, subId = prev.subId, threadId = prev.threadId)
    }

    fun getPendingDownloadLocation(mmsId: String): Pair<String?, Int> {
        val local = getLocalState(mmsId)
        if (!local.contentLocation.isNullOrBlank()) {
            return local.contentLocation to local.subId
        }
        val idNum = mmsId.toLongOrNull() ?: return null to local.subId
        val uri = ContentUris.withAppendedId(MMS_CONTENT_URI, idNum)
        runCatching {
            context.contentResolver.query(uri, arrayOf("ct_l", "sub_id"), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ctl = c.getString(0)?.takeIf { it.isNotBlank() }
                    val sub = c.getInt(1)
                    return ctl to (if (sub > 0) sub else local.subId)
                }
            }
        }
        return null to local.subId
    }

    fun queryMmsMessagesForThread(
        threadId: String,
        settings: AppSettings,
        subToSlotMap: Map<Int, Int>,
        deletedMessageIds: Set<String>
    ): List<Message> {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val numericThread = threadId.toLongOrNull() ?: return emptyList()
        val result = mutableListOf<Message>()

        val projection = arrayOf(
            "_id", "thread_id", "msg_box", "date", "read",
            "sub", "sub_cs", "m_type", "m_size", "ct_l", "sub_id", "resp_st"
        )
        runCatching {
            context.contentResolver.query(
                MMS_CONTENT_URI,
                projection,
                "thread_id = ?",
                arrayOf(numericThread.toString()),
                "date ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val mmsId = c.getString(0) ?: continue
                    val domainId = "mms_$mmsId"
                    if (deletedMessageIds.contains(domainId)) continue
                    val msg = buildMmsMessageFromCursor(c, settings, subToSlotMap)
                    if (msg != null) result.add(msg)
                }
            }
        }.onFailure {
            Log.w(TAG, "MMS thread query failed")
        }
        return result
    }

    fun getMmsMessageById(
        mmsId: String,
        settings: AppSettings = AppSettings(),
        subToSlotMap: Map<Int, Int> = emptyMap()
    ): Message? {
        val idNum = mmsId.toLongOrNull() ?: return null
        val uri = ContentUris.withAppendedId(MMS_CONTENT_URI, idNum)
        val projection = arrayOf(
            "_id", "thread_id", "msg_box", "date", "read",
            "sub", "sub_cs", "m_type", "m_size", "ct_l", "sub_id", "resp_st"
        )
        return runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                if (c.moveToFirst()) buildMmsMessageFromCursor(c, settings, subToSlotMap) else null
            }
        }.getOrNull()
    }

    suspend fun collectMmsDateMatches(
        bounds: MessageDateBounds,
        deletedIds: Set<String>,
        threads: MutableSet<String>
    ) {
        val coroutine = currentCoroutineContext()
        val threshold = MMS_MILLIS_THRESHOLD.toString()
        context.contentResolver.query(
            MMS_CONTENT_URI,
            arrayOf("_id", "thread_id"),
            "msg_box != ? AND date > 0 AND " +
                "((date < ? AND date >= ? AND date < ?) OR (date >= ? AND date >= ? AND date < ?))",
            arrayOf(
                MESSAGE_BOX_DRAFTS.toString(),
                threshold, bounds.startSeconds.toString(), bounds.endExclusiveSeconds.toString(),
                threshold, bounds.startMillis.toString(), bounds.endExclusiveMillis.toString()
            ),
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                coroutine.ensureActive()
                val id = cursor.getString(0) ?: continue
                if (deletedIds.isNotEmpty() && "mms_$id" in deletedIds) continue
                val threadId = cursor.getString(1) ?: continue
                threads.add(threadId)
            }
        }
    }

    suspend fun collectMmsMessageDates(
        deletedIds: Set<String>,
        sentOrReceivedOnly: Boolean = false,
        threadIds: Set<String> = emptySet(),
        record: (String, Long) -> Unit
    ) {
        val coroutine = currentCoroutineContext()
        val condition = if (sentOrReceivedOnly) "msg_box IN (?, ?)" else "msg_box != ?"
        val boxes = if (sentOrReceivedOnly) {
            arrayOf(MESSAGE_BOX_INBOX.toString(), MESSAGE_BOX_SENT.toString())
        } else {
            arrayOf(MESSAGE_BOX_DRAFTS.toString())
        }
        val threads = threadIds.takeIf { it.size in 1..64 }.orEmpty()
        val threadFilter = if (threads.isEmpty()) "" else " AND thread_id IN (${threads.joinToString { "?" }})"
        context.contentResolver.query(
            MMS_CONTENT_URI,
            arrayOf("_id", "thread_id", "date"),
            "date > 0 AND $condition AND m_type IN (?, ?, ?)$threadFilter",
            boxes + arrayOf(
                PduHeaders.MESSAGE_TYPE_SEND_REQ.toString(),
                PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND.toString(),
                PduHeaders.MESSAGE_TYPE_RETRIEVE_CONF.toString()
            ) + threads,
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                coroutine.ensureActive()
                if (deletedIds.isNotEmpty() && "mms_${cursor.getString(0)}" in deletedIds) continue
                val threadId = cursor.getString(1) ?: continue
                record(threadId, normalizeMmsDateMillis(cursor.getLong(2)))
            }
        }
    }

    fun getOldestMmsTimestamp(): Long? {
        // Ask for the earliest timestamp in each unit before comparing them.
        fun oldest(unitPredicate: String): Long? = context.contentResolver.query(
            MMS_CONTENT_URI,
            arrayOf("date"),
            "msg_box != ? AND date > 0 AND $unitPredicate",
            arrayOf(MESSAGE_BOX_DRAFTS.toString(), MMS_MILLIS_THRESHOLD.toString()),
            "date ASC"
        )?.use { if (it.moveToFirst()) normalizeMmsDateMillis(it.getLong(0)) else null }

        return listOfNotNull(oldest("date < ?"), oldest("date >= ?")).minOrNull()
    }

    internal suspend fun collectInboxMatches(
        matcher: InboxSearchMatcher,
        threadIds: Set<String>,
        deletedIds: Set<String>,
        matches: MutableMap<String, InboxMessageMatch>
    ) {
        data class Candidate(
            val threadId: String,
            val timestamp: Long,
            val subject: String,
            val textParts: MutableList<String> = mutableListOf(),
            var mediaType: String? = null
        )

        val coroutine = currentCoroutineContext()
        val resolver = context.contentResolver
        val candidates = mutableMapOf<String, Candidate>()
        resolver.query(
            MMS_CONTENT_URI,
            arrayOf("_id", "thread_id", "sub", "date", "sub_id"),
            "msg_box != ?",
            arrayOf(MESSAGE_BOX_DRAFTS.toString()),
            null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                coroutine.ensureActive()
                val rawId = cursor.getString(0) ?: continue
                val threadId = cursor.getString(1) ?: continue
                if (threadId !in threadIds) continue
                val id = "mms_$rawId"
                val timestamp = normalizeMmsDateMillis(cursor.getLong(3))
                val subId = if (cursor.isNull(4)) null else cursor.getInt(4)
                if (id in deletedIds || !matcher.acceptsSubscription(subId)) continue
                if (timestamp < (matches[threadId]?.timestamp ?: Long.MIN_VALUE)) continue
                candidates[rawId] = Candidate(threadId, timestamp, cursor.getString(2).orEmpty())
            }
        }
        if (candidates.isEmpty()) return

        val requiredMedia = when (matcher.search.type) {
            InboxMessageType.IMAGE -> "image"
            InboxMessageType.VIDEO -> "video"
            else -> null
        }
        resolver.query(
            MMS_PART_URI,
            arrayOf("mid", "_id", "ct", "text"),
            null,
            null,
            "seq ASC"
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                coroutine.ensureActive()
                val candidate = candidates[cursor.getString(0)] ?: continue
                val mimeType = cursor.getString(2)?.lowercase() ?: continue
                when {
                    mimeType == "text/plain" || mimeType == "text/html" -> {
                        val text = cursor.getString(3)?.takeIf { it.isNotBlank() }
                            ?: cursor.getString(1)?.let(::readTextPartStream)
                        if (!text.isNullOrBlank()) {
                            candidate.textParts += if (mimeType == "text/html") {
                                android.text.Html.fromHtml(text, android.text.Html.FROM_HTML_MODE_LEGACY).toString()
                            } else text
                        }
                    }
                    mimeType.startsWith("image/") || mimeType.startsWith("video/") ||
                        mimeType.startsWith("audio/") -> {
                        val type = mimeType.substringBefore('/')
                        if (candidate.mediaType == null || type == requiredMedia) candidate.mediaType = type
                    }
                }
            }
        }

        for ((rawId, candidate) in candidates) {
            coroutine.ensureActive()
            if (candidate.timestamp < (matches[candidate.threadId]?.timestamp ?: Long.MIN_VALUE)) continue
            val body = candidate.textParts.joinToString("\n")
            val text = listOf(candidate.subject, body).filter { it.isNotBlank() }.joinToString("\n")
            if (matcher.matches(text, candidate.mediaType)) {
                matches[candidate.threadId] = InboxMessageMatch(
                    id = "mms_$rawId",
                    text = text,
                    timestamp = candidate.timestamp,
                    mediaType = candidate.mediaType
                )
            }
        }
    }

    internal suspend fun queryOtpMmsCandidates(manualIds: Set<String> = emptySet()): List<OtpMessage> {
        val coroutine = currentCoroutineContext()
        val resolver = context.contentResolver
        val textByMessage = HashMap<String, MutableList<String>>()
        resolver.query(
            MMS_PART_URI,
            arrayOf("mid", "ct", "text"),
            "ct = ? OR ct = ?",
            arrayOf("text/plain", "text/html"),
            null
        )?.use { parts ->
            while (parts.moveToNext()) {
                coroutine.ensureActive()
                val id = parts.getString(0) ?: continue
                val source = parts.getString(2) ?: continue
                val text = if (parts.getString(1) == "text/html") {
                    android.text.Html.fromHtml(source, android.text.Html.FROM_HTML_MODE_LEGACY).toString()
                } else {
                    source
                }
                if (text.isNotBlank()) textByMessage.getOrPut(id, ::mutableListOf).add(text)
            }
        }
        return buildList {
            resolver.query(
                MMS_CONTENT_URI,
                arrayOf("_id", "thread_id", "sub", "date"),
                "msg_box = ?",
                arrayOf(MESSAGE_BOX_INBOX.toString()),
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    coroutine.ensureActive()
                    val id = cursor.getString(0) ?: continue
                    val thread = cursor.getString(1) ?: continue
                    val text = (listOfNotNull(cursor.getString(2)) + textByMessage[id].orEmpty()).joinToString("\n")
                    if ("mms_$id" !in manualIds && OtpExtractor.categoryHints.none { text.contains(it, ignoreCase = true) }) continue
                    add(OtpMessage("mms_$id", thread, null, text, normalizeMmsDateMillis(cursor.getLong(3))))
                }
            }
        }
    }

    fun queryMmsThreadSummaries(
        tombstones: Set<String>,
        deletedMessageIds: Set<String>
    ): List<MmsThreadSummary> {
        if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val list = mutableListOf<MmsThreadSummary>()
        val projection = arrayOf("_id", "thread_id", "msg_box", "date", "read", "sub", "m_type", "sub_id")
        runCatching {
            context.contentResolver.query(
                MMS_CONTENT_URI,
                projection,
                "msg_box != ?",
                arrayOf(MESSAGE_BOX_DRAFTS.toString()),
                "date DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val mmsId = c.getString(0) ?: continue
                    if (deletedMessageIds.contains("mms_$mmsId")) continue
                    val threadId = c.getString(1) ?: continue
                    if (tombstones.contains(threadId)) continue
                    val msgBox = c.getInt(2)
                    val rawDate = c.getLong(3)
                    val dateMillis = normalizeMmsDateMillis(rawDate)
                    val read = c.getInt(4) == 1
                    val subject = c.getString(5)?.takeIf { it.isNotBlank() }
                    val mType = c.getInt(6)
                    val subId = c.getInt(7)

                    val addrs = queryAddresses(mmsId)
                    val participants = if (msgBox == MESSAGE_BOX_INBOX) {
                        addrs.filter { it.first == PduHeaders.ADDR_TYPE_FROM }.map { it.second }
                    } else {
                        addrs.filter { it.first == PduHeaders.ADDR_TYPE_TO || it.first == PduHeaders.ADDR_TYPE_CC }
                            .map { it.second }
                    }.ifEmpty { addrs.map { it.second } }

                    val (textBody, attachments) = queryParts(mmsId, includeDimensions = false)
                    val (snippet, mediaType) = resolveSnippetAndMediaType(
                        textBody = textBody,
                        subject = subject,
                        attachments = attachments,
                        isPendingNotification = (mType == PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND && attachments.isEmpty() && textBody.isBlank())
                    )

                    list.add(
                        MmsThreadSummary(
                            mmsId = mmsId,
                            threadId = threadId,
                            addresses = participants,
                            snippet = snippet,
                            mediaType = mediaType,
                            dateMillis = dateMillis,
                            read = read,
                            subId = subId
                        )
                    )
                }
            }
        }.onFailure {
            Log.w(TAG, "queryMmsThreadSummaries failed")
        }
        return list
    }

    fun getMmsAttachmentFileOrUri(mmsId: String, partId: String): Uri? {
        val mediaDir = getMediaDir(mmsId)
        val cached = mediaDir.listFiles()?.firstOrNull { it.name.startsWith("${partId}_") }
        if (cached != null && cached.exists() && cached.length() > 0L) {
            return runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cached)
            }.getOrElse { Uri.fromFile(cached) }
        }

        val partUri = Uri.parse("content://mms/part/$partId")
        val target = File(mediaDir, "${partId}_media")
        val copied = runCatching {
            context.contentResolver.openInputStream(partUri)?.use { input ->
                FileOutputStream(target).use { out -> input.copyTo(out) }
                true
            } ?: false
        }.getOrDefault(false)

        if (copied && target.exists() && target.length() > 0L) {
            return runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
            }.getOrElse { Uri.fromFile(target) }
        }
        return partUri
    }

    fun markThreadMmsRead(threadId: String, read: Boolean): Int {
        val numericThread = threadId.toLongOrNull() ?: return 0
        val values = ContentValues().apply {
            put("read", if (read) 1 else 0)
            put("seen", if (read) 1 else 0)
        }
        return runCatching {
            val selection = if (read) {
                "thread_id = ? AND (COALESCE(read, 0) != 1 OR COALESCE(seen, 0) != 1)"
            } else {
                "thread_id = ?"
            }
            context.contentResolver.update(MMS_CONTENT_URI, values, selection, arrayOf(numericThread.toString()))
        }.getOrDefault(0)
    }

    fun deleteMmsMessage(mmsId: String): Int {
        val cleanId = mmsId.removePrefix("mms_").trim()
        val idNum = cleanId.toLongOrNull() ?: return 0
        clearLocalState(cleanId)
        runCatching { getMediaDir(cleanId).deleteRecursively() }
        return runCatching {
            context.contentResolver.delete(ContentUris.withAppendedId(MMS_CONTENT_URI, idNum), null, null)
        }.getOrDefault(0)
    }

    fun deleteMmsMessages(mmsIds: List<String>) {
        mmsIds.forEach { deleteMmsMessage(it) }
    }

    fun deleteMmsByThread(threadId: String): Int {
        val numericThread = threadId.toLongOrNull() ?: return 0
        val ids = mutableListOf<String>()
        runCatching {
            context.contentResolver.query(
                MMS_CONTENT_URI,
                arrayOf("_id"),
                "thread_id = ?",
                arrayOf(numericThread.toString()),
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    c.getString(0)?.let { ids.add(it) }
                }
            }
        }
        ids.forEach { id ->
            clearLocalState(id)
            runCatching { getMediaDir(id).deleteRecursively() }
        }
        return runCatching {
            context.contentResolver.delete(MMS_CONTENT_URI, "thread_id = ?", arrayOf(numericThread.toString()))
        }.getOrDefault(0)
    }

    private fun buildMmsMessageFromCursor(
        c: Cursor,
        settings: AppSettings,
        subToSlotMap: Map<Int, Int>
    ): Message? {
        val mmsId = c.getString(0) ?: return null
        val msgBox = when (val box = c.getInt(2)) {
            MESSAGE_BOX_OUTBOX -> statePrefs.getInt("box_$mmsId", box)
            else -> box
        }
        if (msgBox == MESSAGE_BOX_DRAFTS) return null
        val rawDate = c.getLong(3)
        val dateMillis = normalizeMmsDateMillis(rawDate)
        val read = c.getInt(4) == 1
        val subject = c.getString(5)?.takeIf { it.isNotBlank() }
        val mType = c.getInt(7)
        val mSize = c.getLong(8).takeIf { it > 0L }
        val subId = c.getInt(10)

        val isMe = msgBox == MESSAGE_BOX_SENT || msgBox == MESSAGE_BOX_OUTBOX || msgBox == MESSAGE_BOX_FAILED
        val sender = if (isMe) MessageSender.ME else MessageSender.THEM
        val status = when {
            msgBox == MESSAGE_BOX_FAILED -> MessageStatus.FAILED
            msgBox == MESSAGE_BOX_OUTBOX && statePrefs.contains("status_$mmsId") &&
                System.currentTimeMillis() - dateMillis > 600_000L -> MessageStatus.FAILED
            msgBox == MESSAGE_BOX_OUTBOX -> MessageStatus.SENDING
            msgBox == MESSAGE_BOX_SENT -> MessageStatus.SENT
            read -> MessageStatus.READ
            else -> MessageStatus.DELIVERED
        }

        val (textBody, attachments) = queryParts(mmsId, includeDimensions = true)
        val addrs = queryAddresses(mmsId)
        val groupRecipients = addrs
            .filter { it.first == PduHeaders.ADDR_TYPE_TO || it.first == PduHeaders.ADDR_TYPE_CC }
            .map { it.second }
            .distinct()

        val localState = getLocalState(mmsId)
        val retrievalStatus = when {
            isMe -> MmsRetrievalStatus.SUCCESS
            localState.status != null -> localState.status
            attachments.isNotEmpty() || textBody.isNotBlank() -> MmsRetrievalStatus.SUCCESS
            mType == PduHeaders.MESSAGE_TYPE_NOTIFICATION_IND -> MmsRetrievalStatus.PENDING
            else -> MmsRetrievalStatus.SUCCESS
        }

        val otp = if (textBody.isNotBlank()) OtpExtractor.detectOtp(textBody, settings.smartMessaging) else null
        val timeStr = formatTimeOnly(dateMillis, settings.use24HourTime)
        val dateLabel = formatDateLabel(dateMillis, timeStr, settings)

        return Message(
            id = "mms_$mmsId",
            sender = sender,
            text = textBody,
            timestamp = timeStr,
            dateTimestamp = dateMillis,
            dateLabel = dateLabel,
            simSlot = subToSlotMap[subId] ?: 1,
            isOtp = otp?.isOtp ?: false,
            otpCode = otp?.otpCode,
            otpWarning = otp?.otpWarning,
            status = status,
            lastError = localState.errorReason,
            isMms = true,
            mmsId = mmsId,
            attachments = attachments,
            subject = subject,
            outgoingRecipients = if (isMe) groupRecipients else emptyList(),
            groupRecipients = if (groupRecipients.size > 1) groupRecipients else emptyList(),
            mmsSize = mSize ?: attachments.sumOf { it.sizeBytes }.takeIf { it > 0L },
            mmsRetrievalStatus = retrievalStatus,
            mmsErrorReason = localState.errorReason,
            senderAddress = addrs.firstOrNull { it.first == PduHeaders.ADDR_TYPE_FROM }?.second
        )
    }

    // Read only text and MIME metadata. Indexing must never extract media to disk.
    internal suspend fun inboxParts(ids: List<String>): Map<String, Pair<String, List<MmsAttachment>>> {
        val texts = mutableMapOf<String, MutableList<String>>()
        val files = mutableMapOf<String, MutableList<MmsAttachment>>()
        val args = ids.toTypedArray()
        val job = currentCoroutineContext()
        context.contentResolver.query(
            MMS_PART_URI, arrayOf("mid", "_id", "ct", "text"),
            "mid IN (${ids.joinToString { "?" }})", args, "seq ASC"
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                job.ensureActive()
                val mid = cursor.getString(0)
                val part = cursor.getString(1)
                val mime = cursor.getString(2)?.lowercase() ?: continue
                when (mime) {
                    "application/smil" -> Unit
                    "text/plain", "text/html" -> {
                        val text = cursor.getString(3)?.takeIf { it.isNotBlank() } ?: readTextPartStream(part) ?: continue
                        texts.getOrPut(mid) { mutableListOf() }.add(if (mime == "text/html")
                            android.text.Html.fromHtml(text, android.text.Html.FROM_HTML_MODE_LEGACY).toString() else text)
                    }
                    else -> files.getOrPut(mid) { mutableListOf() }.add(MmsAttachment(part, mime))
                }
            }
        }
        return ids.associateWith { texts[it].orEmpty().joinToString(" ") to files[it].orEmpty() }
    }

    private fun queryParts(mmsId: String, includeDimensions: Boolean): Pair<String, List<MmsAttachment>> {
        val textParts = mutableListOf<String>()
        val attachments = mutableListOf<MmsAttachment>()
        val mediaDir = getMediaDir(mmsId)
        val cachedFiles = mediaDir.listFiles().orEmpty()

        runCatching {
            context.contentResolver.query(
                MMS_PART_URI,
                arrayOf("_id", "ct", "name", "cl", "text", "_data"),
                "mid = ?",
                arrayOf(mmsId),
                "seq ASC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val partId = c.getString(0) ?: continue
                    val ct = (c.getString(1) ?: "application/octet-stream").lowercase()
                    val name = c.getString(2)?.takeIf { it.isNotBlank() }
                        ?: c.getString(3)?.takeIf { it.isNotBlank() }
                    val inlineText = c.getString(4)

                    when {
                        ct == "application/smil" -> Unit // Presentation wrapper, never user attachment
                        ct == "text/plain" -> {
                            val resolvedText = inlineText?.takeIf { it.isNotBlank() }
                                ?: readTextPartStream(partId)
                            if (!resolvedText.isNullOrBlank()) {
                                textParts.add(resolvedText)
                            }
                        }
                        else -> {
                            val cached = cachedFiles.firstOrNull { it.name.startsWith("${partId}_") }
                            val uriStr = if (cached != null && cached.exists() && cached.length() > 0L) {
                                Uri.fromFile(cached).toString()
                            } else {
                                "content://mms/part/$partId"
                            }
                            val sizeBytes = cached?.takeIf { it.exists() }?.length()
                                ?: queryPartSize(partId)
                            var width: Int? = null
                            var height: Int? = null
                            var durationMs: Long? = null

                            if (includeDimensions) {
                                if (ct.startsWith("image/") && cached != null && cached.exists()) {
                                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    BitmapFactory.decodeFile(cached.absolutePath, opts)
                                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                                        width = opts.outWidth
                                        height = opts.outHeight
                                    }
                                } else if ((ct.startsWith("audio/") || ct.startsWith("video/")) && cached != null && cached.exists()) {
                                    durationMs = extractDurationMs(cached)
                                }
                            }

                            attachments.add(
                                MmsAttachment(
                                    id = partId,
                                    mimeType = ct,
                                    uri = uriStr,
                                    fileName = name,
                                    sizeBytes = sizeBytes,
                                    width = width,
                                    height = height,
                                    durationMs = durationMs
                                )
                            )
                        }
                    }
                }
            }
        }

        return textParts.joinToString("\n").trim() to attachments
    }

    private fun queryAddresses(mmsId: String): List<Pair<Int, String>> {
        val list = mutableListOf<Pair<Int, String>>()
        runCatching {
            context.contentResolver.query(
                Uri.parse("content://mms/$mmsId/addr"),
                arrayOf("type", "address"),
                null,
                null,
                null
            )?.use { c ->
                while (c.moveToNext()) {
                    val type = c.getInt(0)
                    val addr = PduHeaders.normalizeAddress(c.getString(1))
                    if (addr.isNotBlank() && addr != "insert-address-token") {
                        list.add(type to addr)
                    }
                }
            }
        }
        return list
    }

    private fun insertAddress(mmsId: String, address: String, type: Int) {
        val clean = PduHeaders.normalizeAddress(address)
        if (clean.isBlank()) return
        val values = ContentValues().apply {
            put("address", clean)
            put("type", type)
            put("charset", PduHeaders.CHARSET_UTF_8)
        }
        checkNotNull(context.contentResolver.insert(Uri.parse("content://mms/$mmsId/addr"), values))
    }

    private fun findExistingByTxOrLocation(txId: String, location: String, subId: Int): PendingMmsInsertResult? {
        return runCatching {
            context.contentResolver.query(
                MMS_CONTENT_URI,
                arrayOf("_id", "thread_id"),
                "msg_box = 1 AND (sub_id = ? OR ? < 0) AND ((tr_id = ? AND tr_id != '') OR (ct_l = ? AND ct_l != ''))",
                arrayOf(subId.toString(), subId.toString(), txId, location),
                "date DESC"
            )?.use { c ->
                if (c.moveToFirst()) {
                    val mmsId = c.getString(0) ?: return null
                    val tid = c.getString(1) ?: ""
                    PendingMmsInsertResult(mmsId = mmsId, threadId = tid)
                } else null
            }
        }.getOrNull()
    }

    private fun readThreadIdForMms(mmsId: String): String? {
        val idNum = mmsId.toLongOrNull() ?: return null
        return runCatching {
            context.contentResolver.query(
                ContentUris.withAppendedId(MMS_CONTENT_URI, idNum),
                arrayOf("thread_id"),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
    }

    private fun readTextPartStream(partId: String): String? {
        val uri = Uri.parse("content://mms/part/$partId")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
    }

    private fun queryPartSize(partId: String): Long {
        val uri = Uri.parse("content://mms/part/$partId")
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length.takeIf { it >= 0L }
            }
        }.getOrNull() ?: 0L
    }

    private fun extractDurationMs(file: File): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun openInputStreamForUri(uri: Uri) =
        if (uri.scheme == "file") {
            File(uri.path.orEmpty()).takeIf { it.exists() }?.inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        }

    private fun resolveSnippetAndMediaType(
        textBody: String,
        subject: String?,
        attachments: List<MmsAttachment>,
        isPendingNotification: Boolean
    ): Pair<String, String?> {
        if (isPendingNotification) {
            return "MMS message" to "pending"
        }
        val firstAttachment = attachments.firstOrNull()
        val mediaType = when {
            firstAttachment == null -> null
            firstAttachment.mimeType.startsWith("image/") -> "image"
            firstAttachment.mimeType.startsWith("video/") -> "video"
            firstAttachment.mimeType.startsWith("audio/") -> "audio"
            else -> "file"
        }
        val snippet = when {
            textBody.isNotBlank() -> textBody
            !subject.isNullOrBlank() -> subject
            mediaType == "image" -> if (attachments.size > 1) "${attachments.size} Photos" else "Photo"
            mediaType == "video" -> "Video"
            mediaType == "audio" -> "Audio"
            mediaType == "file" -> firstAttachment?.fileName ?: "Attachment"
            else -> "MMS message"
        }
        return snippet to mediaType
    }

    private fun normalizeMmsDateMillis(rawDate: Long): Long {
        if (rawDate <= 0L) return 0L
        return if (rawDate < MMS_MILLIS_THRESHOLD) rawDate * 1000L else rawDate
    }

    private fun isToday(millis: Long): Boolean {
        if (millis <= 0L) return false
        val msgCal = Calendar.getInstance().apply { timeInMillis = millis }
        val nowCal = Calendar.getInstance()
        return msgCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
            msgCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
    }

    private fun formatTimeOnly(millis: Long, use24Hour: Boolean): String {
        if (millis <= 0L) return ""
        val pattern = if (use24Hour) "HH:mm" else "h:mm a"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))
    }

    private fun formatDateLabel(millis: Long, timeStr: String, settings: AppSettings): String {
        if (millis <= 0L) return "Recent"
        val datePart = if (isToday(millis)) {
            "TODAY"
        } else {
            com.flowmessage.util.DateFormatter.formatDate(millis, settings.dateFormat)
        }
        return "$datePart, $timeStr"
    }
}
