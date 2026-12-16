package com.flowmessage.system

import android.content.Context
import com.flowmessage.data.local.SmsReplyEvidence
import com.flowmessage.data.local.SmsReplyEvidenceDao
import com.flowmessage.data.local.SmsReplyOverride
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json

@Singleton
class VerifiedSmsSenderRegistry @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val detector: ReplyCapabilityDetector,
    private val json: Json
) {
    private val confirmedSenders by lazy {
        runCatching {
            val entries = context.assets.open("verified_sms_senders.json")
                .bufferedReader().use { json.decodeFromString<List<VerifiedSmsSender>>(it.readText()) }
            verifiedOneWayKeys(entries, detector)
        }.getOrDefault(emptySet())
    }

    internal fun confirmsOneWay(senderKey: String): Boolean = senderKey in confirmedSenders
}

internal fun verifiedOneWayKeys(entries: List<VerifiedSmsSender>, detector: ReplyCapabilityDetector): Set<String> =
    entries.mapNotNull { entry -> detector.normalize(entry.senderId)?.key?.let { it to entry } }
        .groupBy({ it.first }, { it.second })
        .mapNotNull { (key, records) ->
            key.takeIf {
                records.singleOrNull()?.let { entry ->
                    entry.oneWayConfirmed && entry.displayName.isNotBlank() && entry.verificationSource.isNotBlank()
                } == true
            }
        }.toSet()

internal data class ReplyEvidenceMessage(val id: String, val timestamp: Long, val text: String)

@Singleton
class ReplyCapabilityStore @Inject constructor(
    private val dao: SmsReplyEvidenceDao,
    private val registry: VerifiedSmsSenderRegistry,
    private val detector: ReplyCapabilityDetector
) {
    internal suspend fun record(
        messageId: String,
        threadId: String,
        sender: String?,
        timestamp: Long,
        text: String,
        replyPathPresent: Boolean
    ) {
        val key = detector.normalize(sender)?.key ?: return
        dao.putEvidence(SmsReplyEvidence(messageId, threadId, key, timestamp, digest(text), replyPathPresent))
    }

    internal fun observe(
        threadId: String,
        address: String?,
        message: ReplyEvidenceMessage?
    ): Flow<ReplyComposerState> {
        val sender = detector.normalize(address) ?: return flowOf(ReplyComposerState())
        val fingerprint = message?.let { digest(it.text) }
        val evidence = if (message == null) flowOf(null) else dao.observeEvidence(message.id)
        return combine(dao.observeOverride(threadId, sender.key), evidence) { enabled, received ->
            val path = received?.takeIf {
                it.threadId == threadId && it.senderKey == sender.key &&
                    it.timestamp == message?.timestamp && it.bodyDigest == fingerprint
            }?.replyPathPresent
            ReplyComposerState(detector.detect(path, registry.confirmsOneWay(sender.key)), enabled)
        }.flowOn(Dispatchers.IO).catch { emit(ReplyComposerState()) }
    }

    internal suspend fun setManualOverride(threadId: String, address: String?, enabled: Boolean) {
        val senderKey = detector.normalize(address)?.key ?: return
        if (enabled) dao.enableReplies(SmsReplyOverride(threadId, senderKey))
        else dao.resetOverride(threadId, senderKey)
    }

    private fun digest(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
