package com.flowmessage.data.repository.impl

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.TtsController
import com.flowmessage.data.repository.TtsEventType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

@Singleton
class TtsControllerImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val smsEventBus: SmsEventBus
) : TtsController {

    companion object {
        private const val TAG = "TtsController"
    }

    private val _events = MutableSharedFlow<TtsEventType>(replay = 0, extraBufferCapacity = 32)
    override val events: Flow<TtsEventType> = _events.asSharedFlow()

    private val _isSpeaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val initMutex = Mutex()
    private var textToSpeech: TextToSpeech? = null
    private var isInitialized = false
    private var currentEngine: String? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    @Volatile
    private var lastQueuedUtteranceId: String? = null

    override suspend fun speak(
        text: String,
        utteranceId: String,
        rate: Float
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        val ready = ensureInitialized()
        val tts = textToSpeech
        if (!ready || tts == null) {
            emitState(TtsEventType.ERROR, utteranceId)
            return
        }

        withContext(Dispatchers.Main) {
            try {
                tts.stop()

                // Refresh the system voice in case its language or voice changed in Android settings.
                tts.defaultVoice?.let { voice ->
                    if (tts.voice?.name != voice.name) tts.voice = voice
                }
                tts.setSpeechRate(rate.coerceIn(0.25f, 3.0f))

                requestAudioFocus()

                val chunks = splitTextIntoChunks(cleanText, 3000)
                if (chunks.isEmpty()) {
                    abandonAudioFocus()
                    return@withContext
                }

                val lastChunkId = if (chunks.size == 1) utteranceId else "${utteranceId}_${chunks.lastIndex}"
                lastQueuedUtteranceId = lastChunkId
                _isSpeaking.value = true

                for (i in chunks.indices) {
                    val chunkId = if (chunks.size == 1) utteranceId else "${utteranceId}_$i"
                    val queueMode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                    val result = tts.speak(chunks[i], queueMode, Bundle(), chunkId)
                    if (result == TextToSpeech.ERROR) {
                        _isSpeaking.value = false
                        abandonAudioFocus()
                        emitState(TtsEventType.ERROR, chunkId)
                        return@withContext
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "speak error: ${e.message}", e)
                _isSpeaking.value = false
                abandonAudioFocus()
                emitState(TtsEventType.ERROR, utteranceId)
            }
        }
    }

    override fun stop() {
        runCatching {
            lastQueuedUtteranceId = null
            textToSpeech?.stop()
            abandonAudioFocus()
            _isSpeaking.value = false
            emitState(TtsEventType.STOP, null)
        }
    }

    override suspend fun isHeadphonesConnected(): Boolean = withContext(Dispatchers.IO) {
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return@withContext false
            val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            outputs.any { device ->
                when (device.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_HEARING_AID -> true
                    else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
                }
            }
        } catch (_: Exception) {
            false
        }
    }

    override fun shutdown() {
        runCatching {
            lastQueuedUtteranceId = null
            _isSpeaking.value = false
            abandonAudioFocus()
            textToSpeech?.stop()
            textToSpeech?.shutdown()
            textToSpeech = null
            isInitialized = false
            currentEngine = null
        }
    }

    private suspend fun ensureInitialized(): Boolean = withContext(Dispatchers.Main) {
        initMutex.withLock {
            val current = textToSpeech
            if (current != null && isInitialized && current.defaultEngine == currentEngine) {
                return@withLock true
            }
            if (current != null) shutdown()
            createAndAwaitTts()
        }
    }

    private suspend fun createAndAwaitTts(): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        withContext(Dispatchers.Main) {
            try {
                val listener = TextToSpeech.OnInitListener { status ->
                    if (!deferred.isCompleted) {
                        deferred.complete(status == TextToSpeech.SUCCESS)
                    }
                }
                textToSpeech = TextToSpeech(context.applicationContext, listener)
                currentEngine = textToSpeech?.defaultEngine
            } catch (e: Exception) {
                Log.e(TAG, "Failed creating TextToSpeech: ${e.message}", e)
                if (!deferred.isCompleted) deferred.complete(false)
            }
        }

        val success = withTimeoutOrNull(5000L) { deferred.await() } ?: false
        isInitialized = success
        if (success) {
            setupAttributesAndListener()
        } else {
            runCatching { textToSpeech?.shutdown() }
            textToSpeech = null
        }
        return success
    }

    private fun setupAttributesAndListener() {
        val tts = textToSpeech ?: return
        runCatching {
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
        }

        runCatching {
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) {
                    _isSpeaking.value = true
                    emitState(TtsEventType.START, utteranceId)
                }

                override fun onDone(utteranceId: String) {
                    if (lastQueuedUtteranceId == null || utteranceId == lastQueuedUtteranceId) {
                        _isSpeaking.value = false
                        abandonAudioFocus()
                        emitState(TtsEventType.DONE, utteranceId)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String) {
                    _isSpeaking.value = false
                    abandonAudioFocus()
                    emitState(TtsEventType.ERROR, utteranceId)
                }

                override fun onError(utteranceId: String, errorCode: Int) {
                    _isSpeaking.value = false
                    abandonAudioFocus()
                    emitState(TtsEventType.ERROR, utteranceId)
                }

                override fun onStop(utteranceId: String, interrupted: Boolean) {
                    _isSpeaking.value = false
                    abandonAudioFocus()
                    emitState(TtsEventType.STOP, utteranceId)
                }
            })
        }
    }

    private fun requestAudioFocus() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val aa = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(aa)
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        }
    }

    private fun abandonAudioFocus() {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        }
    }

    private fun emitState(state: TtsEventType, utteranceId: String?) {
        _events.tryEmit(state)
        smsEventBus.tryEmit(SmsEvent.TtsPlayback(state = state, utteranceId = utteranceId))
    }

    private fun splitTextIntoChunks(text: String, maxLen: Int = 3000): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val chunks = mutableListOf<String>()
        val sentences = text.split(Regex("(?<=[.?!\\n])\\s+"))
        var current = StringBuilder()
        for (s in sentences) {
            if (current.length + s.length + 1 > maxLen) {
                if (current.isNotEmpty()) {
                    chunks.add(current.toString().trim())
                    current = StringBuilder()
                }
                if (s.length > maxLen) {
                    var start = 0
                    while (start < s.length) {
                        val end = min(start + maxLen, s.length)
                        chunks.add(s.substring(start, end).trim())
                        start = end
                    }
                } else {
                    current.append(s).append(' ')
                }
            } else {
                current.append(s).append(' ')
            }
        }
        if (current.isNotEmpty()) {
            chunks.add(current.toString().trim())
        }
        return chunks.filter { it.isNotEmpty() }
    }
}
