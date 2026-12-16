package com.flowmessage

import android.app.Notification
import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.system.SmsReceiver
import com.flowmessage.system.flowPrivacy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivacyNotificationTest {
    @Test
    fun protectedFixturePostsGenericMessageWithoutNotificationActions(): Unit = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext.applicationContext
        val fixtureId = requireNotNull(InstrumentationRegistry.getArguments().getString("fixtureThread"))
        val policy = context.flowPrivacy().state.first { it.ready }
        assertTrue("Lock the synthetic fixture conversation first", policy.isChatLocked(fixtureId))
        val manager = context.getSystemService(NotificationManager::class.java)
        val tag = "conversation_$fixtureId"
        val original = "Your verification code is 381769"
        try {
            SmsReceiver.showNotificationDirectly(
                context, fixtureId, "Private QA contact", "2025550175", original,
                msgId = "qa-only", silent = true
            )
            val posted = manager.activeNotifications.first { it.tag == tag }.notification
            assertEquals("New message in a locked conversation.", posted.extras.getCharSequence(Notification.EXTRA_TEXT))
            assertFalse(posted.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("Private QA contact"))
            assertTrue(posted.actions.isNullOrEmpty())
        } finally {
            manager.activeNotifications.filter { it.tag == tag }.forEach { manager.cancel(tag, it.id) }
        }
    }
}
