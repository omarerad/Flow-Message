package com.flowmessage.voice

import androidx.test.platform.app.InstrumentationRegistry
import android.os.SystemClock
import android.util.Log
import java.io.File
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class NeuralVoiceTest {
    @Test fun verifiedArchivesGenerateSpeech() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val catalog = Json.decodeFromString<List<VoicePack>>(
            context.assets.open("voices.json").bufferedReader().use { it.readText() })
        val fixtures = File(context.cacheDir, "voice-fixtures")
        assumeTrue("Stage fixtures with instructions in VOICES.md", fixtures.isDirectory)
        val idle = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine = NeuralVoice(idle,fixtures)
        val pattern = InstrumentationRegistry.getArguments().getString("pattern") ?: ".*"
        val enabled = catalog.filter { Regex(pattern).containsMatchIn(it.id) }
        assertTrue(enabled.isNotEmpty())
        for (p in enabled) {
            Log.i("VoiceBenchmark", "Testing ${p.id}")
            val archive = File(fixtures, p.id + ".tar.bz2")
            assertEquals(p.sha, checksum(archive))
            val stage = java.nio.file.Files.createTempDirectory(context.cacheDir.toPath(), "voice-test").toFile()
            try {
                extract(p,archive,stage)
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                p.files.keys.sorted().forEach { digest.update(fileDigest(File(stage,it))) }
                assertEquals(p.fingerprint, digest.digest().hex())
                val start = SystemClock.elapsedRealtime()
                engine.verify(p,stage)
                Log.i("VoiceBenchmark", "${p.name} load+sample+release ${SystemClock.elapsedRealtime()-start} ms")
                val rows = InstrumentationRegistry.getArguments().getString("row")?.toInt()
                    ?.let { listOf(it) } ?: p.speakers.indices.toList()
                for (i in rows) {
                    val rate = 1f
                    val before = SystemClock.elapsedRealtime()
                    val phrase = p.sample(i)
                    val chunks = List(2) { phrase }
                    val cpu = android.os.Process.getElapsedCpuTime()
                    engine.play(p,stage,i,rate,chunks,{ sent,played,underruns,empty ->
                        Log.i("VoiceBenchmark","${p.id} row=$i frames=$sent played=$played underruns=$underruns empty=$empty")
                        assertTrue(played >= sent && sent > 0)
                        assertEquals(0,empty)
                        assertEquals(0,underruns)
                    },{ load,render,first ->
                        Log.i("VoiceBenchmark","${p.id} row=$i load=$load render=$render first=$first")
                        Log.i("VoiceBenchmark","cpuToStartMs=${android.os.Process.getElapsedCpuTime()-cpu} " +
                            "nativeBytes=${android.os.Debug.getNativeHeapAllocatedSize()} " +
                            "javaBytes=${Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory()}")
                    }) { true }
                    assertTrue("Truncated playback for ${p.name}", SystemClock.elapsedRealtime()-before > 650)
                    Log.i("VoiceBenchmark", "${p.name} $rate synthesis+playback ${SystemClock.elapsedRealtime()-before} ms")
                }
            } finally {
                engine.serial { engine.keep(null) }
                stage.deleteRecursively()
            }
        }
        idle.cancel()
    }
}
