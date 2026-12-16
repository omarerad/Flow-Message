package com.flowmessage.data.local

import android.content.Context
import com.flowmessage.data.repository.LinkPreviewRepository
import com.flowmessage.ui.avatar.OfflineAvatarCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Safely calculates and clears only disposable temporary/cache data.
 * Never touches SMS/MMS databases, user preferences, backups, fonts, or persistent media.
 */
object TemporaryCacheManager {

    suspend fun calculateTemporaryBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        var total = 0L
        total += dirSize(appContext.cacheDir)
        appContext.filesDir.listFiles()?.forEach { file ->
            if (file.isFile && isDisposableWallpaperCache(file.name)) {
                total += file.length()
            }
        }
        total
    }

    suspend fun clearTemporaryData(
        context: Context,
        linkPreviewRepository: LinkPreviewRepository? = null
    ): Long = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val beforeBytes = calculateTemporaryBytes(appContext)

        runCatching { OfflineAvatarCache.clearImageCache(appContext) }
        runCatching { linkPreviewRepository?.clearCache() }

        appContext.cacheDir.listFiles()?.forEach { child ->
            runCatching { child.deleteRecursively() }
        }
        appContext.filesDir.listFiles()?.forEach { file ->
            if (file.isFile && isDisposableWallpaperCache(file.name)) {
                runCatching { file.delete() }
            }
        }

        val afterBytes = calculateTemporaryBytes(appContext)
        (beforeBytes - afterBytes).coerceAtLeast(0L)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.0f KB", kb.coerceAtLeast(1.0))
        val mb = kb / 1024.0
        return String.format("%.2f MB", mb)
    }

    private fun isDisposableWallpaperCache(name: String): Boolean {
        return name.endsWith("_cache.jpg") ||
            name.endsWith("_monochrome_cache.jpg") ||
            name.contains("_blur_") ||
            name.endsWith("_blur.sig")
    }

    private fun dirSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        var sum = 0L
        file.listFiles()?.forEach { child ->
            sum += dirSize(child)
        }
        return sum
    }
}
