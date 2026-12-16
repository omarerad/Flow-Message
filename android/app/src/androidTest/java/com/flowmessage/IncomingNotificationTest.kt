package com.flowmessage

import android.app.Notification
import android.app.NotificationManager
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.system.NotificationHelper
import com.flowmessage.system.SmsReceiver
import com.flowmessage.system.flowPrivacy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IncomingNotificationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val manager = context.getSystemService(NotificationManager::class.java)

    @Test fun scheduledChannelUsesIncomingDefaultsAndPreservesExistingChoices() {
        val id = NotificationHelper.SCHEDULED_CHANNEL_ID
        val before = manager.getNotificationChannel(id)
        NotificationHelper.createNotificationChannels(context)
        val scheduled = requireNotNull(manager.getNotificationChannel(id))
        if (before != null) {
            assertEquals(before.importance, scheduled.importance)
            assertEquals(before.sound, scheduled.sound)
            assertEquals(before.shouldVibrate(), scheduled.shouldVibrate())
            assertArrayEquals(before.vibrationPattern, scheduled.vibrationPattern)
            return
        }
        assertEquals(NotificationManager.IMPORTANCE_HIGH, scheduled.importance)
        assertEquals(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI, scheduled.sound)
        assertEquals(android.media.AudioAttributes.USAGE_NOTIFICATION, scheduled.audioAttributes.usage)
        assertTrue(scheduled.shouldVibrate())
        assertArrayEquals(NotificationHelper.DEFAULT_VIBRATION_PATTERN, scheduled.vibrationPattern)
        assertEquals(NotificationHelper.DEFAULT_SETTINGS_GROUP_ID, scheduled.group)
        assertFalse(scheduled.canBypassDnd())
    }

    @Test fun channelRefreshPreservesSystemChoices() {
        val before = NotificationHelper.getNotificationDiagnostics(context)
        assumeTrue(before.channelExists)
        NotificationHelper.createNotificationChannels(context)
        val after = NotificationHelper.getNotificationDiagnostics(context)
        assertEquals(before.channelId, after.channelId)
        assertEquals(before.channelSoundUri, after.channelSoundUri)
        assertEquals(before.channelImportance, after.channelImportance)
        assertEquals(before.channelVibrationPattern, after.channelVibrationPattern)
        assertEquals(before.groupBlocked, after.groupBlocked)
        assertNull(after.oemBanners)
    }

    @Test fun testAlertRespectsDisabledPosting() {
        assumeTrue(!manager.areNotificationsEnabled())
        assertFalse(NotificationHelper.postTest(context))
        assertTrue(manager.activeNotifications.none { it.tag == "notification_test" })
    }

    private fun posted(tag: String, predicate: (Notification) -> Boolean): Notification {
        val end = SystemClock.elapsedRealtime() + 4000
        do {
            manager.activeNotifications.firstOrNull { it.tag == tag && predicate(it.notification) }
                ?.let { return it.notification }
            SystemClock.sleep(40)
        } while (SystemClock.elapsedRealtime() < end)
        error("Expected notification did not appear")
    }

    @Test fun smsReplacementAndMmsCompletionUseOnePrivateRecord() {
        assumeTrue(manager.areNotificationsEnabled())
        val thread = "qa-notification"
        val tag = "conversation_$thread"
        val policy = runBlocking { withTimeout(3000) { context.flowPrivacy().state.first { it.ready } } }
        assumeTrue(policy.allowNotificationAction(thread))
        val sender = "2025550190"
        try {
            SmsReceiver.showNotificationDirectly(context, thread, sender, sender, "Example", "qa")
            val first = posted(tag) { it.category == Notification.CATEGORY_MESSAGE }
            assertEquals(Notification.VISIBILITY_PRIVATE, first.visibility)
            assertNotNull(first.publicVersion)
            assertTrue(first.publicVersion.actions.isNullOrEmpty())
            assertTrue(first.actions.any { !it.remoteInputs.isNullOrEmpty() })
            assertEquals(0, first.flags and Notification.FLAG_ONLY_ALERT_ONCE)
            SmsReceiver.showNotificationDirectly(context, thread, sender, sender, "Second", "qa2")
            val next = posted(tag) { it.extras.getParcelableArray(Notification.EXTRA_MESSAGES)?.size == 2 }
            assertEquals(0, next.flags and Notification.FLAG_ONLY_ALERT_ONCE)
            fun mms(status: MmsRetrievalStatus) = NotificationHelper.showIncomingMmsNotification(
                context, thread, sender, "qa", "Example", null, emptyList(), status,
                System.currentTimeMillis(), silent = false, lockScreenPublic = false
            )
            mms(MmsRetrievalStatus.PENDING)
            posted(tag) { it.extras.getString("pending_mms") == "qa" }
            mms(MmsRetrievalStatus.SUCCESS)
            val update = posted(tag) { it.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0 }
            assertEquals(Notification.VISIBILITY_SECRET, update.visibility)
            assertEquals(1, manager.activeNotifications.count { it.tag == tag })
        } finally {
            manager.activeNotifications.filter { it.tag == tag }.forEach { manager.cancel(tag, it.id) }
            SmsReceiver.clearThreadHistory(thread)
            NotificationHelper.updateGroupSummary(context, manager)
        }
    }
}
