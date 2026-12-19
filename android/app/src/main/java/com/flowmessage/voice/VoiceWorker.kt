package com.flowmessage.voice

import android.content.Context
import android.os.SystemClock
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.flowmessage.R
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

private val slots = Semaphore(3)
private val reservations = mutableMapOf<String,Long>()
internal val transferLocks = java.util.concurrent.ConcurrentHashMap<String,Mutex>()
internal fun transferLock(p: VoicePack) = transferLocks.computeIfAbsent(p.sha) { Mutex() }

@HiltWorker
class VoiceWorker @AssistedInject constructor(
    @Assisted context: Context, @Assisted params: WorkerParameters,
    private val packs: VoicePacks
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        packs.awaitCatalog()
        val pack = packs.catalog.value.firstOrNull { it.key == inputData.getString("key") }
            ?: return@withContext Result.failure()
        slots.withPermit {
            transferLock(pack).withLock {
                if (File(packs.partial(pack),"paused").exists()) return@withLock Result.success()
                install(pack)
            }
        }
    }

    private suspend fun phase(label: Int, bytes: Long = 0) {
        setProgress(workDataOf("phase" to label, "bytes" to bytes))
    }

    private suspend fun install(p: VoicePack): Result {
        val folder = packs.partial(p)
        val archive = File(folder, "archive")
        val stage = File(packs.root, "staging/${p.sha}")
        val target = packs.dir(p)
        var failure = R.string.voice_download_failed
        try {
            if (!packs.compatible()) return Result.failure(workDataOf("error" to R.string.voice_device))
            folder.mkdirs()
            stage.deleteRecursively()
            synchronized(reservations) {
                val needed = p.size + p.unpacked
                if (folder.usableSpace < needed + reservations.values.sum() + 64L * 1024 * 1024)
                    return Result.failure(workDataOf("error" to R.string.voice_storage))
                reservations[p.sha] = needed
            }
            if (archive.length() != p.size) download(p, archive)
            phase(R.string.voice_verifying)
            failure = R.string.voice_invalid
            check(archive.length() == p.size && checksum(archive) == p.sha)
            phase(R.string.voice_extracting)
            check(stage.mkdirs())
            extract(p, archive, stage)
            phase(R.string.voice_installing)
            packs.engine.verify(p, stage)
            currentCoroutineContext().ensureActive()
            target.parentFile?.mkdirs()
            packs.engine.serial {
                if (target.exists() && !packs.intact(p)) {
                    packs.engine.keep(null)
                    check(target.deleteRecursively())
                }
                if (!target.exists()) check(stage.renameTo(target))
                packs.refresh()
                packs.migrateSelection(p)
            }
            folder.deleteRecursively()
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (failure == R.string.voice_download_failed && runAttemptCount < 3) return Result.retry()
        } catch (_: LinkageError) {
            failure = R.string.voice_device
        } catch (_: Exception) {
            // Never surface native or network exception contents.
        } finally {
            synchronized(reservations) { reservations.remove(p.sha) }
            stage.deleteRecursively()
        }
        if (failure == R.string.voice_invalid) folder.deleteRecursively()
        return Result.failure(workDataOf("error" to failure))
    }

    private suspend fun download(p: VoicePack, archive: File) {
        val validator = archive.resolveSibling("etag")
        var tag = validator.takeIf { it.isFile }?.readText().orEmpty()
        var offset = archive.length().takeIf { it in 1 until p.size && tag.startsWith('"') } ?: 0L
        var url = p.url.toHttpUrl()
        repeat(6) {
            currentCoroutineContext().ensureActive()
            require(url.isHttps && url.port == 443 && url.host in setOf("github.com", "release-assets.githubusercontent.com"))
            val request = Request.Builder().url(url).header("Accept-Encoding", "identity")
            if (offset > 0) request.header("Range", "bytes=$offset-").header("If-Range", tag)
            packs.client.newCall(request.build()).execute().use { response ->
                if (response.isRedirect) {
                    url = requireNotNull(url.resolve(requireNotNull(response.header("Location"))))
                    return@repeat
                }
                if (response.code == 206 && offset > 0 && response.header("ETag") == tag &&
                    response.header("Content-Range") == "bytes $offset-${p.size-1}/${p.size}") {
                    // Exact continuation of the same object.
                } else if (response.code == 200) {
                    offset = 0
                    archive.delete()
                    tag = response.header("ETag").orEmpty()
                    validator.writeText(tag)
                } else if (offset > 0) {
                    offset = 0
                    return@repeat
                } else throw IOException()
                val buffer = ByteArray(65536)
                var last = 0L
                val input = response.body.byteStream()
                java.io.FileOutputStream(archive, offset > 0).buffered().use { out ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        offset += n
                        check(offset <= p.size)
                        out.write(buffer, 0, n)
                        val now = SystemClock.elapsedRealtime()
                        if (now-last >= 400) {
                            phase(R.string.voice_downloading, offset)
                            last = now
                        }
                    }
                }
                if (offset != p.size) throw IOException()
                return
            }
        }
        throw IOException()
    }
}

internal fun checksum(file: File) = fileDigest(file).hex()

internal fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

internal fun fileDigest(file: File): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    java.security.DigestInputStream(file.inputStream(), digest).use { input ->
        val buffer = ByteArray(65536)
        while (input.read(buffer) >= 0) Unit
    }
    return digest.digest()
}

internal suspend fun extract(p: VoicePack, archive: File, stage: File) {
    val remaining = p.files.toMutableMap()
    TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered())).use { tar ->
        while (true) {
            currentCoroutineContext().ensureActive()
            val entry = tar.nextEntry ?: break
            require(entry.name.startsWith(p.id + "/") && !entry.isLink && !entry.isSymbolicLink)
            if (entry.isDirectory) continue
            val name = entry.name.substringAfter('/')
            // These upstream files include a Python utility. Discard them in the
            // stream, before any path is resolved or file created on the device.
            if (p.family == "Kokoro" && (name.startsWith("dict/") || name.endsWith(".fst"))) continue
            require(entry.isFile && !entry.isSparse && remaining.remove(name) == entry.size)
            val dest = File(stage, name)
            require(dest.canonicalPath.startsWith(stage.canonicalPath + File.separator))
            dest.parentFile?.mkdirs()
            check(dest.createNewFile())
            dest.outputStream().buffered().use { check(tar.copyTo(it) == entry.size) }
        }
    }
    check(remaining.isEmpty())
}
