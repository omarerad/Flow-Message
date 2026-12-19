package com.flowmessage.voice

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import androidx.work.*
import com.flowmessage.BuildConfig
import com.flowmessage.data.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class VoicePack(
    val id: String, val name: String, val family: String, val language: String,
    val model: String, val revision: String, val runtime: String, val version: String,
    val fingerprint: String,
    val url: String, val sha: String, val license: String, val size: Long, val unpacked: Long,
    val speakers: List<String>, val files: Map<String, Long>,
    val speakerIds: List<Int> = emptyList(), val locales: List<String> = emptyList()
) {
    fun locale(i: Int) = java.util.Locale.forLanguageTag(locales.getOrNull(i) ?: language)
    fun languages() = locales.ifEmpty { listOf(language) }.distinct().joinToString(" · ") {
        java.util.Locale.forLanguageTag(it).displayName
    }
    fun sample(i: Int) = when (locale(i).language) {
        "fa" -> "سلام، پیام‌های شما با این صدا خوانده می‌شوند."
        "ar" -> "مَرْحَبًا بِكَ. هَذَا مِثَالٌ عَلَى صَوْتِ الرَّسَائِلِ."
        "zh" -> "你好，这是朗读消息时的声音。"
        "de" -> "Hallo, so klingen deine Nachrichten."
        "es" -> "Hola. Así sonarán tus mensajes."
        "pt" -> "Olá. É assim que suas mensagens vão soar."
        "ru" -> "Привет! Вот как будут звучать ваши сообщения."
        "it" -> "Ciao. Ecco come verranno letti i tuoi messaggi."
        else -> "Here’s how your messages sound."
    }
    val key get() = "$id/$version/$sha"
    fun preset(index: Int) = "$key/${speakers[index]}"
    fun index(preset: String?) = speakers.indexOfFirst { "$key/$it" == preset }
    fun matches(query: String, speaker: Int? = null): Boolean {
        val names = speaker?.let { speakers[it] } ?: speakers.joinToString(" ")
        val aliases = (speaker?.let { listOf(it) } ?: speakers.indices.toList()).joinToString(" ") {
            val l = locale(it)
            "${l.toLanguageTag()} ${l.displayName} ${l.getDisplayLanguage(l)} ${l.getDisplayName(java.util.Locale.ENGLISH)}"
        } + if (language.startsWith("fa")) " Farsi فارسی" else ""
        return "$name $family $id $aliases $names"
            .contains(query.trim(), ignoreCase = true)
    }
}

@Singleton
class VoicePacks @Inject constructor(
    @ApplicationContext val context: Context,
    val settings: SettingsRepository,
    http: OkHttpClient
) {
    val root = File(context.noBackupFilesDir, "voicepacks")
    val client by lazy {
        http.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }
    val catalog = MutableStateFlow<List<VoicePack>>(emptyList())
    val installed = MutableStateFlow<Set<String>>(emptySet())
    val error = MutableStateFlow<Int?>(null)
    val work by lazy { WorkManager.getInstance(context) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val engine = NeuralVoice(scope, root)
    val paused = MutableStateFlow<Set<String>>(emptySet())
    private val checked = mutableMapOf<String, List<Stamp>>()
    private data class Stamp(val inode: Long, val seconds: Long, val nanos: Long)
    private val ready = scope.async {
        // Restrict candidates to internal builds pending distribution clearance.
        if (BuildConfig.DEBUG || BuildConfig.INTERNAL_VOICES) {
            catalog.value = VoiceCatalogue(context,root).load()
                .filter { it.runtime == "1.13.3" && it.family in supportedFamilies }
            // eSpeak retains the first directory until process exit. Only collect
            // unused shared data at next start before any session can be opened.
            if (catalog.value.none { dir(it).exists() }) File(root, "shared").deleteRecursively()
            paused.value = catalog.value.filter { File(partial(it),"paused").exists() }.map { it.key }.toSet()
            // Do not put every other installed model's SHA pass on the speech path.
            val timing = SpeechTrace()
            refresh(discover = true)
            timing.mark("fileLookup")
        }
    }

    suspend fun awaitCatalog() = ready.await()
    fun dir(pack: VoicePack) = File(root, "packages/${pack.key}")
    fun partial(pack: VoicePack) = File(root, "downloads/${pack.sha}")
    fun compatible() = Process.is64Bit() && !context.getSystemService(ActivityManager::class.java).isLowRamDevice
    fun find(preset: String?) = catalog.value.firstOrNull { it.index(preset) >= 0 }
    private fun stamps(pack: VoicePack): List<Stamp>? {
        if (!compatible() || !dir(pack).isDirectory) return null
        return try {
            val base = dir(pack)
            pack.files.map { (name, size) ->
                val stat = android.system.Os.stat(engine.resource(base, name).path)
                if (!android.system.OsConstants.S_ISREG(stat.st_mode) || stat.st_size != size) return null
                if (android.os.Build.VERSION.SDK_INT >= 27) {
                    Stamp(stat.st_ino, stat.st_ctim.tv_sec, stat.st_ctim.tv_nsec)
                } else Stamp(stat.st_ino, stat.st_ctime, engine.resource(base, name).lastModified())
            }
        } catch (_: android.system.ErrnoException) { null }
    }

    @Synchronized fun valid(pack: VoicePack): Boolean {
        val state = stamps(pack) ?: return false
        if (checked[pack.key] == state) return true
        val timing = SpeechTrace()
        if (!intact(pack) || stamps(pack) != state) return false
        timing.mark("integrity")
        checked[pack.key] = state
        return true
    }

    // Entries for a package are ordered newest first. Keep older trusted records
    // available for existing installs until the new version passes inference.
    fun latest(p: VoicePack) = catalog.value.first { it.id == p.id }
    suspend fun migrateSelection(p: VoicePack) {
        if (latest(p) != p) return
        val selected = settings.getSettings().offlineVoice ?: return
        val old = find(selected) ?: return
        if (old == p || old.id != p.id) return
        val index = p.speakers.indexOf(old.speakers[old.index(selected)])
        if (index >= 0 && p.preset(index) in installed.value) {
            settings.updateSettings {
                if (it.offlineVoice == selected) it.copy(offlineVoice = p.preset(index)) else it
            }
        }
    }

    fun intact(p: VoicePack): Boolean = runCatching {
        if (stamps(p) == null) return false
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        for (name in p.files.keys.sorted()) digest.update(fileDigest(engine.resource(dir(p), name)))
        digest.digest().hex() == p.fingerprint
    }.getOrDefault(false)

    @Synchronized fun refresh(discover: Boolean = false) {
        installed.value = catalog.value.filter {
            if (discover) stamps(it) != null else valid(it)
        }.flatMap { p ->
            p.speakers.indices.filterNot { File(dir(p), ".hidden-$it").exists() }.map(p::preset)
        }.toSet()
    }

    suspend fun validateSelection() {
        awaitCatalog()
        val id = settings.getSettings().offlineVoice ?: return
        if (id !in installed.value || find(id)?.let(::valid) != true) {
            settings.updateSettings { if (it.offlineVoice == id) it.copy(offlineVoice = null) else it }
            error.value = com.flowmessage.R.string.voice_missing
        }
    }

    fun prewarm(id: String) = scope.launch {
        val pack = find(id) ?: return@launch
        try {
            if (id in installed.value && !engine.readyFor(id) && valid(pack)) {
                engine.prepareModel(pack, dir(pack)) { settings.getSettings().offlineVoice == id }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Playback reports setup failures through the existing error flow.
        } catch (_: LinkageError) {
            // Optional runtime unavailable.
        }
    }

    suspend fun select(id: String?) {
        awaitCatalog()
        engine.serial {
            if (id == null || id in installed.value && valid(requireNotNull(find(id)))) {
                settings.updateSettings { it.copy(offlineVoice = id) }
                engine.keep(find(id)?.key)
                if (id != null) prewarm(id)
            }
        }
    }

    suspend fun remove(p: VoicePack, index: Int) = engine.serial {
        val id = p.preset(index)
        engine.removePreview(p, dir(p), index)
        if (settings.getSettings().offlineVoice == id) {
            settings.updateSettings { it.copy(offlineVoice = null) }
            engine.keep(null)
            error.value = com.flowmessage.R.string.voice_removed
        }
        if (installed.value.none { it != id && p.index(it) >= 0 }) {
            engine.keep(null)
            synchronized(this@VoicePacks) { checked.remove(p.key) }
            if (!dir(p).deleteRecursively()) error.value = com.flowmessage.R.string.voice_failed
        } else {
            File(dir(p), ".hidden-$index").createNewFile()
        }
        refresh()
    }

    fun restore(p: VoicePack) = scope.launch {
        p.speakers.indices.forEach { File(dir(p), ".hidden-$it").delete() }
        refresh()
    }

    fun pause(p: VoicePack, discard: Boolean) = scope.launch {
        val folder = partial(p)
        folder.mkdirs()
        if (!discard) {
            File(folder,"paused").createNewFile()
            paused.update { it + p.key }
        }
        work.cancelUniqueWork(p.key).result.get()
        if (discard) {
            transferLock(p).withLock { folder.deleteRecursively() }
            paused.update { it - p.key }
        }
    }

    fun start(p: VoicePack, wifi: Boolean) = scope.launch {
        if (installed.value.any { p.index(it) >= 0 } || !compatible()) return@launch
        File(partial(p),"paused").delete()
        paused.update { it - p.key }
        val job = OneTimeWorkRequestBuilder<VoiceWorker>()
            .setInputData(workDataOf("key" to p.key, "wifi" to wifi))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(
                if (wifi) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
            .addTag("voices").addTag(p.key).build()
        work.enqueueUniqueWork(p.key, ExistingWorkPolicy.KEEP, job)
    }
}

internal val supportedFamilies = setOf("KittenTTS", "Kokoro", "Nabra", "Piper")
