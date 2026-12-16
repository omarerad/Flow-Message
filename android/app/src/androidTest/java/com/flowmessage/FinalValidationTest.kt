package com.flowmessage

import android.content.ContentValues
import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FinalValidationTest {

    @Test
    fun validatePaginationCorrectnessAcrossTiers(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val repo = (context as FlowMessageApp).smsRepository
        val resolver = context.contentResolver
        val testAddr = "+15559990001"
        val tid = findThreadId(resolver, testAddr) ?: testAddr

        val allMsgs = repo.getMessagesForThread(tid, forceRefresh = true)
        assertTrue("Expected >= 5000 messages in test thread, got ${allMsgs.size}", allMsgs.size >= 5_000)

        // Check chronological ordering of repository output and inverted UI list
        for (i in 1 until allMsgs.size) {
            assertTrue(
                "Messages not chronologically ordered at $i",
                allMsgs[i].dateTimestamp >= allMsgs[i - 1].dateTimestamp
            )
        }

        // Simulate 150-item sliding pagination on 500, 1000, and 5000-message slices
        for (tier in listOf(500, 1_000, 5_000)) {
            val inverted = allMsgs.takeLast(tier).asReversed()
            var visibleLimit = 150
            val collected = mutableListOf<String>()
            var prevEnd = 0
            while (prevEnd < inverted.size) {
                val window = inverted.subList(0, minOf(visibleLimit, inverted.size))
                val newItems = window.subList(prevEnd, window.size)
                collected.addAll(newItems.map { it.id })
                prevEnd = window.size
                if (visibleLimit >= inverted.size) break
                visibleLimit = minOf(visibleLimit + 150, inverted.size)
            }
            assertEquals("Tier $tier missing items", tier, collected.size)
            assertEquals("Tier $tier duplicate items", tier, collected.toSet().size)
            Log.i("FinalValidation", "PAGINATION tier=$tier unique=${collected.size} ok=true")
        }

        // Verify newly received message appears at index 0 of inverted list
        val marker = "PaginationNew_${System.currentTimeMillis()}"
        resolver.insert(
            Uri.parse("content://sms"),
            ContentValues().apply {
                put("address", testAddr)
                put("body", marker)
                put("date", System.currentTimeMillis() + 60_000L)
                put("read", 0)
                put("type", 1)
                put("seen", 1)
            }
        )
        val updated = repo.getMessagesForThread(tid, forceRefresh = true)
        assertEquals("Newly received message should be newest", marker, updated.last().text)
        Log.i("FinalValidation", "PAGINATION_NEW_MSG ok=true total=${updated.size}")
        Unit
    }

    @Test
    fun applyThemeSettingsFromArgs(): Unit = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val styleId = args.getString("style") ?: SurfaceStyle.BLUR.id
        val themeId = args.getString("themeMode") ?: ThemeMode.DARK.id
        val wallpaper = args.getString("wallpaper")?.toBooleanStrictOrNull() ?: true
        val glassEnabled = args.getString("glass")?.toBooleanStrict()
        val glassStyle = args.getString("glassStyle")?.let { name ->
            LiquidGlassStyle.entries.first { it.name.equals(name, ignoreCase = true) }
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val app = context as FlowMessageApp
        app.settingsRepository.updateSettings { s ->
            s.copy(
                style = SurfaceStyle.fromId(styleId),
                themeMode = ThemeMode.fromId(themeId),
                wallpaperBackground = wallpaper,
                liquidGlassEnabled = glassEnabled ?: s.liquidGlassEnabled,
                liquidGlassStyle = glassStyle ?: s.liquidGlassStyle
            )
        }
        Log.i("FinalValidation", "THEME_APPLIED style=$styleId theme=$themeId wallpaper=$wallpaper")
        Unit
    }

    private fun findThreadId(resolver: android.content.ContentResolver, addr: String): String? {
        resolver.query(Uri.parse("content://sms"), arrayOf("thread_id"), "address = ?", arrayOf(addr), "date DESC")?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }
}
