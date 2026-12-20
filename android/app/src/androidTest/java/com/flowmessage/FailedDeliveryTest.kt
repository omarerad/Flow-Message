package com.flowmessage

import android.content.Intent
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.flowmessage.data.repository.impl.retryFailedSms
import androidx.test.filters.SdkSuppress
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.model.*
import com.flowmessage.ui.components.MessageBubble
import com.flowmessage.ui.theme.FlowMessagesTheme
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FailedDeliveryTest {
    @Test
    @SdkSuppress(minSdkVersion = 29)
    fun retryClaimsExistingRowOnce() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        SQLiteDatabase.create(null).use { db ->
            db.execSQL("CREATE TABLE sms (_id INTEGER PRIMARY KEY, address TEXT, body TEXT, type INTEGER, status INTEGER, error_code INTEGER, sub_id INTEGER)")
            db.execSQL("INSERT INTO sms VALUES (17, 'demo', 'Test', 5, 64, 1, 1)")
            val provider = object : ContentProvider() {
                override fun onCreate() = true
                override fun getType(uri: Uri): String? = null
                override fun insert(uri: Uri, values: ContentValues?): Uri = error("Unexpected duplicate")
                override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = error("Unexpected deletion")
                override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                    args: Array<out String>?, sort: String?): android.database.Cursor? = null
                override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) =
                    db.update("sms", values, selection, args)
            }
            provider.attachInfo(context, ProviderInfo().apply { authority = "sms" })
            val resolver = ContentResolver.wrap(provider)
            val failed = Message("msg_17", MessageSender.ME, "Test", "12:00", status = MessageStatus.FAILED)
            assertEquals("17", resolver.retryFailedSms(failed, "demo", 1).lastPathSegment)
            assertTrue(runCatching { resolver.retryFailedSms(failed, "demo", 1) }.isFailure)
            db.rawQuery("SELECT _id, type, body FROM sms", null).use {
                assertEquals(1, it.count)
                assertTrue(it.moveToFirst())
                assertEquals(17, it.getInt(0))
                assertEquals(4, it.getInt(1))
                assertEquals("Test", it.getString(2))
            }
        }
    }

    @Test fun failedBubbleAndFooterBothRequestOptions() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val context = inst.targetContext
        val activity = inst.startActivitySync(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
        var root: RootForTest? = null
        var taps = 0
        val settings = AppSettings()
        val label = context.getString(R.string.check_options)
        fun nodes(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::nodes)
        try {
            inst.runOnMainSync {
                activity.setContent {
                    root = LocalView.current as RootForTest
                    FlowMessagesTheme(settings) {
                        MessageBubble(
                            message = Message("test", MessageSender.ME, "Test", "12:00", status = MessageStatus.FAILED),
                            dateFormat = settings.dateFormat, use24HourTime = true, smartMessaging = false,
                            showLinkPreviews = false, deliveryReportsEnabled = false, bubbleTextSizeSp = 15,
                            onFailedOptions = { taps++ }
                        )
                    }
                }
            }
            val deadline = SystemClock.uptimeMillis() + 6000
            while (taps == 0 && SystemClock.uptimeMillis() < deadline) {
                inst.runOnMainSync {
                    val tree = root?.semanticsOwner?.unmergedRootSemanticsNode ?: return@runOnMainSync
                    val buttons = nodes(tree).filter { it.config.getOrNull(SemanticsActions.OnClick)?.label == context.getString(R.string.check_options) }
                    if (buttons.isEmpty()) return@runOnMainSync
                    val button = buttons.single()
                    assertTrue(nodes(button).any { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true })
                    assertTrue(button.config[SemanticsActions.OnClick].action!!.invoke())
                    assertEquals(1, taps)
                    val bubble = nodes(tree).single { node ->
                        node.config.getOrNull(SemanticsActions.OnLongClick) != null &&
                            nodes(node).any { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Test" } == true }
                    }
                    assertTrue(bubble.config[SemanticsActions.OnLongClick].action!!.invoke())
                    assertEquals(1, taps)
                    assertTrue(bubble.config[SemanticsActions.OnClick].action!!.invoke())
                }
                if (taps == 0) SystemClock.sleep(50)
            }
            assertEquals(2, taps)
        } finally {
            inst.runOnMainSync { activity.finish() }
        }
    }

    @Test fun bundledHistoryStartsWithFirstStableRelease() {
        val notes = InstrumentationRegistry.getInstrumentation().targetContext.assets
            .open("about/CHANGELOG.md").bufferedReader().use { it.readText() }
        val versions = notes.lines().filter { it.startsWith("## ") }.map { it.removePrefix("## ") }
        assertEquals("1.0.0", versions.last())
        assertTrue(versions.all { it.matches(Regex("""\d+\.\d+\.\d+""")) })
        assertFalse(notes.contains("Initial development baseline"))
    }
}
