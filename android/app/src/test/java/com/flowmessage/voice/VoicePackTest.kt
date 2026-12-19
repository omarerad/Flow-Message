package com.flowmessage.voice

import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream

class VoicePackTest {
    private val catalog = Json.decodeFromString<List<VoicePack>>(File("src/main/assets/voices.json").readText())

    @Test fun uniquePinnedPresetsAndExactSizes() {
        validateRevision(catalog,catalog)
        val ids = mutableSetOf<String>()
        for (pack in catalog) {
            assertEquals(pack.unpacked, pack.files.values.sum())
            assertTrue(pack.sha.matches(Regex("[0-9a-f]{64}")))
            assertTrue(pack.url.startsWith("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/"))
            assertTrue(pack.files.containsKey(pack.model))
            if (pack.family == "KittenTTS") {
                assertEquals("Jasper", pack.speakers[0])
                assertEquals("Bella", pack.speakers[1])
            }
            for (i in pack.speakers.indices) {
                assertTrue(ids.add(pack.preset(i)))
                assertEquals(i, pack.index(pack.preset(i)))
            }
            assertEquals(-1, pack.index(null))
            assertEquals(-1, pack.index("unknown"))
        }
    }

    @Test fun rejectUnsafeCatalogueExtensions() {
        val item = catalog.first().copy(sha="0".repeat(64))
        for (invalid in listOf(item.copy(id="../outside"),item.copy(url="http://example.com/"),
            item.copy(files=item.files+("library.so" to 0L)),item.copy(family="Unknown"))) {
            assertTrue(runCatching { validateRevision(catalog,catalog+invalid) }.isFailure)
        }
    }

    @Test fun localSearch() {
        for (pack in catalog.filter { it.family == "KittenTTS" }) {
            listOf("  EnGLish ", "kITTen", "Bella", pack.id).forEach { assertTrue(pack.matches(it)) }
            assertFalse(pack.matches("Persian"))
        }
        for (term in listOf("Farsi","Persian","فارسی")) assertTrue(catalog.any { it.matches(term) })
        assertEquals(listOf(0,1,2,3,58),catalog.single { it.family=="Kokoro" }.speakerIds)
    }

    @Test fun longMessagesKeepAllWordsAndSentenceBoundaries() {
        val original = (1..80).joinToString(" ") { "This is the complete sentence number $it." }
        val chunks = SpeechText.chunks(original, "en")
        assertTrue(chunks.size > 10)
        assertEquals(original,chunks.joinToString(" "))
        assertTrue(chunks.all { it.length <= 126 && it.endsWith(".") })
        val unbroken = "a".repeat(500)
        assertEquals(unbroken,SpeechText.chunks(unbroken,"en").joinToString(""))
    }

    @Test fun codesRemainInOnePhrase() {
        val original = SpeechText.normalize("Please enter the following verification code 12345678 before continuing with registration.", "en")
        val parts = SpeechText.chunks(original, "en")
        assertEquals(original, parts.joinToString(" "))
        assertTrue(parts.any { it.contains("1 2 3 4 5 6 7 8") })
        assertEquals(listOf("Hello!"), SpeechText.chunks("Hello!", "en"))
    }

    @Test fun longSmsDoesNotFrontLoadTwoLargePhrases() {
        val text = "Please meet me outside the station after lunch. " +
            "I will bring the tickets and the map so we have everything we need for the journey home this afternoon. " +
            "Thank you for sending the directions to the station before you left for work."
        val parts = SpeechText.chunks(text,"en")
        assertEquals(text,parts.joinToString(" "))
        assertTrue(parts.all { it.length <= 57 })
        assertTrue(parts.first().endsWith("."))
        val word = "a".repeat(78)
        assertEquals(word,SpeechText.chunks("$word after lunch","en").first())
        val chinese = "你好，这是朗读消息时的声音。".repeat(12)
        assertEquals(chinese,SpeechText.chunks(chinese,"zh").joinToString(""))
    }

    @Test fun quietConsonantsSurviveTrimming() {
        val input = FloatArray(24000)
        input[1200] = .0002f
        input[12000] = .5f
        input[22000] = -.0002f
        val audio = preparePcm(input, 24000)
        val center = audio.indexOfFirst { it == .5f }
        assertTrue(center >= 10800 && center + 10000 < audio.size)
        assertEquals(.0002f, audio[center - 10800], 0f)
        assertEquals(-.0002f, audio[center + 10000], 0f)
    }

    @Test fun peaksAndEdgesAreBounded() {
        val original = FloatArray(24000) { if (it in 10000..15000) 1.4f else 0f }
        val output = preparePcm(original,24000)
        assertTrue(output.size in 5000..12000)
        assertTrue(output.all { it in -.95f.. .95f })
        assertEquals(0f,output.first(),0f)
        assertEquals(0f,output.last(),0f)
    }

    @Test fun normalizeDigitsAndRemoveLongLinks() {
        assertEquals("کد 1 2 3 4 5 6",SpeechText.normalize("کد ۱۲۳۴۵۶","fa"))
        assertEquals("Read link now",SpeechText.normalize("Read https://example.org/path now","en"))
    }

    @Test fun extractionRejectsUnexpectedEntries() = runBlocking {
        val pack = catalog.first().copy(files = mapOf("tokens.txt" to 0L))
        val root = java.nio.file.Files.createTempDirectory("voice-archive").toFile()
        val archive = File(root, "test.tar.bz2")
        try {
            for ((i, entries) in listOf(
                listOf(TarArchiveEntry("${pack.id}/../escape")),
                listOf(TarArchiveEntry("${pack.id}/native.so")),
                listOf(TarArchiveEntry("${pack.id}/tokens.txt", TarConstants.LF_SYMLINK).apply { linkName = "../escape" }),
                listOf(TarArchiveEntry("${pack.id}/tokens.txt", TarConstants.LF_LINK).apply { linkName = "../escape" }),
                List(2) { TarArchiveEntry("${pack.id}/tokens.txt") },
                emptyList()
            ).withIndex()) {
                TarArchiveOutputStream(BZip2CompressorOutputStream(archive.outputStream())).use { tar ->
                    for (entry in entries) {
                        tar.putArchiveEntry(entry)
                        tar.closeArchiveEntry()
                    }
                }
                val stage = File(root,"stage-$i").apply { mkdirs() }
                assertTrue(runCatching { extract(pack,archive,stage) }.isFailure)
                assertFalse(File(root,"escape").exists())
            }
        } finally {
            root.deleteRecursively()
        }
    }
}
