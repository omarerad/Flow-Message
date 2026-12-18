package com.flowmessage

import com.flowmessage.translation.Packs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Uses only explicitly installed packs. Never requests a download. */
class TranslationDeviceTest {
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
