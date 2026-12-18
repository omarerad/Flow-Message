package com.flowmessage.translation

import com.flowmessage.data.model.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class TranslationSessionTest {
    @Test fun installedDestinationsExcludeTheOriginalLanguage() {
        assertEquals(listOf("en"), availableTranslations(setOf("bn"), "bn"))
        assertEquals(listOf("bn"), availableTranslations(setOf("bn"), "en"))
        assertEquals(setOf("fr", "en"), availableTranslations(setOf("fr", "bn"), "bn").toSet())
        assertTrue(availableTranslations(emptySet(), "en").isEmpty())
    }

    private class Fake : TranslationEngine {
        var calls = 0
        override suspend fun identify(text: String) = "es"
        override suspend fun translate(text: String, from: String, to: String): String {
            calls++
            yield()
            return "Hello"
        }
    }

    @Test fun duplicateAndCorrectedRequests() = runBlocking {
        val engine = Fake()
        val session = TranslationSession(engine) { emptySet() }
        val key = Original("sms:1", "Hola")
        List(5) { async { session.run(key, "en") } }.awaitAll()
        assertEquals(1, engine.calls)
        session.toggle(key)
        assertTrue(session[key]!!.original)
        session.run(key, "en", "pt")
        assertEquals("pt", session[key]!!.source)
        session.clear()
        assertNull(session[key])
    }

    @Test fun boundedCacheAndRemoval() = runBlocking {
        val engine = Fake()
        val session = TranslationSession(engine) { emptySet() }
        for (i in 0..150) session.run(Original("sms:$i", "Hola"), "en")
        assertNull(session[Original("sms:0", "Hola")])
        assertNotNull(session[Original("sms:150", "Hola")])
        session.retain(emptyList())
        assertNull(session[Original("sms:150", "Hola")])
    }

    @Test fun manualDestinationSurvivesAutomaticTranslation() = runBlocking {
        val engine = Fake()
        val session = TranslationSession(engine) { emptySet() }
        val key = Original("sms:1", "Hola")
        session.run(key, "en")
        session.run(key, "fr")
        assertEquals(2, engine.calls)
        assertEquals("fr", session[key]?.target)
        session.toggle(key)
        session.run(key, "en", auto = TranslationOptions(enabled = true))
        assertEquals("fr", session[key]?.target)
        assertTrue(session[key]!!.original)
        session.run(key, "fr")
        assertFalse(session[key]!!.original)
        assertEquals(2, engine.calls)
    }

    @Test fun ambiguousDraftRequiresSelection() = runBlocking {
        val engine = object : TranslationEngine {
            override suspend fun identify(text: String): String? = null
            override suspend fun translate(text: String, from: String, to: String) = "$from-$to"
        }
        val session = TranslationSession(engine) { emptySet() }
        val key = Original("draft", "Hello")
        assertEquals(Outcome.Unknown, session.run(key, "bn", draft = true))
        assertEquals(Outcome.Unknown, session.run(key, "bn", auto = TranslationOptions(enabled = true)))
        val explicit = session.run(key, "bn", source = "fr", draft = true) as Outcome.Ready
        assertEquals("fr-bn", explicit.result.text)
    }

    @Test fun reviewedGreetingOnly() = runBlocking {
        val engine = Fake()
        val session = TranslationSession(engine) { emptySet() }
        for (text in listOf("hi", "hi!", "Hi", "Hi!", " Hi 😊", "Hi\n")) {
            val value = session.run(Original("1", text), "bn", "en") as Outcome.Ready
            assertEquals(text.replace("Hi", "হাই", ignoreCase = true), value.result.text)
        }
        assertEquals(0, engine.calls)
        for (text in listOf("High", "Higher", "Highway", "This", "History", "His", "A high price",
            "Hi John, how are you?", "HI", "a@hi.com", "https://hi.test", "Hi 123")) {
            assertNull(correction(text, analyze(text), "bn", "en"))
        }
        assertNull(correction("Hi", analyze("Hi"), "fr", "en"))
        assertNull(correction("Hi", analyze("Hi"), "bn", "de"))
    }

    @Test fun restoresTerminalPunctuationOnce() = runBlocking {
        val engine = object : TranslationEngine {
            override suspend fun identify(text: String) = "es"
            override suspend fun translate(text: String, from: String, to: String) = "How are you?"
        }
        val session = TranslationSession(engine) { emptySet() }
        for (suffix in listOf("?", "??", "? 😊", "?\n")) {
            val result = session.run(Original("1", "Cómo estás$suffix"), "en") as Outcome.Ready
            assertEquals("How are you$suffix", result.result.text)
        }
    }

    @Test fun preservation() = runBlocking {
        val session = TranslationSession(Fake()) { emptySet() }
        for (token in listOf("482910", "+8801712345678", "test@example.com",
            "https://example.com/test?a=123", "$125.50", "ABX-19283", "001245", "10:30 AM",
            "BDT 1,250.00", "TXN783921", "@user", "#tag", "/tmp/data", "😊❤️😂", "app://a/b",
            "2026-11-12", "+1 (202) 555-0192", "١٢٣٤٥")) {
            val text = "Hola $token\r\n  Hola!"
            val result = session.run(Original("1", text), "en", "es") as Outcome.Ready
            assertEquals("Hello $token\r\n  Hello!", result.result.text)
            assertTrue(token, analyze(token).ranges.isEmpty())
        }
        for (text in listOf("", "...", "!!!", "😊❤️😂", "123456")) assertTrue(analyze(text).ranges.isEmpty())
        for (text in listOf("Hello ভাই", "Okay ठीक है", "Hello 你好", "Kal office আসবো", "Thanks أحمد"))
            assertTrue(analyze(text).mixed)
        for (text in listOf("こんにちは世界", "Merci bro", "Ami meeting e achi", "Hola friend", "नमस्ते", "안녕", "مرحبا", "café"))
            assertEquals(text, analyze(text).sample(text))
    }

    @Test fun confidenceAndContext() = runBlocking {
        for (text in "LOL OMG BTW BRB ASAP GM GN IDK TTYL ATM US IT K".split(" "))
            assertNull(resolve(text, listOf(Candidate("en", .99f)), "en"))
        assertNull(resolve("Ok", listOf(Candidate("en", .51f), Candidate("fr", .43f)), "en"))
        assertNull(resolve("Ok", listOf(Candidate(null, .95f)), "en"))
        val engine = object : TranslationEngine {
            override suspend fun identify(text: String) = "en"
            override suspend fun candidates(text: String) = listOf(Candidate("en", if (text == "Fine") .6f else .98f))
            override suspend fun translate(text: String, from: String, to: String) = "Bien"
        }
        val session = TranslationSession(engine) { emptySet() }
        val key = Original("1", "Fine", "a", 200)
        assertEquals(Outcome.Unknown, session.run(key, "fr"))
        session.run(Original("2", "How are you today?", "a", 100), "fr")
        assertEquals(Outcome.Unknown, session.run(key.copy(sender = "b"), "fr"))
        assertTrue(session.run(key, "fr") is Outcome.Ready)
        session.clear()
        assertEquals(Outcome.Unknown, session.run(key, "fr"))
    }

    @Test fun invalidResultsAndObsoleteRequests() = runBlocking {
        val engine = Fake()
        val session = TranslationSession(engine) { emptySet() }
        val key = Original("1", "Hola")
        assertEquals(Outcome.Unknown, session.run(key, "en", auto = TranslationOptions()))
        assertEquals(0, engine.calls)
        val work = async(start = CoroutineStart.UNDISPATCHED) { session.run(key, "en") }
        session.clear()
        work.await()
        assertNull(session[key])
        for (output in listOf(" ", "Hello 9999", "Hello\nworld", "Visit https://a.test", "Welcome home!Welcome home!"))
            assertTrue(runCatching { validated("Hola", output) }.isFailure)
        assertEquals("Hola", validated("Hola", "Hola"))
    }

    @Test fun filters() {
        fun eligible(body: String) = Message("1", MessageSender.THEM, body, "").automaticCandidate()
        listOf("123", "👌", "123AB4", "https://example.com", "me@example.org").forEach {
            assertFalse(eligible(it))
        }
        assertTrue(eligible("Meet at 10 near https://example.com"))
    }

    @Test fun skipAndMissingModels() = runBlocking {
        val engine = Fake()
        val session = TranslationSession(engine) { it - "en" }
        val key = Original("mms:1", "Hola")
        assertTrue(session.run(key, "en") is Outcome.Missing)
        assertEquals(Outcome.Same, session.run(key, "es"))
        assertEquals(Outcome.Same, session.run(key, "en", auto = TranslationOptions(enabled = true, excluded = setOf("es"))))
        assertEquals(0, engine.calls)
        assertFalse(TranslationOptions().enabled)
    }
}
