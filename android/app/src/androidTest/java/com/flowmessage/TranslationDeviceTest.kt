package com.flowmessage

import com.flowmessage.translation.*
import com.flowmessage.data.model.TranslationOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Uses only explicitly installed packs. Pass fetchPacks=yes on a test emulator to install missing packs over Wi-Fi. */
class TranslationDeviceTest {
    @Test fun greeting() = runBlocking {
        Packs.refresh()
        assumeTrue("bn" in Packs.installed.value)
        val session = TranslationSession(Packs.engine, Packs::missing)
        for (sample in listOf("hi", "Hi", "hi!", "hi 😊")) {
            val draft = Original("draft", sample)
            assertEquals("en", session.sourceFor(draft))
            val preview = session.run(draft, "bn", draft = true) as Outcome.Ready
            assertEquals(sample.replaceFirst("hi", "হাই", ignoreCase = true), preview.result.text)
        }
        val key = Original("synthetic", "Hi")
        val auto = session.run(key, "bn", auto = TranslationOptions(enabled = true))
        assertEquals("হাই", (auto as Outcome.Ready).result.text)
        assertEquals(auto, session.run(key, "bn", "en"))
        session.clear()
        assertEquals(auto, session.run(key, "bn", "en"))
    }

    @Test fun languageCoverage() = runBlocking {
        Packs.languages.forEach { assertEquals(it, Packs.engine.language(it)) }
        assertEquals("zh", Packs.engine.language("zh-Hant-TW"))
        assertNull(Packs.engine.language("und"))
    }

    // Synthetic inputs only. Expected language is never supplied to the automatic path.
    @Test fun shortMessages() = runBlocking {
        val groups = mapOf(
            "en" to "hi|Hello|Hey|Thanks|Good night|Yes|No|Fine|Bye|How are you?",
            "es" to "Hola|Gracias|Buenos días|¿Cómo estás?",
            "fr" to "Bonjour|Merci|Salut|Ça va ?",
            "de" to "Hallo|Danke|Guten Morgen",
            "pt" to "Olá|Obrigado|Boa noite",
            "bn" to "হাই|ধন্যবাদ|কেমন আছো?",
            "hi" to "नमस्ते|धन्यवाद|कैसे हो?",
            "ar" to "مرحبا|شكرا|كيف حالك؟",
            "ja" to "こんにちは|ありがとう|おはよう",
            "ko" to "안녕|감사합니다|잘 지내?",
            "zh" to "你好|谢谢|早上好",
            "tr" to "Merhaba|Teşekkürler|Günaydın",
            "id" to "Halo|Terima kasih|Apa kabar?",
            "ru" to "Привет|Спасибо|Доброе утро"
        )
        Packs.refresh()
        val auto = TranslationOptions(enabled = true, automatic = true)
        val session = TranslationSession(Packs.engine, Packs::missing)
        val wrong = mutableListOf<String>()
        var tested = 0
        var translated = 0
        Packs.retain()
        try {
            for ((expected, samples) in groups) {
                val target = if (expected == "en") "bn" else "en"
                if (Packs.missing(setOf(expected, target)).isNotEmpty()) continue
                for (sample in samples.split('|')) {
                    val key = Original("fixture-${tested++}", sample)
                    val best = Packs.engine.candidates(analyze(sample).sample(sample)).maxByOrNull { it.confidence }
                    val result = session.run(key, target, auto = auto)
                    val ready = (result as? Outcome.Ready)?.result
                    val status = ready?.source ?: result.javaClass.simpleName
                    println("ShortCheck|$expected|$sample|${best?.code}|${best?.confidence}|$status|${ready?.text.orEmpty()}")
                    if (sample == "হাই") assertEquals("Hi", ready?.text)
                    if (sample == "How are you?") assertFalse(ready?.text?.endsWith("??") == true)
                    if (ready != null) {
                        translated++
                        if (ready.source != expected) wrong.add(sample)
                        assertEquals(target, ready.target)
                        assertTrue(ready.text.isNotBlank() && ready.text != sample)
                        assertEquals(ready, session[key])
                    } else {
                        assertNull(session[key])
                        assertNotEquals(Outcome.Failed, result)
                    }
                }
            }
            for (sample in listOf("HI", "ATM", "GM", "LOL", "BRB", "K", "OK")) {
                assertEquals(sample, Outcome.Unknown, session.run(Original("abbr", sample), "bn", auto = auto))
            }
            assumeTrue(tested > 0)
            assertTrue("No translations for $tested samples", translated > 0)
            assertTrue("Wrong automatic sources $wrong", wrong.isEmpty())
        } finally { Packs.release() }
    }

    @Test fun roundTrips() = runBlocking {
        val samples = mapOf(
            "en" to "When are you coming home for dinner tonight?",
            "es" to "¿A qué hora llegas a casa esta noche?",
            "fr" to "Quand rentres-tu à la maison ce soir ?",
            "bn" to "তুমি আজ রাতে কখন বাড়িতে আসবে?",
            "de" to "Wann kommst du heute Abend nach Hause?",
            "ar" to "متى ستعود إلى المنزل هذا المساء؟",
            "hi" to "आज शाम तुम घर कब आ रहे हो?",
            "pt" to "Quando você volta para casa esta noite?",
            "ja" to "今晩は何時に家に帰りますか？",
            "ko" to "오늘 저녁에 언제 집에 오니?",
            "zh" to "你今晚什么时候回家？",
            "tr" to "Bu akşam eve ne zaman geliyorsun?",
            "id" to "Kapan kamu pulang malam ini?",
            "ru" to "Когда ты вернёшься домой сегодня вечером?"
        )
        Packs.refresh()
        if (androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("fetchPacks") == "yes") {
            for (code in Packs.missing(samples.keys)) {
                val ok = kotlinx.coroutines.withTimeoutOrNull(90000) {
                    Packs.change(setOf(code), false, true).await()
                }
                println("pack $code $ok")
                if (ok != true) break
            }
        }
        val pairs = samples.keys.drop(1).map { "en" to it } +
            listOf("es" to "fr", "de" to "es", "bn" to "hi", "ar" to "fr")
        Packs.retain()
        try {
            var count = 0
            for ((from, to) in pairs + pairs.map { it.second to it.first }) {
                if (Packs.missing(setOf(from, to)).isNotEmpty()) continue
                val input = samples.getValue(from)
                val result = TranslationSession(Packs.engine, Packs::missing)
                    .run(Original("sample", input), to, from)
                assertTrue("$from to $to", result is Outcome.Ready && result.result.text != input)
                count++
            }
            println("Verified $count directions")
            assumeTrue(count > 0)
        } finally { Packs.release() }
    }
    private fun verify(from: String, to: String, input: String) = runBlocking {
        Packs.refresh()
        assumeTrue(Packs.missing(setOf(from, to)).isEmpty())
        Packs.retain()
        try {
            assertTrue(Packs.engine.identify(input) == from)
            val result = Packs.engine.translate(input, from, to)
            assertTrue(result.isNotBlank() && result != input)
        } finally { Packs.release() }
    }

    @Test fun spanish() = verify("es", "en", "¿A qué hora vas a venir a casa para cenar con nosotros esta noche?")
    @Test fun bengali() = verify("bn", "en", "তুমি আজ রাতে কখন আমাদের বাড়িতে খেতে আসবে?")
    @Test fun english() = verify("en", "bn", "When are you coming home for dinner with us this evening?")
    @Test fun japanese() = verify("ja", "en", "今晩は何時に家に帰って一緒に夕食を食べますか？")
    @Test fun pivot() = verify("ja", "bn", "明日の朝は何時に駅で待ち合わせをしましょうか？")
}
