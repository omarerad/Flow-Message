package com.flowmessage

import android.telephony.SmsMessage
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.local.AppDatabase
import com.flowmessage.data.local.SmsReplyEvidence
import com.flowmessage.data.local.SmsReplyEvidenceDao
import com.flowmessage.data.local.SmsReplyOverride
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.ThemeMode
import com.flowmessage.ui.screens.chat.OneWayComposer
import com.flowmessage.ui.theme.FlowMessagesTheme
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReplyEvidenceTest {
    @Test
    fun lockedComposerRendersAsNonEditableAcrossThemes() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = try {
            instrumentation.uiAutomation
        } catch (unavailable: IllegalStateException) {
            assumeNoException("The device could not register its accessibility automation service", unavailable)
            return
        }
        val variants = listOf(
            AppSettings(themeMode = ThemeMode.LIGHT),
            AppSettings(themeMode = ThemeMode.DARK),
            AppSettings(style = SurfaceStyle.BLUR),
            AppSettings(style = SurfaceStyle.FROSTED_BLUR),
            AppSettings(style = SurfaceStyle.RETRO),
            AppSettings(style = SurfaceStyle.BLUR, liquidGlassEnabled = true, liquidGlassStyle = LiquidGlassStyle.CLEAR),
            AppSettings(style = SurfaceStyle.BLUR, liquidGlassEnabled = true, liquidGlassStyle = LiquidGlassStyle.ACCENTED)
        )
        val settings = mutableStateOf(variants.first())
        val caption = "Replies aren't available for this sender"
        val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
        try {
            val component = "${instrumentation.targetContext.packageName}/${MainActivity::class.java.name}"
            val launched = automation.executeShellCommand("am start -W -n $component")
            ParcelFileDescriptor.AutoCloseInputStream(launched).use { it.readBytes() }
            val activity = requireNotNull(instrumentation.waitForMonitorWithTimeout(monitor, 8_000)) {
                "Test activity did not reach the foreground"
            } as MainActivity
            try {
                instrumentation.runOnMainSync {
                    activity.setContent {
                        FlowMessagesTheme(settings.value) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                                OneWayComposer()
                            }
                        }
                    }
                }
                for (variant in variants) {
                    instrumentation.runOnMainSync { settings.value = variant }
                    val deadline = SystemClock.uptimeMillis() + 3_000
                    var found = false
                    var activePackage: CharSequence? = null
                    var matchingStates = emptyList<String>()
                    while (!found && SystemClock.uptimeMillis() < deadline) {
                        val root = automation.rootInActiveWindow
                        activePackage = root?.packageName
                        val matches = root?.let { matchingComposerNodes(it, caption) }.orEmpty()
                        matchingStates = matches.map { "enabled=${it.isEnabled}, editable=${it.isEditable}" }
                        found = matches.any { !it.isEnabled && !it.isEditable }
                        if (!found) SystemClock.sleep(80)
                    }
                    assertTrue(
                        "Expected a disabled composer for ${variant.themeMode}/${variant.style}. " +
                            "Active package: $activePackage. Matching nodes: $matchingStates",
                        found
                    )
                }
            } finally {
                instrumentation.runOnMainSync { activity.finish() }
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun matchingComposerNodes(root: AccessibilityNodeInfo, caption: String): List<AccessibilityNodeInfo> =
        buildList {
            val pending = ArrayDeque<AccessibilityNodeInfo>()
            pending.add(root)
            while (pending.isNotEmpty()) {
                val node = pending.removeFirst()
                if (node.text?.toString() == caption || node.contentDescription?.toString() == caption) add(node)
                repeat(node.childCount) { index -> node.getChild(index)?.let(pending::addLast) }
            }
        }

    @Test
    fun androidDecodesTheReplyPathBitFromSmsDeliver() {
        fun decode(firstOctet: Int): SmsMessage = requireNotNull(SmsMessage.createFromPdu(
            byteArrayOf(0, firstOctet.toByte(), 4, 0x81.toByte(), 0x24, 0x24, 0, 0, 0x62, 0x21, 0x50, 0, 0, 0, 0, 1, 0x41),
            "3gpp"
        ))

        val absent = decode(0x04)
        val present = decode(0x84)
        assertEquals("4242", present.originatingAddress)
        assertEquals("A", present.messageBody)
        assertFalse(absent.isReplyPathPresent)
        assertTrue(present.isReplyPathPresent)
        assertNull(SmsMessage.createFromPdu(byteArrayOf(0), "3gpp"))
    }

    @Test
    fun evidenceDeduplicationAndOverrideSurviveDatabaseReopen(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "reply-evidence-test-${UUID.randomUUID()}.db"
        suspend fun withDatabase(block: suspend (SmsReplyEvidenceDao) -> Unit) {
            val database = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            try {
                block(database.smsReplyEvidenceDao())
            } finally {
                database.close()
            }
        }
        val evidence = SmsReplyEvidence("msg_1", "12", "4242", 100, "fixture", false)
        try {
            withDatabase { dao ->
                dao.putEvidence(evidence)
                dao.putEvidence(evidence.copy(replyPathPresent = true))
                dao.enableReplies(SmsReplyOverride("12", "4242"))
            }
            withDatabase { dao ->
                assertEquals(evidence.copy(replyPathPresent = true), dao.observeEvidence("msg_1").first())
                assertTrue(dao.observeOverride("12", "4242").first())
                assertFalse(dao.observeOverride("12", "2424").first())
                dao.resetOverride("12", "4242")
                dao.deleteEvidence(listOf("msg_1"))
            }
            withDatabase { dao ->
                assertFalse(dao.observeOverride("12", "4242").first())
                assertNull(dao.observeEvidence("msg_1").first())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
