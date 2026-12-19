package com.flowmessage.voice

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.system.SystemEntryPoint
import com.flowmessage.data.repository.TtsEventType
import com.k2fsa.sherpa.onnx.*
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.abs

class VoicePlaybackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext
    private val root = File(app.noBackupFilesDir,"voicepacks")
    private val pack = Json.decodeFromString<List<VoicePack>>(
        app.assets.open("voices.json").bufferedReader().use { it.readText() }
    ).single { it.id == "kitten-mini-en-v0_8" }
    private val dir = File(root,"packages/${pack.key}")

    // Run twice in separate processes with -e previewNames Sol,Amir and
    // -e requireSaved true on the second run to exercise cold disk reads.
    @Test fun requestedVoicePreviews() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val names = args.getString("previewNames").orEmpty().split(",").filter(String::isNotBlank)
        assumeTrue(names.isNotEmpty())
        val saved = args.getString("requireSaved") == "true"
        val idle = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine = NeuralVoice(idle, root)
        val catalog = VoiceCatalogue(app, root).load()
        try {
            for (name in names) {
                val p = catalog.first { name in it.speakers && File(root, "packages/${it.key}").isDirectory }
                val folder = File(root, "packages/${p.key}")
                val i = p.speakers.indexOf(name)
                val file = PreviewFile(folder, p, i)
                val previous = file.read()
                if (saved) assertNotNull(previous)
                val chunks = SpeechText.chunks(SpeechText.normalize(p.sample(i), p.locale(i).language), p.locale(i).language)
                val before = SystemClock.elapsedRealtime()
                var started = -1L
                var drained = false
                engine.play(p, folder, i, 1f, chunks,
                    onDrain = { sent, played, underruns, empty ->
                        Log.i("VoiceBenchmark", "$name saved=$saved startMs=$started sent=$sent played=$played underruns=$underruns empty=$empty")
                        assertTrue(played >= sent)
                        assertEquals(0, underruns)
                        assertEquals(0, empty)
                        drained = true
                    },
                    onStart = { _, _, _ -> started = SystemClock.elapsedRealtime() - before },
                    isPreview = true
                ) { true }
                assertTrue(drained && started >= 0)
                val audio = requireNotNull(file.read())
                assertTrue(audio.pcm.all { abs(it) <= .95f })
                assertTrue(audio.pcm.any { abs(it) > .001f })
                if (saved) {
                    assertArrayEquals(requireNotNull(previous).pcm, audio.pcm, 0f)
                    assertTrue("Slow cached playback for $name ($started ms)", started < 250)
                }
            }
        } finally {
            engine.serial { engine.keep(null) }
            idle.cancel()
        }
    }

    @Test fun manualReadAloudStartup() = runBlocking<Unit> {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("manual") == "yes")
        val launch = requireNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
        app.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        instrumentation.waitForIdleSync()
        val entry = EntryPointAccessors.fromApplication(app, SystemEntryPoint::class.java)
        val tts = entry.ttsController()
        val preset = requireNotNull(entry.settingsDataStore().getSettings().offlineVoice)
        val p = VoiceCatalogue(app, root).load().first { it.index(preset) >= 0 }
        val text = when (p.locale(p.index(preset)).language) {
            "en" -> "Please meet me after work today."
            "fa" -> "سلام، لطفاً امروز بعد از کار با من تماس بگیرید."
            "zh" -> "今天下班后请给我打电话。"
            else -> error("No synthetic test phrase")
        }
        val warm = args.getString("warm") == "yes"
        val menu = SystemClock.elapsedRealtime()
        if (warm) tts.prepareReadAloud(preset)
        val before = SystemClock.elapsedRealtime()
        val end = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(45000) { tts.events.first { it == TtsEventType.DONE || it == TtsEventType.ERROR } }
        }
        val first = async(start = CoroutineStart.UNDISPATCHED) {
            withTimeout(45000) {
                val event = tts.events.first { it == TtsEventType.START || it == TtsEventType.ERROR }
                assertEquals(TtsEventType.START, event)
                SystemClock.elapsedRealtime() - before
            }
        }
        try {
            tts.speak(text)
            val latency = first.await()
            assertEquals(TtsEventType.DONE, end.await())
            Log.i("VoiceBenchmark", "Manual ${p.family} warm=$warm preparation=${before-menu} firstMs=$latency")
        } finally {
            tts.stop()
        }
    }

    @Test fun measureChunkBoundaries() = runBlocking {
        assumeTrue(dir.isDirectory)
        val idle = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine = NeuralVoice(idle,root)
        val phrase = "Please meet me outside the station after lunch. " +
            "I will bring the tickets and the map so we have everything we need for the journey home this afternoon. " +
            "Thank you for sending the directions to the station before you left for work."
        val chunks = SpeechText.chunks(phrase,"en")
        assertEquals(phrase,chunks.joinToString(" "))
        assertTrue(chunks.size >= 2)
        try {
            for (rate in listOf(1f,1.5f)) {
                var drained = false
                engine.play(pack,dir,5,rate,chunks,{ sent,played,underruns,empty ->
                    Log.i("VoiceBenchmark","Stream $rate chunks=${chunks.map { it.length }} frames=$sent played=$played underruns=$underruns empty=$empty")
                    assertTrue(played >= sent)
                    assertEquals("Starved between phrases",0,empty)
                    assertEquals("Android mixer ran out of audio",0,underruns)
                    drained = true
                },{ load,render,first ->
                    Log.i("VoiceBenchmark","Start $rate load=$load render=$render first=$first")
                    val limit = InstrumentationRegistry.getArguments().getString("maxStartMs")?.toLong()
                    if (limit != null) assertTrue("First audio took $first ms",first <= limit)
                }) { true }
                assertTrue(drained)
            }
        } finally {
            engine.serial { engine.keep(null) }
            idle.cancel()
        }
    }

    @Test fun cancellationDuringPrerollNeverStartsAudio() = runBlocking {
        assumeTrue(dir.isDirectory)
        val idle = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val engine = NeuralVoice(idle,root)
        val queued = CompletableDeferred<Unit>()
        var started = false
        try {
            val job = launch {
                engine.play(pack,dir,5,1f,listOf(pack.sample(5)),
                    onStart = { _,_,_ -> started = true },
                    beforePlayback = { queued.complete(Unit); awaitCancellation() }) { true }
            }
            withTimeout(30000) { queued.await() }
            job.cancelAndJoin()
            assertFalse(started)
        } finally {
            engine.serial { engine.keep(null) }
            idle.cancel()
        }
    }

    @Test fun fixedSampleProfile() {
        assumeTrue(dir.isDirectory)
        val frontend = File(root,"shared").listFiles()?.singleOrNull()?.resolve("espeak-ng-data")
            ?: File(dir,"espeak-ng-data")
        val config = OfflineTtsKittenModelConfig(File(dir,pack.model).path,File(dir,"voices.bin").path,
            File(dir,"tokens.txt").path,frontend.path)
        val model = OfflineTts(config = OfflineTtsConfig(model=OfflineTtsModelConfig(kitten=config,numThreads=voiceThreads())))
        try {
            for ((i,speed) in listOf(1f,1.12f,1.25f).withIndex()) {
                val before = SystemClock.elapsedRealtime()
                val audio = model.generate(pack.sample(5),5,speed)
                val pcm = audio.samples
                val peak = pcm.maxOf { abs(it) }
                val clipped = pcm.count { abs(it) >= 1f }
                val prepared = preparePcm(pcm,audio.sampleRate)
                assertTrue(prepared.all { abs(it) <= .95f })
                Log.i("VoiceBenchmark","Rosie $speed raw=${pcm.size} peak=$peak over=$clipped prepared=${prepared.size} rate=${audio.sampleRate} synthMs=${SystemClock.elapsedRealtime()-before}")
                if (InstrumentationRegistry.getArguments().getString("sample") == "yes")
                    audio.save(File(app.cacheDir,"rosie-fixed-$i.wav").path)
            }
        } finally {
            model.release()
        }
    }

    @Test fun longMessageAndSpeedControls() = runBlocking {
        assumeTrue(dir.isDirectory)
        val entry = EntryPointAccessors.fromApplication(app,SystemEntryPoint::class.java)
        val tts = entry.ttsController()
        val id = pack.preset(5)
        val intent = requireNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
        app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        instrumentation.waitForIdleSync()
        val message = "Hello, this is a test of the offline voice. Have a wonderful afternoon. " +
            "Thank you for sending the directions to the station. Please meet me at the front entrance after lunch. " +
            "I will bring the tickets and the map so we have everything we need for the journey."
        val selected = entry.settingsDataStore().getSettings().offlineVoice
        val times = mutableListOf<Long>()
        try {
            for (rate in listOf(.75f,1f,1.25f,1.5f)) {
                val before = SystemClock.elapsedRealtime()
                val started = async(start=CoroutineStart.UNDISPATCHED) {
                    withTimeout(30000) { tts.events.first { it==TtsEventType.START } }
                    SystemClock.elapsedRealtime()-before
                }
                val end = async(start=CoroutineStart.UNDISPATCHED) {
                    withTimeout(90000) { tts.events.first { it==TtsEventType.DONE || it==TtsEventType.ERROR } }
                }
                val long = rate == 1f
                if (long) assertTrue(SpeechText.supports(message,"en"))
                tts.speak(if (long) message else pack.sample(5), rate = rate,
                    previewPreset = if (long && selected==id) null else id, incomingBody = if (long) message else null)
                val latency = started.await()
                Log.i("VoiceBenchmark","Controller $rate long=$long first=$latency")
                assertEquals(TtsEventType.DONE,end.await())
                val elapsed = SystemClock.elapsedRealtime()-before
                Log.i("VoiceBenchmark","Controller $rate long=$long completedMs=$elapsed")
                assertTrue(elapsed > if (long) 10000 else 1000)
                times.add(elapsed)
            }
            assertTrue(times[0]>times[2] && times[2]>times[3])
        } finally {
            tts.stop()
        }
    }
}
