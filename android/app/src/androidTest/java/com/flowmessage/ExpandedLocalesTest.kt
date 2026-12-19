package com.flowmessage

import android.content.res.Configuration
import android.graphics.Paint
import android.util.Log
import android.view.View
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.model.AppLanguageOption
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class ExpandedLocalesTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val tags = "tr ru de it pl vi uk th nl ro".split(" ")
    private val counts = listOf(0, 1, 2, 3, 4, 5, 11, 12, 21, 22, 25, 100, 101)
    private val plurals = intArrayOf(R.plurals.unread_message_count, R.plurals.new_message_count,
        R.plurals.privacy_retry_seconds, R.plurals.blocking_exception_count,
        R.plurals.blocking_duplicate_count, R.plurals.blocking_invalid_count,
        R.plurals.blocking_unsupported_count, R.plurals.blocking_apply)

    @Test fun languageSearch() {
        for (entry in AppLanguageOption.entries) {
            if (entry == AppLanguageOption.SYSTEM) continue
            assertTrue(entry.matchesLanguage(entry.label))
            assertTrue(entry.matchesLanguage(entry.tag))
            assertTrue(entry.matchesLanguage(Locale.forLanguageTag(entry.tag).getDisplayLanguage(Locale.ENGLISH)))
        }
        assertTrue(AppLanguageOption.SYSTEM.matchesLanguage("German"))
        assertTrue(AppLanguageOption.GERMAN.matchesLanguage(" dEuTScH "))
        assertFalse(AppLanguageOption.GERMAN.matchesLanguage("Russian"))
    }

    @Test fun compiledResourcesAndPlurals() {
        val paint = Paint()
        for (tag in tags + listOf("ar", "fa")) {
            val locale = Locale.forLanguageTag(tag)
            val res = context.createConfigurationContext(Configuration().apply { setLocale(locale) }).resources
            val rtl = tag in listOf("ar","fa")
            assertEquals(if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR,
                res.configuration.layoutDirection)
            if (rtl) continue
            val label = res.getString(R.string.settings)
            assertNotEquals("Settings", label)
            Log.i("FlowLocaleTest", "$tag Android / Flow " +
                res.getString(android.R.string.cancel) + " / " + res.getString(R.string.cancel) +
                ", " + res.getString(android.R.string.copy) + " / " + res.getString(R.string.copy))
            val sample = res.getString(R.string.incoming_speech, "A%1", "test <>& %s")
            assertTrue(sample.contains("A%1") && sample.contains("test <>& %s"))
            val glyphs = label + AppLanguageOption.entries.single { it.tag == tag }.label + when(tag) {
                "uk" -> "ІіЇїЄєҐґ"
                "tr" -> "İıŞşĞğÇçÖöÜü"
                "ro" -> "ĂăÂâÎîȘșȚț"
                "pl" -> "ąćęłńóśźż"
                "vi" -> "ẩẫậộơưệắềỵ"
                else -> ""
            }
            for (c in glyphs.filter(Char::isLetter)) assertTrue("$tag glyph $c",paint.hasGlyph(c.toString()))
            for (count in counts) {
                for (id in plurals) assertTrue(res.getQuantityString(id,count,count).isNotBlank())
                val noun = res.getQuantityString(R.plurals.unread_message_count,count,count).substringAfterLast(' ')
                val few = count % 10 in 2..4 && count % 100 !in 12..14
                val one = count % 10 == 1 && count % 100 != 11
                val expected = when(tag) {
                    "ru" -> if (one) "сообщение" else if (few) "сообщения" else "сообщений"
                    "uk" -> if (one || few) "повідомлення" else "повідомлень"
                    "pl" -> if (count == 1) "wiadomość" else "wiadomości"
                    "ro" -> if (count == 1) "necitit" else "necitite"
                    else -> continue
                }
                assertEquals("$tag $count",expected,noun)
            }
        }
    }
}
