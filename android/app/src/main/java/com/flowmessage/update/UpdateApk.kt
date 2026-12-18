package com.flowmessage.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.StatFs
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl

class UpdateFileProvider : androidx.core.content.FileProvider()
internal class InsufficientUpdateSpace : IOException()
internal class InterruptedUpdate : IOException()

internal class UpdateApk @Inject constructor(private val network: GitHubUpdates) {
    fun verifiedFile(context: Context) = File(context.filesDir, "verified-update/update.apk")
    fun partialFile(context: Context) = File(context.filesDir, "update-download/update.partial.apk")

    suspend fun download(
        context: Context,
        installed: InstalledApp,
        release: UpdateRelease,
        progress: (Long, Long?) -> Unit
    ) = withContext(Dispatchers.IO) {
        val job = currentCoroutineContext()[Job]
        val part = partialFile(context)
        val target = verifiedFile(context)
        val expectedSize = release.metadata.apkSize
        if (part.length() > expectedSize) part.delete()
        val offset = part.length().coerceAtMost(expectedSize)
        if (StatFs(context.filesDir.path).availableBytes < expectedSize - offset + 2L * 1024 * 1024) {
            throw InsufficientUpdateSpace()
        }
        part.parentFile?.mkdirs()
        if (offset < expectedSize) {
            network.asset(release.downloadUrl.toHttpUrl(), offset) { response ->
                val append = response.code == 206 && offset > 0
                if (!append && response.code != 200) throw InterruptedUpdate()
                val start = if (append) offset else 0L
                if (append && !validRange(response.header("Content-Range"), offset, expectedSize)) {
                    throw InvalidRelease()
                }
                if (!append && offset > 0 && StatFs(context.filesDir.path).availableBytes < expectedSize - offset) {
                    throw InsufficientUpdateSpace()
                }
                val body = response.body
                val length = body.contentLength()
                if (length >= 0 && length != expectedSize - start) throw InvalidRelease()
                body.byteStream().use { input ->
                    part.outputStreamFor(append).buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var downloaded = start
                        var lastProgress = -1L
                        val total = expectedSize.takeIf { length > 0 }
                        progress(downloaded, total)
                        while (true) {
                            job?.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloaded += count
                            if (downloaded > expectedSize) throw InvalidRelease()
                            output.write(buffer, 0, count)
                            val tick = android.os.SystemClock.elapsedRealtime()
                            if (lastProgress < 0 || tick - lastProgress >= 150 || downloaded == expectedSize) {
                                progress(downloaded, total)
                                lastProgress = tick
                            }
                        }
                        if (downloaded != expectedSize) throw InterruptedUpdate()
                    }
                }
            }
        }
        progress(expectedSize, expectedSize)
        job?.ensureActive()
        if (!verify(context, installed, release, part)) throw InvalidRelease()
        target.parentFile?.mkdirs()
        if (target.exists() && !target.delete()) throw IOException()
        if (!part.renameTo(target)) throw IOException()
    }

    suspend fun verify(context: Context, installed: InstalledApp, release: UpdateRelease, file: File): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val metadata = release.metadata
                if (!file.isFile || file.length() != metadata.apkSize ||
                    metadata.versionCode <= installed.code || metadata.minSdk > Build.VERSION.SDK_INT ||
                    !metadata.validFor(context.packageName)) {
                    return@withContext false
                }
                if (!checksum(file).equals(metadata.sha256, ignoreCase = true)) return@withContext false
                val pm = context.packageManager
                val archive = archiveInfo(pm, file) ?: return@withContext false
                val minimum = archive.applicationInfo?.minSdkVersion ?: return@withContext false
                val installedSigners = signers(packageInfo(pm, context.packageName))
                archive.packageName == context.packageName &&
                    PackageInfoCompat.getLongVersionCode(archive) == metadata.versionCode &&
                    archive.versionName == metadata.versionName &&
                    minimum == metadata.minSdk && minimum <= Build.VERSION.SDK_INT &&
                    installedSigners.isNotEmpty() && signers(archive) == installedSigners &&
                    supportsAbi(file)
            } catch (_: IOException) {
                false
            } catch (_: PackageManager.NameNotFoundException) {
                false
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalArgumentException) {
                false
            }
        }

    companion object {
        private fun File.outputStreamFor(append: Boolean) = java.io.FileOutputStream(this, append)

        private fun checksum(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val bytes = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(bytes)
                    if (count < 0) break
                    digest.update(bytes, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
        }

        private fun supportsAbi(file: File): Boolean = ZipFile(file).use { archive ->
            val abi = archive.entries().asSequence().map { it.name }
                .filter { it.startsWith("lib/") && it.endsWith(".so") }
                .map { it.substringAfter('/').substringBefore('/') }.toSet()
            abi.isEmpty() || Build.SUPPORTED_ABIS.any(abi::contains)
        }

        @Suppress("DEPRECATION")
        private fun signingFlags(): Int = if (Build.VERSION.SDK_INT >= 28) {
            // Some Android 10 builds only populate archive signingInfo with both flags.
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else PackageManager.GET_SIGNATURES

        @Suppress("DEPRECATION")
        private fun signers(info: PackageInfo): Set<String> {
            val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
            return signatures.orEmpty().map { it.toCharsString() }.toSet()
        }

        @Suppress("DEPRECATION")
        private fun packageInfo(pm: PackageManager, name: String): PackageInfo =
            pm.getPackageInfo(name, signingFlags())

        @Suppress("DEPRECATION")
        private fun archiveInfo(pm: PackageManager, file: File): PackageInfo? =
            pm.getPackageArchiveInfo(file.path, signingFlags())
    }
}

internal fun validRange(header: String?, start: Long, total: Long): Boolean =
    header == "bytes $start-${total - 1}/$total"
