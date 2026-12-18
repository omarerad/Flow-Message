package com.flowmessage.translation

import com.flowmessage.data.model.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class TranslationSessionTest {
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
        assertEquals(Outcome.Same, session.run(key, "en", auto = TranslationOptions(excluded = setOf("es"))))
        assertEquals(0, engine.calls)
        assertFalse(TranslationOptions().enabled)
    }
}
