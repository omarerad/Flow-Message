package com.flowmessage.voice

import android.os.SystemClock.elapsedRealtime
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.*
import kotlinx.serialization.json.Json
import org.junit.Test

/** Opt-in benchmark. Uses installed fixtures or pinned archives in the test app cache. */
class VoiceLatencyTest {
    @Test fun switchPackages() = runBlocking<Unit> {
        if (InstrumentationRegistry.getArguments().getString("switch") != "yes") return@runBlocking
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
            as com.flowmessage.FlowMessageApp
        val packs = app.voiceProvider.get()
        packs.awaitCatalog()
        val original = packs.settings.getSettings().offlineVoice
        val selected = packs.catalog.value.filter { pack ->
            pack.family == "KittenTTS" && pack.speakers.indices.count {
                pack.preset(it) in packs.installed.value
            } >= 2
        }.take(2)
        check(selected.size == 2)
        try {
            for (pack in selected) {
                val presets = pack.speakers.indices.map(pack::preset).filter { it in packs.installed.value }
                packs.select(presets.first())
                withTimeout(15000) {
                    while (!packs.engine.readyFor(presets.first())) delay(20)
                }
                packs.select(presets.last())
                check(packs.engine.readyFor(presets.last()))
            }
            packs.select(null)
            check(packs.settings.getSettings().offlineVoice == null)
            check(selected.none { packs.engine.readyFor(it.preset(0)) })
        } finally {
            packs.select(original)
        }
    }

    @Test fun measure() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val filter = args.getString("latency") ?: return@runBlocking
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packs = Json.decodeFromString<List<VoicePack>>(
            context.assets.open("voices.json").bufferedReader().use { it.readText() })
        val root = File(context.noBackupFilesDir, "voicepacks")
        val sms = "Hello, please bring the tickets to the station this afternoon."
        val cases = listOf("Hello!", sms, List(5) { sms }.joinToString(" "),
            List(10) { sms }.joinToString(" "), List(20) { sms }.joinToString("\n\n"), "Your code is 123456.")
        val selected = packs.filter { Regex(filter).containsMatchIn(it.id) }
        check(selected.isNotEmpty())
        for (p in selected) {
            val installed = File(root, "packages/${p.key}")
            val stage = File(context.cacheDir, "bench-${p.sha}")
            val dir = if (installed.isDirectory) installed else stage
            if (!dir.isDirectory) {
                val archive = File(context.cacheDir, p.id + ".tar.bz2")
                check(checksum(archive) == p.sha)
                stage.mkdirs()
                extract(p,archive,stage)
            }
            val base = if (dir == installed) root else context.cacheDir
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            val start = elapsedRealtime()
            val checkEngine = NeuralVoice(this,base)
            p.files.keys.sorted().forEach { digest.update(fileDigest(checkEngine.resource(dir,it))) }
            check(digest.digest().hex() == p.fingerprint)
            Log.i("VoiceBenchmark","pack=${p.id} hash=${elapsedRealtime()-start}")
            for (threads in (args.getString("threads") ?: voiceThreads().toString()).split(",")) {
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                val engine = NeuralVoice(scope,base,threads.toInt())
                try {
                    for (index in (args.getString("cases") ?: "1,1").split(",")) {
                        val row = args.getString("speaker")?.toInt() ?: 0
                        val lang = p.locale(row).language
                        val input = if (lang == "en") cases[index.toInt()] else p.sample(row)
                        val t = elapsedRealtime()
                        val normalized = SpeechText.normalize(input,lang)
                        val supported = SpeechText.supports(normalized,lang)
                        val chunks = SpeechText.chunks(normalized,lang)
                        val prep = elapsedRealtime()-t
                        val cpu = android.os.Process.getElapsedCpuTime()
                        val rate = args.getString("speed")?.toFloat() ?: 1f
                        Log.i("VoiceBenchmark","begin ${p.id} n=$threads case=$index prep=$prep supported=$supported chunks=${chunks.size}")
                        var drained = false
                        engine.play(p,dir,row,rate,chunks,{ sent,played,underruns,empty ->
                            check(played >= sent && sent > 0)
                            drained = true
                            Log.i("VoiceBenchmark","underruns=$underruns empty=$empty elapsed=${elapsedRealtime()-t}")
                        },{ load,render,first ->
                            val used = android.os.Process.getElapsedCpuTime()-cpu
                            val mem = File("/proc/self/status").useLines { lines ->
                                lines.filter { it.startsWith("VmRSS") || it.startsWith("VmHWM") }.joinToString()
                            }
                            Log.i("VoiceBenchmark","load=$load render=$render first=$first cpu=$used $mem")
                        }) { true }
                        check(drained)
                    }
                } finally {
                    scope.cancel()
                    engine.serial { engine.keep(null) }
                }
            }
        }
    }
}
