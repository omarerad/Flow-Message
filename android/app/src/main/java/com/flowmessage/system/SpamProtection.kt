package com.flowmessage.system

import android.content.Context
import android.provider.Telephony
import android.util.Log
import com.flowmessage.data.local.SpamMetadata
import com.flowmessage.data.local.SpamMetadataDao
import com.flowmessage.data.model.AppSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpamProtection @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dao: SpamMetadataDao
) {
    private val model: OfflineSpamModel? by lazy {
        val loaded = runCatching { context.assets.open("spam/uci-fsp1.bin").use(OfflineSpamModel::load) }.getOrNull()
        if (loaded == null) Log.w("FlowSpam", "Local model unavailable")
        loaded
    }

    internal suspend fun warns(id: String, time: Long): Boolean = dao.find(id, time)?.showWarning == true

    internal suspend fun inspect(
        id: String,
        time: Long,
        threadId: String,
        sender: String,
        body: String,
        settings: AppSettings,
        blocked: Boolean,
        allowed: Boolean
    ) {
        if (!settings.spamProtection || blocked || body.isBlank() || time <= 0L) return
        try {
            withTimeoutOrNull(150) {
                val key = senderKey(sender)
                val feedback = if (key.isEmpty()) emptyList() else dao.recentFeedback(key, time - FEEDBACK_WINDOW)
                val result = SpamClassifier.assess(
                    body = body,
                    sensitivity = settings.spamSensitivity,
                    allowed = allowed,
                    priorReports = feedback.count { it == SpamMetadata.REPORTED },
                    priorCorrections = feedback.count { it == SpamMetadata.RESTORED },
                    replied = hasSmsReply(threadId),
                    model = model?.evaluate(body)
                )
                if (result.risk != SpamRisk.LOW) {
                    dao.insertAssessment(
                        SpamMetadata(
                            id, time, threadId, key, result.category.name, result.risk.name,
                            result.indicators.joinToString(",") { it.name }, result.ruleVersion,
                            result.modelVersion, System.currentTimeMillis(), result.warn
                        )
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Log.w("FlowSpam", "Local message assessment failed")
        }
    }

    internal suspend fun feedback(id: String, time: Long, threadId: String, sender: String, report: Boolean) {
        withContext(Dispatchers.IO) {
            dao.recordFeedback(
                SpamMetadata(
                    id, time, threadId, senderKey(sender), SpamCategory.UNKNOWN.name, SpamRisk.UNCERTAIN.name,
                    "", 0, null, System.currentTimeMillis(), false,
                    if (report) SpamMetadata.REPORTED else SpamMetadata.RESTORED
                )
            )
        }
    }

    private fun hasSmsReply(threadId: String): Boolean = runCatching {
        context.contentResolver.query(
            Telephony.Sms.Sent.CONTENT_URI, arrayOf(Telephony.Sms._ID),
            "thread_id = ?", arrayOf(threadId), null
        )?.use { it.moveToFirst() } ?: false
    }.getOrDefault(false)

    private fun senderKey(sender: String): String {
        val key = BlockAddress.key(sender, BlockAddress.region(context))
        if (key.isBlank() || key == "unknown") return ""
        val bytes = MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
        return android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
    }

    private companion object {
        const val FEEDBACK_WINDOW = 90L * 24 * 60 * 60 * 1_000
    }
}
