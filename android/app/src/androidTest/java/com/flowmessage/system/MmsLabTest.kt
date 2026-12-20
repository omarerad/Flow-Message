package com.flowmessage.system

import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.telephony.SubscriptionManager
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.model.*
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking
import org.junit.*
import java.io.File

class MmsLabTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val app = runner.targetContext
    private val entry by lazy { EntryPointAccessors.fromApplication(app, SystemEntryPoint::class.java) }
    private val repo by lazy { entry.mmsProviderRepository() }
    private val ids = mutableListOf<String>()
    private val settings = AppSettings()
    private fun asset(name: String) = runner.context.assets.open("mms/$name").use { it.readBytes() }

    @Before fun setup() {
        Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("mmsLab") == "true")
        check(android.os.Build.HARDWARE in listOf("ranchu", "goldfish"))
        check(NotificationHelper.isDefaultSmsApp(app))
        MmsTransport.scenario = "success"
    }

    @After fun cleanup() {
        MmsTransport.scenario = null
        ids.forEach { repo.deleteMmsMessage(it) }
    }

    private fun await(label: String, condition: () -> Boolean) {
        val deadline = android.os.SystemClock.elapsedRealtime() + 15000
        while (!condition()) {
            check(android.os.SystemClock.elapsedRealtime() < deadline) { "Timeout waiting for $label" }
            Thread.sleep(100)
        }
    }

    private fun attachment(name: String, type: String): PendingAttachment {
        val f = File(app.cacheDir, name).apply { writeBytes(asset(name)) }
        return PendingAttachment(name, Uri.fromFile(f), type, name, f.length())
    }

    private fun send(mode: String, parts: List<PendingAttachment> = emptyList()): String {
        MmsTransport.scenario = mode
        val to = if (mode == "group") listOf("+12025550145", "+12025550147") else listOf("+12025550145")
        val msg = entry.mmsSender().sendMms(to, if (mode == "subject") null else "Lab $mode",
            parts, "✓ lab", settings = settings).getOrThrow()
        val id = requireNotNull(msg.mmsId)
        ids.add(id)
        return id
    }

    private fun terminal(id: String, success: Boolean) {
        val expected = if (success) 2 else 5
        await("provider box $expected") {
            app.contentResolver.query(Uri.parse("content://mms/$id"), arrayOf("msg_box"), null, null, null)
                ?.use { it.moveToFirst() && it.getInt(0) == expected } == true
        }
        val msg = requireNotNull(repo.getMmsMessageById(id))
        check(msg.status == if (success) MessageStatus.SENT else MessageStatus.FAILED)
    }

    @Test fun mediaAndGroup() {
        val parts = listOf(attachment("image.png", "image/png"), attachment("audio.mp3", "audio/mpeg"),
            attachment("video.mp4", "video/mp4"))
        for (part in parts) terminal(send("success", listOf(part)), true)
        val id = send("group", parts)
        terminal(id, true)
        val msg = requireNotNull(repo.getMmsMessageById(id))
        check(msg.subject == "✓ lab" && msg.attachments.size == 3 && msg.groupRecipients.size == 2)
        for (a in msg.attachments) {
            val bytes = asset(requireNotNull(a.fileName))
            check(app.contentResolver.openInputStream(Uri.parse(a.uri))!!.use { it.readBytes() }.contentEquals(bytes))
            check(app.contentResolver.openInputStream(Uri.parse("content://mms/part/${a.id}"))!!
                .use { it.readBytes() }.contentEquals(bytes))
        }
    }

    @Test fun subjectOnly() = terminal(send("subject"), true)

    @Test fun boundedRetry() {
        terminal(send("retry"), true)
        terminal(send("alwaysretry"), false)
    }

    @Test fun failures() {
        for ((mode, reason) in mapOf("reject" to "rejected", "invalid" to "Invalid", "wrong" to "Invalid",
            "large" to "413", "disconnect" to "I/O", "timeout" to "I/O")) {
            val id = send(mode)
            terminal(id, false)
            await(mode) { repo.getLocalState(id).errorReason?.contains(reason) == true }
        }
    }

    @Test fun oversize() {
        val result = entry.mmsSender().sendMms(listOf("+12025550145"), null,
            listOf(attachment("audio.mp3", "audio/mpeg")), settings = settings.copy(mmsMaxSizeKb = 1))
        check(result.exceptionOrNull()?.message?.contains("exceeds limit") == true)
    }

    @Test fun missingCallbackAndLateSuccess() = runBlocking {
        val id = send("lost")
        val path = app.getSharedPreferences("mms_attempts", 0).getString(id, null)
        val intent = Intent(MmsTransferReceiver.ACTION_MMS_SENT)
            .putExtra(MmsTransferReceiver.EXTRA_MMS_ID, id)
            .putExtra(MmsTransferReceiver.EXTRA_PDU_PATH, path)
        await("work deadline") { repo.getLocalState(id).errorReason?.contains("timed out") == true }
        MmsTransferReceiver().complete(app, intent, android.app.Activity.RESULT_OK)
        terminal(id, false)
        check(!File(requireNotNull(path)).exists())
    }

    @Test fun incomingRetryAndDuplicate() = runBlocking {
        val sub = SubscriptionManager.getDefaultSmsSubscriptionId()
        val notification = asset("notification.pdu")
        val receiver = MmsReceiver()
        fun rows() = app.contentResolver.query(Uri.parse("content://mms"), arrayOf("_id"),
            "ct_l = ?", arrayOf("http://mmsc.invalid/lab"), null)!!.use {
            buildList { while (it.moveToNext()) add(it.getString(0)) }
        }
        check(rows().isEmpty())
        MmsTransport.scenario = "invalid"
        receiver.handleIncomingMmsNotification(app, notification, sub)
        val id = rows().single()
        ids.add(id)
        await("invalid retrieve") { repo.getLocalState(id).status == MmsRetrievalStatus.FAILED }
        MmsTransport.scenario = "success"
        entry.mmsSender().retrieveMms(id, sub).getOrThrow()
        await("download") { repo.getLocalState(id).status == MmsRetrievalStatus.SUCCESS }
        receiver.handleIncomingMmsNotification(app, notification, sub)
        check(rows() == listOf(id))
        val message = requireNotNull(repo.getMmsMessageById(id))
        check(message.text == "MMS lab receipt" && message.subject == "Inbox lab")
        check(message.attachments.single().sizeBytes == asset("image.png").size.toLong())
        val tag = "conversation_${repo.getLocalState(id).threadId}"
        val nm = app.getSystemService(NotificationManager::class.java)
        await("notification") {
            nm.activeNotifications.any {
                it.tag == tag && it.notification.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)
                    ?.contains("MMS lab receipt") == true
            }
        }
        val posted = nm.activeNotifications.first { it.tag == tag }
        if (InstrumentationRegistry.getArguments().getString("inspectChat") == "true") {
            val chat = Intent(app, com.flowmessage.MainActivity::class.java)
                .putExtra("threadId", repo.getLocalState(id).threadId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val activity = runner.startActivitySync(chat)
            try {
                await("chat") { SmsForegroundState.activeConversationId == repo.getLocalState(id).threadId }
                Thread.sleep(45000) // Optional visual inspection window for ARTEMIS.
            } finally {
                runner.runOnMainSync { activity.finish() }
            }
        }
        nm.cancel(tag, posted.id)
    }
}
