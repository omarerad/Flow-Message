package com.flowmessage.ui.avatar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.flowmessage.data.model.ContactAvatarStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale

object OfflineAvatarCache {

    private const val SEED_PREFS_NAME = "flow_avatar_seeds"
    private const val CACHE_DIR_NAME = "generated_avatars"
    private const val AVATAR_SIZE_PX = 128

    private const val DISK_LIMIT_BYTES = 16L * 1024 * 1024
    private val seedMemoryCache = LruCache<String, Long>(512)
    private val memoryCache = LruCache<String, ImageBitmap>(160)
    private val generationLocks = Array(16) { Mutex() }
    private val renderDispatcher = Dispatchers.Default.limitedParallelism(2)
    private val diskLock = Any()
    private var cacheGeneration = 0L
    private var writesUntilPrune = 0

    fun normalizeContactKey(address: String?, name: String?): String {
        val rawAddr = address?.trim().orEmpty()
        if (rawAddr.isNotEmpty()) {
            val digits = rawAddr.filter { it.isDigit() }
            if (digits.length >= 7) {
                return "tel:" + if (digits.length > 10) digits.takeLast(10) else digits
            }
            return "addr:" + rawAddr.lowercase(Locale.US)
        }
        val cleanName = name?.trim()?.lowercase(Locale.US).orEmpty()
        return if (cleanName.isNotEmpty()) "name:$cleanName" else "anon:default"
    }

    fun hashToSeed(normalizedKey: String): Long {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(normalizedKey.toByteArray(Charsets.UTF_8))
        return ByteBuffer.wrap(digest, 0, 8).long
    }

    private fun resolveSeed(context: Context, normalizedKey: String): Long {
        seedMemoryCache.get(normalizedKey)?.let { return it }
        val derived = hashToSeed(normalizedKey)
        val prefs = context.getSharedPreferences(SEED_PREFS_NAME, Context.MODE_PRIVATE)
        // Honor seeds saved by previous versions. New seeds are deterministic.
        return prefs.getLong(derived.toString(16), derived).also {
            seedMemoryCache.put(normalizedKey, it)
        }
    }

    fun resolveEffectiveStyle(style: ContactAvatarStyle, seed: Long): ContactAvatarStyle {
        if (style != ContactAvatarStyle.RANDOMIZED) return style
        val pool = ContactAvatarStyle.ADDITIONAL_ILLUSTRATION_STYLES
        val mixed = (seed xor 6364136223846793005L) ushr 1
        return pool[(mixed % pool.size).toInt()]
    }

    fun buildCacheKey(seed: Long, style: ContactAvatarStyle, isMonochrome: Boolean): String {
        val effectiveStyle = resolveEffectiveStyle(style, seed)
        val monoTag = if (isMonochrome) "m" else "c"
        return "v${OfflineAvatarEngine.ENGINE_VERSION}_${effectiveStyle.id}_${seed.toString(16)}_$monoTag"
    }

    fun getCachedAvatar(
        address: String?,
        name: String?,
        style: ContactAvatarStyle,
        isMonochrome: Boolean
    ): ImageBitmap? {
        val seed = seedMemoryCache.get(normalizeContactKey(address, name)) ?: return null
        return memoryCache.get(buildCacheKey(seed, style, isMonochrome))
    }

    suspend fun getOrGenerate(
        context: Context,
        address: String?,
        name: String?,
        style: ContactAvatarStyle,
        isMonochrome: Boolean
    ): ImageBitmap? {
        if (!style.isGeneratedIllustrationStyle) return null
        val normalizedKey = normalizeContactKey(address, name)
        val appContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            val seed = resolveSeed(appContext, normalizedKey)
            val effectiveStyle = resolveEffectiveStyle(style, seed)
            val cacheKey = buildCacheKey(seed, effectiveStyle, isMonochrome)
            val lock = generationLocks[(cacheKey.hashCode() and Int.MAX_VALUE) % generationLocks.size]
            lock.withLock {
                memoryCache.get(cacheKey)?.let { return@withLock it }
                val generation = synchronized(diskLock) { cacheGeneration }
                val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)
                val diskFile = File(cacheDir, "$cacheKey.png")
                val loaded = if (diskFile.isFile) BitmapFactory.decodeFile(diskFile.absolutePath) else null
                val bitmap = loaded ?: withContext(renderDispatcher) {
                    OfflineAvatarEngine.renderToBitmap(seed, effectiveStyle, AVATAR_SIZE_PX, isMonochrome)
                }
                val image = bitmap.asImageBitmap()
                synchronized(diskLock) {
                    if (cacheGeneration == generation) {
                        memoryCache.put(cacheKey, image)
                        if (loaded == null) {
                            runCatching {
                                cacheDir.mkdirs()
                                FileOutputStream(diskFile).use { bitmap.compress(Bitmap.CompressFormat.PNG, 95, it) }
                                if (writesUntilPrune == 0) pruneDiskCache(cacheDir)
                                writesUntilPrune = (writesUntilPrune + 1) % 32
                            }
                        } else {
                            diskFile.setLastModified(System.currentTimeMillis())
                        }
                    }
                }
                image
            }
        }
    }

    private fun pruneDiskCache(directory: File) {
        val files = directory.listFiles { file -> file.isFile && file.extension == "png" }.orEmpty()
        var bytes = files.sumOf(File::length)
        if (bytes <= DISK_LIMIT_BYTES) return
        for (file in files.sortedBy(File::lastModified)) {
            val length = file.length()
            if (file.delete()) bytes -= length
            if (bytes <= DISK_LIMIT_BYTES) break
        }
    }

    fun clearImageCache(context: Context) = synchronized(diskLock) {
        cacheGeneration++
        writesUntilPrune = 0
        memoryCache.evictAll()
        File(context.applicationContext.cacheDir, CACHE_DIR_NAME).deleteRecursively()
    }
}
