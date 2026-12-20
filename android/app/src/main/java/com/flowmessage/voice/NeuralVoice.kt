package com.flowmessage.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.channels.trySendBlocking
import com.k2fsa.sherpa.onnx.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

// Sherpa 1.13.3 JNI looks up invoke([F)Ljava/lang/Integer; directly.
// An invokedynamic Kotlin lambda only exposes the erased Object bridge.
@androidx.annotation.Keep
internal class SpeechCallback(private val deliver: (FloatArray) -> Int) : (FloatArray) -> Int {
    override fun invoke(samples: FloatArray): Int = deliver(samples)
}

internal fun voiceThreads() = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 3)

class NeuralVoice(private val scope: CoroutineScope, private val root: File, private val threads: Int = voiceThreads()) {
    // Sherpa 1.13.3 initializes eSpeak once per process. Its path must outlive
    // staging, model switches, and deletion of the first installed package.
    private val dataHash = "f5547a79cc7c633be1b30c0ff86e4a8dbd52c2cdb2b76e1d3eb0fba8e699b6d4"
    private val shared = File(root, "shared/$dataHash/espeak-ng-data")
    private var frontendReady = false

    fun resource(dir: File, name: String): File =
        if (name.startsWith("espeak-ng-data/") && shared.isDirectory)
            File(shared, name.substringAfter('/')) else File(dir, name)

    private fun prepareFrontend(p: VoicePack, dir: File) {
        val source = File(dir, "espeak-ng-data")
        if (!frontendReady) {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            p.files.keys.filter { it.startsWith("espeak-ng-data/") }.sorted().forEach {
                digest.update(fileDigest(resource(dir, it)))
            }
            check(digest.digest().hex() == dataHash)
            if (!shared.exists()) {
                shared.parentFile?.mkdirs()
                check(source.renameTo(shared))
            }
            frontendReady = true
        }
        if (source.isDirectory) source.deleteRecursively()
    }
    private val lock = Mutex()
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    @Volatile private var loaded: String? = null
    private var session: OfflineTts? = null
    private var expiry: Job? = null
    fun readyFor(preset: String) = loaded?.let { preset.startsWith("$it/") } == true

    private fun scheduleRelease() {
        expiry?.cancel()
        if (session == null) return
        val timeout = if (Runtime.getRuntime().maxMemory() <= 256L * 1024 * 1024) 120000L else 180000L
        expiry = scope.launch {
            delay(timeout)
            val timer = coroutineContext[Job]
            serial { if (timer === expiry) keep(null) }
        }
    }

    fun trim() {
        previews.evictAll()
        scope.launch { serial { keep(null) } }
    }
    private fun modelFor(p: VoicePack, dir: File): OfflineTts {
        keep(p.key)
        return session ?: open(p, dir).also { session = it; loaded = p.key }
    }

    // Open only the selected model. No text, synthesis or audio focus here.
    suspend fun prepareModel(p: VoicePack, dir: File, selected: suspend () -> Boolean = { true }) = serial {
        if (!dir.isDirectory || !selected()) return@serial
        modelFor(p, dir)
        scheduleRelease()
    }
    private val preparing = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    val preparingPreview: kotlinx.coroutines.flow.StateFlow<String?> = preparing
    // Budget is in float samples (4 MiB), shared by all voices and speeds.
    private val previews = object : android.util.LruCache<String, VoicePreview>(1024 * 1024) {
        override fun sizeOf(key: String, value: VoicePreview) = value.pcm.size
    }

    // Only fixed catalogue samples reach the cache. Never store message audio.
    private fun preview(p: VoicePack, dir: File, speaker: Int): VoicePreview {
        val key = p.preset(speaker)
        previews.get(key)?.let { return it }
        val file = PreviewFile(dir, p, speaker)
        file.read()?.let { previews.put(key, it); return it }
        preparing.value = key
        try {
            val model = modelFor(p, dir)
            val audio = render(model, p, speaker, p.sample(speaker))
            return VoicePreview(preparePcm(audio.samples, audio.sampleRate), audio.sampleRate)
                .also { previews.put(key, it); file.save(it) }
        } finally {
            preparing.value = null
        }
    }

    internal fun removePreview(p: VoicePack, dir: File, speaker: Int) {
        previews.remove(p.preset(speaker))
        PreviewFile(dir, p, speaker).delete()
    }

    suspend fun <T> serial(block: suspend () -> T): T =
        withContext(dispatcher) { lock.withLock { block() } }

    fun keep(key: String?) {
        if (key != loaded) {
            session?.release()
            session = null
            loaded = null
        }
    }

    private fun open(p: VoicePack, dir: File): OfflineTts {
        val timing = SpeechTrace()
        prepareFrontend(p,dir)
        timing.mark("frontend")
        Class.forName(OfflineTts::class.java.name)
        timing.mark("nativeLibrary")
        fun path(name: String) = File(dir, name).absolutePath
        val model = path(p.model)
        val tokens = path("tokens.txt")
        val data = shared.absolutePath
        val config = OfflineTtsModelConfig(numThreads = threads)
        when (p.family) {
            "KittenTTS" -> config.kitten = OfflineTtsKittenModelConfig(
                model, path("voices.bin"), tokens, data)
            "Piper" -> config.vits = OfflineTtsVitsModelConfig(
                model = model, tokens = tokens, dataDir = data)
            "Nabra" -> config.kokoro = OfflineTtsKokoroModelConfig(
                model, path("voices.bin"), tokens, data, lang = "ar")
            "Kokoro" -> config.kokoro = OfflineTtsKokoroModelConfig(
                model, path("voices.bin"), tokens, data,
                lexicon = listOf("lexicon-us-en.txt","lexicon-zh.txt").joinToString(",") { path(it) })
            else -> error("Unknown voice architecture")
        }
        return OfflineTts(config = OfflineTtsConfig(model = config, silenceScale = 0.85f))
            .also { timing.mark("sherpaSession") }
    }

    private fun render(model: OfflineTts, p: VoicePack, i: Int, text: String,
                       callback: ((FloatArray) -> Int)? = null): GeneratedAudio {
        val sid = p.speakerIds.getOrNull(i) ?: i
        require(sid in 0 until model.numSpeakers().coerceAtLeast(1))
        val audio = if (p.family == "Kokoro") {
            // eSpeak expects a voice file name. Passing an arbitrary BCP-47
            // region tag can abort the native process.
            val voice = when (p.locale(i).toLanguageTag()) {
                "en-US" -> "en-us"
                "en-GB" -> "en"
                "zh-CN" -> "cmn"
                else -> error("No phonemizer for this preset")
            }
            val config = GenerationConfig(sid = sid, silenceScale = .85f,
                extra = mapOf("lang" to voice))
            if (callback == null) model.generateWithConfig(text, config)
            else model.generateWithConfigAndCallback(text, config, SpeechCallback(callback))
        } else {
            // Nano's conversion multiplies the requested rate by a per-row prior.
            val prior = if (p.id != "kitten-nano-en-v0_8-int8") 1f else if (sid == 4) .9f else .8f
            // Calibrated on the fixed preview. Leave the other presets at
            // their own baseline and apply user rate once at the output.
            val baseline = if (p.id == "kitten-mini-en-v0_8" && p.speakers[i] == "Rosie") 1.12f else 1f
            if (callback == null) model.generate(text, sid, baseline / prior)
            else model.generateWithCallback(text, sid, baseline / prior, SpeechCallback(callback))
        }
        check(audio.samples.isNotEmpty() && audio.sampleRate in 8000..48000)
        return audio
    }

    suspend fun verify(p: VoicePack, dir: File) = serial {
        keep(null)
        val model = open(p, dir)
        try {
            val audio = render(model,p,0,p.sample(0))
            check(audio.samples.all { it.isFinite() } && audio.samples.any { kotlin.math.abs(it) > .001f })
        } finally {
            model.release()
        }
    }

    suspend fun play(p: VoicePack, dir: File, speaker: Int, speed: Float, chunks: List<String>,
                     onDrain: ((Long, Long, Int, Int) -> Unit)? = null,
                     onStart: ((Long, Long, Long) -> Unit)? = null,
                     beforePlayback: suspend () -> Unit = {},
                     isPreview: Boolean = false,
                     trace: SpeechTrace = SpeechTrace(),
                     onReady: () -> Unit = {},
                     safe: () -> Boolean) = serial {
        trace.mark("inferenceDispatcher")
        val requested = SystemClock.elapsedRealtime()
        expiry?.cancel()
        try {
            if (isPreview && chunks.singleOrNull() == SpeechText.normalize(p.sample(speaker), p.locale(speaker).language)) {
                check(safe())
                val sample = preview(p, dir, speaker)
                onReady()
                val queue = kotlinx.coroutines.channels.Channel<FloatArray>(1)
                queue.send(sample.pcm)
                queue.close()
                playStream(queue, sample.rate, speed, trace, beforePlayback, onDrain, { first ->
                    onStart?.invoke(0, first - requested, SystemClock.elapsedRealtime() - requested)
                }, safe)
                return@serial
            }
            val model = modelFor(p, dir)
            onReady()
            trace.mark("sessionReady")
            val sampleRate = model.sampleRate()
            val ready = SystemClock.elapsedRealtime()
            // The consumer runs independently so cancellation releases the audio
            // device even while the next synchronous JNI invocation is finishing.
            coroutineScope {
                val queue = kotlinx.coroutines.channels.Channel<FloatArray>(1)
                val output = launch(Dispatchers.IO) {
                    playStream(queue,sampleRate,speed,trace,beforePlayback,onDrain,{ first ->
                        onStart?.invoke(ready-requested,first-ready,SystemClock.elapsedRealtime()-requested)
                    }, safe, synthesisStart = ready.takeIf { p.family == "Kokoro" && chunks.size > 1 })
                }
                // A cancelled consumer must release JNI backpressure even while
                // the producer is inside a synchronous native callback.
                output.invokeOnCompletion { queue.cancel() }
                val producer = coroutineContext.job
                try {
                    var frames = 0L
                    var compute = 0L
                    for (chunk in chunks) {
                        ensureActive()
                        check(safe())
                        val t = SystemClock.elapsedRealtime()
                        var blocked = 0L
                        var delivered = 0
                        var failure: Exception? = null
                        if (frames == 0L) trace.mark("firstInference")
                        val audio = render(model,p,speaker,chunk) { samples ->
                            if (!producer.isActive || failure != null) return@render 0
                            if (samples.isEmpty()) return@render 1
                            try {
                                if (frames == 0L && delivered == 0) trace.mark("firstPcm")
                                val pcm = preparePcm(samples, sampleRate)
                                val queuedAt = SystemClock.elapsedRealtime()
                                queue.trySendBlocking(pcm).getOrThrow()
                                blocked += SystemClock.elapsedRealtime() - queuedAt
                                delivered += samples.size
                                1
                            } catch (e: Exception) {
                                // Never propagate a Kotlin exception through JNI.
                                failure = e
                                0
                            }
                        }
                        ensureActive()
                        failure?.let { throw it }
                        compute += SystemClock.elapsedRealtime()-t-blocked
                        frames += audio.samples.size
                        check(audio.sampleRate == sampleRate)
                        // Some models only provide the final result. Never
                        // enqueue Sherpa's aggregate a second time.
                        if (delivered == 0) {
                            if (frames == audio.samples.size.toLong()) trace.mark("firstPcm")
                            queue.send(preparePcm(audio.samples,sampleRate))
                        } else check(delivered == audio.samples.size)
                    }
                    trace.mark("generated")
                    val tag = "FlowSpeech"
                    if (android.util.Log.isLoggable(tag, android.util.Log.DEBUG))
                        android.util.Log.d(tag,"compute=$compute rtf=${compute*sampleRate/1000f/frames} generated=${SystemClock.elapsedRealtime()-requested}")
                } finally {
                    queue.close()
                }
                output.join()
            }
        } finally {
            scheduleRelease()
        }
    }
}

internal fun preparePcm(pcm: FloatArray, rate: Int): FloatArray {
    var peak = 0f
    var first = -1
    var last = -1
    for (i in pcm.indices) {
        val value = kotlin.math.abs(pcm[i])
        check(value.isFinite())
        peak = maxOf(peak,value)
        if (value > .00003f) {
            if (first < 0) first = i
            last = i
        }
    }
    check(first >= 0)
    val start = (first - rate / 25).coerceAtLeast(0)
    val end = (last + rate / 9).coerceAtMost(pcm.size)
    val gain = minOf(1f, .85f / peak)
    // Fade only at the outer edges, never across a quiet consonant.
    val ramp = rate / 1000
    val result = FloatArray(end - start + rate / 20)
    for (i in start until end) {
        val envelope = minOf(i-start,end-1-i,ramp).toFloat() / ramp
        result[i-start] = pcm[i] * gain * envelope
    }
    return result
}

private suspend fun playStream(queue: kotlinx.coroutines.channels.ReceiveChannel<FloatArray>,
                               rate: Int, speed: Float, trace: SpeechTrace,
                               beforePlayback: suspend () -> Unit,
                               onDrain: ((Long, Long, Int, Int) -> Unit)?,
                               onStart: (Long) -> Unit,
                               safe: () -> Boolean,
                               synthesisStart: Long? = null) {
    val first = queue.receive()
    val rendered = SystemClock.elapsedRealtime()
    trace.mark("pcmQueued")
    // Kokoro may split one phrase into uneven callbacks. On slower devices
    // buffer actual PCM before opening the audio route, including short tails.
    val pending = ArrayDeque<FloatArray>()
    if (synthesisStart != null) {
        val framesPerSecond = rate * speed.coerceIn(.75f, 1.5f)
        if ((rendered - synthesisStart) * framesPerSecond >= first.size * 600.0) {
            var frames = first.size
            while (frames < framesPerSecond * 3.5f) {
                currentCoroutineContext().ensureActive()
                check(safe())
                val next = queue.receiveCatching().getOrNull() ?: break
                pending.addLast(next)
                frames += next.size
            }
        }
    }
    currentCoroutineContext().ensureActive()
    check(safe())
    beforePlayback()
    currentCoroutineContext().ensureActive()
    val minimum = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO,
        AudioFormat.ENCODING_PCM_FLOAT)
    require(minimum > 0)
    val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
        .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(minimum * 2, rate * 4 / 5)).build()
    trace.mark("track")
    var submitted = 0L
    var emptyAtBoundary = 0
    try {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            track.setStartThresholdInFrames(minOf(track.bufferSizeInFrames, rate / 10))
        }
        val monitorScope = CoroutineScope(currentCoroutineContext() + Job(currentCoroutineContext().job))
        monitorScope.launch {
            while (isActive) {
                check(safe())
                delay(80)
            }
        }
        try {
            // Give the audio route time to open before the first phoneme.
            val leadIn = FloatArray(rate / 16)
            val leadFrames = track.write(leadIn, 0, leadIn.size, AudioTrack.WRITE_NON_BLOCKING)
            check(leadFrames == leadIn.size)
            var pcm = first
            while (true) {
                if (submitted > 0 && track.playbackHeadPosition.toLong() >= submitted) emptyAtBoundary++
                var offset = 0
                withTimeout(5000L + 2000L * pcm.size / rate) {
                    while (offset < pcm.size) {
                        ensureActive()
                        val written = track.write(pcm,offset,pcm.size-offset,AudioTrack.WRITE_NON_BLOCKING)
                        check(written >= 0)
                        if (submitted == 0L && written > 0) {
                            trace.mark("firstWrite")
                            submitted += leadFrames
                            check(safe())
                            track.playbackParams = android.media.PlaybackParams().setPitch(1f)
                                .setSpeed(speed.coerceIn(.75f,1.5f))
                            ensureActive()
                            track.play()
                            trace.mark("play")
                            val onset = leadFrames + pcm.indexOfFirst { kotlin.math.abs(it) > .001f }.coerceAtLeast(0)
                            if (android.util.Log.isLoggable("FlowSpeech", android.util.Log.DEBUG)) {
                                monitorScope.launch {
                                    while (track.playbackHeadPosition < onset) delay(5)
                                    trace.mark("speechHead")
                                }
                            }
                            onStart(rendered)
                        }
                        submitted += written
                        offset += written
                        if (offset < pcm.size) delay(15)
                    }
                }
                pcm = pending.removeFirstOrNull() ?: queue.receiveCatching().getOrNull() ?: break
            }
            // Leave a silent guard after the speech. Polling for the last
            // speech frame should not starve the mixer at end-of-stream.
            val guard = FloatArray(maxOf(rate / 3, track.bufferSizeInFrames))
            withTimeout(5000L) {
                var added = 0
                while (added < guard.size) {
                    val n = track.write(guard,added,guard.size-added,AudioTrack.WRITE_NON_BLOCKING)
                    check(n >= 0)
                    added += n
                    if (added < guard.size) delay(10)
                }
                // The mixer head can advance ahead of the physical output.
                while (track.playbackHeadPosition.toLong() < submitted + rate / 7) delay(15)
            }
            onDrain?.invoke(submitted,track.playbackHeadPosition.toLong(),track.underrunCount,emptyAtBoundary)
        } finally {
            monitorScope.coroutineContext.job.cancelAndJoin()
        }
    } finally {
        runCatching { track.pause(); track.flush() }
        track.release()
    }
}
