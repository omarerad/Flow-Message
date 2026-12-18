package com.flowmessage.translation

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import android.icu.lang.UScript
import com.google.mlkit.nl.translate.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.ExecutionException

internal interface TranslationEngine {
    suspend fun identify(text: String): String?
    suspend fun candidates(text: String): List<Candidate> =
        listOfNotNull(identify(text)?.let { Candidate(it, 1f) })
    fun language(tag: String): String? = tag.takeUnless { it.isBlank() || it == "und" }
    suspend fun translate(text: String, from: String, to: String): String
}

internal fun languageName(code: String): String =
    Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).replaceFirstChar { it.titlecase() }

internal fun Context.network(wifi: Boolean): Boolean {
    val cm = getSystemService(ConnectivityManager::class.java) ?: return false
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        (!wifi || caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
}

// Keep native clients and model deletion on the same side of a single lock.
// Tasks.await runs only on IO. A cancelled caller cannot close an in-use client.
internal object Packs {
    val languages by lazy { TranslateLanguage.getAllLanguages().toSet() }
    fun system() = TranslateLanguage.fromLanguageTag(android.content.res.Resources.getSystem().configuration.locales[0].language)
    val installed = MutableStateFlow(emptySet<String>())
    val busy = MutableStateFlow(emptySet<String>())
    val failed = MutableStateFlow(emptySet<String>())
    val revision = MutableStateFlow(0)
    private val manager get() = RemoteModelManager.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val changes = Mutex()
    private val clients = Mutex()
    private var pair: Pair<String,String>? = null
    private var client: Translator? = null
    private var detector: LanguageIdentifier? = null
    private var users = 0

    private fun close() {
        client?.close()
        client = null
        pair = null
    }

    fun retain() { users++ }
    fun release() {
        if (--users == 0) scope.launch {
            clients.withLock {
                close()
                detector?.close()
                detector = null
            }
        }
    }

    private fun query() {
        val current = Tasks.await(manager.getDownloadedModels(TranslateRemoteModel::class.java), 15, java.util.concurrent.TimeUnit.SECONDS)
            .map { it.language }.toSet() - "en"
        if (!current.containsAll(installed.value)) revision.update { it + 1 }
        installed.value = current
    }

    suspend fun refresh() = withContext(Dispatchers.IO) { changes.withLock { query() } }
    fun missing(codes: Set<String>) = codes - "en" - installed.value

    @Synchronized
    fun change(codes: Set<String>, remove: Boolean, wifi: Boolean): Deferred<Boolean> {
        val targets = codes - "en"
        if (targets.any { it in busy.value }) return CompletableDeferred(false)
        busy.update { it + targets }
        return scope.async {
            try {
                refresh()
                // Keep the inventory lock free while Play services waits for Wi-Fi.
                // busy already reserves each affected code, including multi-pack requests.
                for (code in targets) {
                    if (remove != (code in installed.value)) continue
                    val model = TranslateRemoteModel.Builder(code).build()
                    if (remove) clients.withLock {
                        close()
                        Tasks.await(manager.deleteDownloadedModel(model))
                    } else {
                        val conditions = DownloadConditions.Builder().apply { if (wifi) requireWifi() }.build()
                        Tasks.await(manager.download(model, conditions))
                    }
                    refresh()
                    failed.update { it - code }
                }
                check(targets.all { (it in installed.value) != remove })
                true
            } catch (_: Exception) {
                runCatching { refresh() }
                failed.update { it + targets.filter { code -> (code in installed.value) == remove } }
                false
            } finally {
                busy.update { it - targets }
            }
        }
    }

    val engine = object : TranslationEngine {
        override fun language(tag: String): String? {
            val base = Locale.forLanguageTag(tag.replace('_', '-')).language
            if (base.isEmpty() || base == "und") return null
            return TranslateLanguage.fromLanguageTag(base)?.takeIf { it in languages }
        }

        override suspend fun identify(text: String) = resolve(text, candidates(text), null)

        override suspend fun candidates(text: String) = withContext(Dispatchers.IO) {
            clients.withLock {
                val id = detector ?: LanguageIdentification.getClient(
                    LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.05f).build()
                ).also { detector = it }
                try {
                    val scripts = text.codePoints().filter { Character.isLetter(it) }
                        .map { UScript.getScript(it) }.filter { it > UScript.INHERITED }.distinct().toArray()
                    Tasks.await(id.identifyPossibleLanguages(text)).map { guess ->
                        val code = language(guess.languageTag)
                        val expected = code?.let { UScript.getCode(Locale.forLanguageTag(it)) }
                        // Keep unsupported runners-up in the confidence comparison.
                        Candidate(code?.takeIf {
                            expected == null || scripts.isEmpty() || scripts.any { it in expected }
                        }, guess.confidence)
                    }
                } catch (_: ExecutionException) {
                    emptyList()
                }
            }
        }
        override suspend fun translate(text: String, from: String, to: String) = withContext(Dispatchers.IO) {
            clients.withLock {
                check(missing(setOf(from, to)).isEmpty())
                if (pair != (from to to)) {
                    close()
                    client = Translation.getClient(TranslatorOptions.Builder()
                        .setSourceLanguage(from).setTargetLanguage(to).build())
                    pair = from to to
                }
                Tasks.await(checkNotNull(client).translate(text)).also { check(it.isNotBlank()) }
            }
        }
    }
}
