package com.flowmessage

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.system.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class VerificationNotificationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val manager = context.getSystemService(NotificationManager::class.java)

    @Test fun sensitiveClipHasNoFormattingOrLostZero() {
        val clip = OtpClipboard.clip("০০-৪৮-২১")
        assertEquals("004821", clip.getItemAt(0).text.toString())
        assertTrue(clip.description.extras!!.getBoolean("android.content.extra.IS_SENSITIVE"))
    }

    @Test fun redactsAndInvalidatesOnlyMatchingNotification() {
        assumeTrue(manager.areNotificationsEnabled())
        val policy = runBlocking { withTimeout(5000) { context.flowPrivacy().state.first { it.ready } } }
        assumeTrue(policy.allowNotificationAction("qa-verification"))
        val threads = listOf("qa-verification", "qa-second")
        fun active() = manager.activeNotifications.filter { it.tag in threads.map { id -> "conversation_$id" } }
        fun awaitCount(count: Int) {
            val end = SystemClock.elapsedRealtime() + 5000
            while (active().size != count && SystemClock.elapsedRealtime() < end) SystemClock.sleep(40)
            assertEquals(count, active().size)
        }
        try {
            threads.forEachIndexed { index, thread ->
                SmsReceiver.showNotificationDirectly(context, thread, "Test", "5551234567",
                    "Your verification code is 00482$index.", index.toString(), allowCode = true)
            }
            awaitCount(2)
            for (item in active()) {
                val notification = item.notification
                assertFalse(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("00482"))
                assertTrue(notification.publicVersion.actions.isNullOrEmpty())
                val action = notification.actions.first()
                assertEquals(context.getString(R.string.chat_copy_code), action.title.toString())
                if (Build.VERSION.SDK_INT >= 31) {
                    assertTrue(action.isAuthenticationRequired)
                    assertTrue(action.actionIntent.isImmutable)
                }
            }
            val stale = active().first { it.tag == "conversation_qa-verification" }.notification.actions.first().actionIntent
            OtpNotification.invalidate(context, threads.first(), setOf("msg_0"))
            awaitCount(1)
            assertEquals("conversation_qa-second", active().single().tag)
            stale.send()
            assertThrows(android.app.PendingIntent.CanceledException::class.java) { stale.send() }
        } finally {
            threads.forEach { OtpNotification.invalidate(context, it) }
        }
    }
}
