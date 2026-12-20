package com.flowmessage.data.repository.impl

import android.annotation.SuppressLint
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.AtomicFile
import android.util.Log
import android.view.WindowInsets
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.flowmessage.data.local.SettingsDataStore
import com.flowmessage.data.model.WallpaperInfo
import com.flowmessage.data.model.WallpaperMethod
import com.flowmessage.data.repository.SmsEvent
import com.flowmessage.data.repository.SmsEventBus
import com.flowmessage.data.repository.WallpaperRepository
import com.flowmessage.system.FROSTED_BACKDROP_BLUR_DP
import com.flowmessage.system.WallpaperBlur
import com.flowmessage.system.WallpaperHeaderPalette
import com.flowmessage.system.WallpaperViewport
import com.flowmessage.system.computeBitmapSignature
import com.flowmessage.system.createDownscaledBlurredBitmap
import com.flowmessage.system.createWallpaperBlurBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

@Singleton
class WallpaperRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val smsEventBus: SmsEventBus,
    private val settingsDataStore: SettingsDataStore
) : WallpaperRepository {

    companion object {
        private const val TAG = "WallpaperRepository"
        private const val PREFIX_SYSTEM = "system_wallpaper"
        private const val PREFIX_CUSTOM = "custom_wallpaper"
        private const val CACHE_VERSION = 1
    }

    private data class ProcessedWallpaperAssets(
        val cacheFile: File,
        val monochromeFile: File?,
        val frostedModalFile: File?,
        val luminance: Float,
        val isDarkWallpaper: Boolean,
        val headerTintColorArgb: Int?,
        val adaptiveHeaderTintColorArgb: Int?,
        val dominantColorArgb: Int?
    )

    private var cachedWallpaper: Pair<String, WallpaperInfo>? = null
    private var wallpaperViewport: WallpaperViewport? = null
    private val refreshMutex = Mutex()
    private val headerPalette = WallpaperHeaderPalette()

    override fun observeWallpaperChanged(viewport: WallpaperViewport): Flow<WallpaperInfo> = callbackFlow {
        val changes = Channel<Unit>(Channel.CONFLATED)
        launch {
            val start = android.os.SystemClock.elapsedRealtime()
            trySend(getWallpaperInfo(forceRefresh = false, viewport = viewport))
            com.flowmessage.util.StartupProfiler.logStage(
                "wallpaper_ready", android.os.SystemClock.elapsedRealtime() - start
            )
            for (change in changes) {
                trySend(getWallpaperInfo(forceRefresh = true, viewport = viewport))
            }
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_WALLPAPER_CHANGED) {
                    changes.trySend(Unit)
                }
            }
        }

        val filter = IntentFilter(Intent.ACTION_WALLPAPER_CHANGED)
        runCatching {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }

        var colorsListener: WallpaperManager.OnColorsChangedListener? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                val listener = WallpaperManager.OnColorsChangedListener { _, which ->
                    if ((which and WallpaperManager.FLAG_SYSTEM) != 0) {
                        changes.trySend(Unit)
                    }
                }
                val wm = context.getSystemService(Context.WALLPAPER_SERVICE) as? WallpaperManager
                wm?.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
                colorsListener = listener
            }
        }

        launch {
            smsEventBus.events.collect { event ->
                if (event is SmsEvent.WallpaperChanged) {
                    changes.trySend(Unit)
                }
            }
        }

        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 && colorsListener != null) {
                runCatching {
                    val wm = context.getSystemService(Context.WALLPAPER_SERVICE) as? WallpaperManager
                    wm?.removeOnColorsChangedListener(colorsListener)
                }
            }
        }
    }.distinctUntilChanged()

    override suspend fun getWallpaperInfo(forceRefresh: Boolean): WallpaperInfo =
        getWallpaperInfo(forceRefresh, viewport = null)

    private suspend fun getWallpaperInfo(forceRefresh: Boolean, viewport: WallpaperViewport?): WallpaperInfo = refreshMutex.withLock {
        if (viewport != null) wallpaperViewport = viewport
        withContext(Dispatchers.IO) { loadWallpaperInfo(forceRefresh) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun loadWallpaperInfo(refreshColors: Boolean = false): WallpaperInfo {
        val customUri = settingsDataStore.getSettings().activeCustomWallpaperUri
        if (!customUri.isNullOrBlank()) {
            loadCustomWallpaperInfo(customUri)?.let { return it }
        }

        return try {
            val manager = WallpaperManager.getInstance(context)
            val revision = cacheRevision(
                "system:${manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)}:${manager.getWallpaperId(WallpaperManager.FLAG_LOCK)}"
            )
            val cached = readWallpaperInfo(PREFIX_SYSTEM, revision)
            // A previous launch may have cached a temporary failure to read a static wallpaper.
            val retryLegacyBitmap = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                cached?.hasBitmap == false && !cached.isLiveWallpaper && cachedWallpaper?.first != revision
            if (cached != null && !retryLegacyBitmap) {
                // Color callbacks can arrive after the initial wallpaper broadcast. For an OS-
                // rendered wallpaper, update its palette without attempting another extraction.
                val info = if (!cached.hasBitmap && (refreshColors || cached.isLiveWallpaper)) {
                    withSystemWallpaperColors(manager, cached)
                } else cached
                return rememberWallpaperInfo(PREFIX_SYSTEM, revision, info, persist = info != cached)
            }

            val isLive = manager.wallpaperInfo != null
            val assets = if (isLive) null else extractWallpaperAssets(manager)
            val info = buildWallpaperInfo(
                assets = assets,
                isCustomWallpaper = false,
                isLiveWallpaper = isLive,
                luminance = assets?.luminance ?: 0.5f,
                isDarkWallpaper = assets?.isDarkWallpaper ?: false,
                supportsDarkText = null,
                headerTintColorArgb = assets?.headerTintColorArgb
            )
            rememberWallpaperInfo(PREFIX_SYSTEM, revision, withSystemWallpaperColors(manager, info))
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            settingsDataStore.setMirroredWallpaperHasBitmap(false)
            WallpaperInfo(
                supported = false,
                hasBitmap = false,
                method = WallpaperMethod.WINDOW,
                sdkVersion = Build.VERSION.SDK_INT,
                message = error.message
            )
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun extractWallpaperAssets(manager: WallpaperManager): ProcessedWallpaperAssets? {
        return try {
            val extracted = extractSystemWallpaperBitmap(manager) ?: return null
            try {
                processBitmapForWallpaper(extracted.bitmap, PREFIX_SYSTEM)
            } finally {
                if (extracted.ownsBitmap && !extracted.bitmap.isRecycled) extracted.bitmap.recycle()
            }
        } catch (error: SecurityException) {
            Log.i(TAG, "Using window wallpaper because Android restricts bitmap access")
            null
        } catch (error: OutOfMemoryError) {
            Log.w(TAG, "Could not process wallpaper bitmap", error)
            null
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            Log.w(TAG, "Could not extract wallpaper bitmap", error)
            null
        }
    }

    private fun withSystemWallpaperColors(manager: WallpaperManager, info: WallpaperInfo): WallpaperInfo {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return info
        val colors = runCatching { manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) }.getOrNull() ?: return info
        val primary = colors.primaryColor.toArgb()
        val supportsDarkText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
        } else {
            Color.luminance(primary) >= 0.48f
        }
        val luminance = if (supportsDarkText) 0.75f else 0.25f
        return info.copy(
            isDarkWallpaper = if (info.hasBitmap) info.isDarkWallpaper else !supportsDarkText,
            luminance = if (info.hasBitmap) info.luminance else luminance,
            supportsDarkText = supportsDarkText,
            headerTintColorArgb = if (info.hasBitmap) info.headerTintColorArgb ?: primary else primary,
            dominantColorArgb = info.dominantColorArgb ?: primary
        )
    }

    private fun cacheRevision(source: String): String =
        "$CACHE_VERSION:${Build.VERSION.SDK_INT}:${context.resources.displayMetrics.densityDpi}:$source"

    private fun customRevision(file: File): String =
        cacheRevision("custom:${file.lastModified()}:${file.length()}")

    private fun metadataFile(prefix: String) = AtomicFile(File(context.filesDir, "${prefix}_info"))

    private fun readWallpaperInfo(prefix: String, revision: String): WallpaperInfo? {
        cachedWallpaper?.let { (key, info) -> if (key == revision) return info }
        val info = runCatching {
            val entry = metadataFile(prefix).readFully().decodeToString()
            if (entry.substringBefore('\n') == revision) {
                Json.decodeFromString<WallpaperInfo>(entry.substringAfter('\n'))
            } else null
        }.getOrNull() ?: return null
        if (!info.hasBitmap) return info
        // The metadata is usable only while every asset still belongs to the saved revision.
        return info.takeIf {
            listOf(it.uri, it.monochromeUri, it.frostedModalUri).all { rawUri ->
                val uri = rawUri?.let(Uri::parse) ?: return@all false
                val file = uri.path?.let(::File) ?: return@all false
                file.length() > 0L && file.lastModified().toString() == uri.getQueryParameter("t")
            }
        }
    }

    private suspend fun rememberWallpaperInfo(
        prefix: String,
        revision: String,
        sourceInfo: WallpaperInfo,
        persist: Boolean = true
    ): WallpaperInfo {
        val info = ensureWallpaperBlurAssets(prefix, revision, sourceInfo)
        if (cachedWallpaper?.second?.hasBitmap != info.hasBitmap) {
            settingsDataStore.setMirroredWallpaperHasBitmap(info.hasBitmap)
        }
        cachedWallpaper = revision to info
        if ((persist || info != sourceInfo) && info.supported) {
            runCatching {
                val cache = metadataFile(prefix)
                val entry = "$revision\n${Json.encodeToString(info)}".encodeToByteArray()
                val stream = cache.startWrite()
                try {
                    stream.write(entry)
                    cache.finishWrite(stream)
                } catch (error: Exception) {
                    cache.failWrite(stream)
                    throw error
                }
            }.onFailure { Log.w(TAG, "Could not save wallpaper metadata", it) }
        }
        return info
    }

    private suspend fun ensureWallpaperBlurAssets(prefix: String, revision: String, info: WallpaperInfo): WallpaperInfo {
        val source = info.uri?.let(Uri::parse) ?: return info
        val sourceFile = source.path?.let(::File) ?: return info
        val metrics = context.resources.displayMetrics
        val viewport = wallpaperViewport ?: WallpaperViewport(metrics.widthPixels, metrics.heightPixels, metrics.density)
        val key = "$revision:${source.getQueryParameter("t")}:${viewport.widthPx}x${viewport.heightPx}@${viewport.density}"
        val blurFile = wallpaperBlurFile(prefix, WallpaperBlur.BLUR)
        val frostedFile = wallpaperBlurFile(prefix, WallpaperBlur.FROSTED)
        val hasBlur = matchesWallpaperBlur(info.blurredUri, blurFile, key)
        val hasFrosted = matchesWallpaperBlur(info.frostedBlurredUri, frostedFile, key)
        if (hasBlur && hasFrosted) return info

        return withContext(Dispatchers.Default) {
            val bitmap = decodeSampledFile(sourceFile, maxDim = 1080)
            try {
                info.copy(
                    blurredUri = if (hasBlur) info.blurredUri else cacheWallpaperBlur(bitmap, blurFile, key, viewport, WallpaperBlur.BLUR),
                    frostedBlurredUri = if (hasFrosted) info.frostedBlurredUri else cacheWallpaperBlur(bitmap, frostedFile, key, viewport, WallpaperBlur.FROSTED)
                )
            } finally {
                bitmap?.recycle()
            }
        }
    }

    private fun wallpaperBlurFile(prefix: String, blur: WallpaperBlur): File =
        File(context.filesDir, "${prefix}_${blur.cacheName}.png")

    private fun matchesWallpaperBlur(rawUri: String?, file: File, key: String): Boolean {
        val uri = rawUri?.let(Uri::parse) ?: return false
        return uri.path == file.absolutePath && uri.getQueryParameter("blur") == key &&
            file.length() > 0L && uri.getQueryParameter("t") == file.lastModified().toString()
    }

    private fun cacheWallpaperBlur(
        source: Bitmap?,
        file: File,
        key: String,
        viewport: WallpaperViewport,
        blur: WallpaperBlur
    ): String? {
        val bitmap = source?.let { createWallpaperBlurBitmap(it, viewport, blur, Build.VERSION.SDK_INT) } ?: return null
        val cache = AtomicFile(file)
        return try {
            val output = cache.startWrite()
            try {
                // Keep smooth color ramps free of JPEG blocks and chroma subsampling.
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                cache.finishWrite(output)
            } catch (error: Exception) {
                cache.failWrite(output)
                throw error
            } catch (error: OutOfMemoryError) {
                cache.failWrite(output)
                throw error
            }
            Uri.fromFile(file).buildUpon()
                .appendQueryParameter("t", file.lastModified().toString())
                .appendQueryParameter("blur", key)
                .build()
                .toString()
        } catch (error: Exception) {
            Log.w(TAG, "Could not cache ${blur.cacheName} wallpaper", error)
            null
        } catch (error: OutOfMemoryError) {
            Log.w(TAG, "OOM caching ${blur.cacheName} wallpaper", error)
            null
        } finally {
            bitmap.recycle()
        }
    }

    override suspend fun importCustomWallpaper(sourceUri: Uri): Result<WallpaperInfo> = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = decodeSampledBitmapFromUri(sourceUri, maxDim = 1080)
                    ?: error("Unable to decode selected image")
                try {
                    // Force fresh blur regeneration for new fallback image
                    File(context.filesDir, "${PREFIX_CUSTOM}_blur.sig").delete()
                    val assets = processBitmapForWallpaper(bitmap, PREFIX_CUSTOM)
                    val info = buildWallpaperInfo(
                        assets = assets,
                        isCustomWallpaper = true,
                        isLiveWallpaper = false,
                        luminance = assets.luminance,
                        isDarkWallpaper = assets.isDarkWallpaper,
                        supportsDarkText = !assets.isDarkWallpaper,
                        headerTintColorArgb = assets.headerTintColorArgb
                    )
                    settingsDataStore.updateSettings { current ->
                        current.copy(customWallpaperUri = info.uri, useSystemWallpaper = false, wallpaperBackground = true)
                    }
                    val cachedInfo = rememberWallpaperInfo(PREFIX_CUSTOM, customRevision(assets.cacheFile), info)
                    smsEventBus.tryEmit(SmsEvent.WallpaperChanged)
                    cachedInfo
                } finally {
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }
    }

    override suspend fun selectWallpaperSource(useSystem: Boolean) = refreshMutex.withLock {
        settingsDataStore.updateSettings { current ->
            if (!useSystem && current.customWallpaperUri.isNullOrBlank()) current
            else current.copy(useSystemWallpaper = useSystem, wallpaperBackground = true)
        }
        smsEventBus.tryEmit(SmsEvent.WallpaperChanged)
        Unit
    }

    override suspend fun clearCustomWallpaper(): WallpaperInfo = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            settingsDataStore.updateSettings { current ->
                current.copy(customWallpaperUri = null)
            }
            metadataFile(PREFIX_CUSTOM).delete()
            listOf(
                "${PREFIX_CUSTOM}_cache.jpg",
                "${PREFIX_CUSTOM}_monochrome_cache.jpg",
                "${PREFIX_CUSTOM}_blur_36.jpg",
                "${PREFIX_CUSTOM}_blur_64.jpg",
                "${PREFIX_CUSTOM}_frosted_modal.jpg",
                "${PREFIX_CUSTOM}_blur.sig"
            ).forEach { File(context.filesDir, it).delete() }
            WallpaperBlur.entries.forEach { AtomicFile(wallpaperBlurFile(PREFIX_CUSTOM, it)).delete() }
            cachedWallpaper = null
            loadWallpaperInfo().also {
                smsEventBus.tryEmit(SmsEvent.WallpaperChanged)
            }
        }
    }

    private suspend fun loadCustomWallpaperInfo(rawUri: String): WallpaperInfo? {
        val filePath = runCatching { Uri.parse(rawUri).path }.getOrNull()
            ?: rawUri.substringBefore('?').removePrefix("file://")
        val sourceFile = File(filePath).takeIf { it.exists() && it.length() > 0L }
            ?: File(context.filesDir, "${PREFIX_CUSTOM}_cache.jpg").takeIf { it.exists() && it.length() > 0L }
            ?: return null

        val revision = customRevision(sourceFile)
        readWallpaperInfo(PREFIX_CUSTOM, revision)?.let {
            return rememberWallpaperInfo(PREFIX_CUSTOM, revision, it, persist = false)
        }
        val bitmap = decodeSampledFile(sourceFile, maxDim = 1080) ?: return null
        return try {
            val assets = processBitmapForWallpaper(bitmap, PREFIX_CUSTOM)
            buildWallpaperInfo(
                assets = assets,
                isCustomWallpaper = true,
                isLiveWallpaper = false,
                luminance = assets.luminance,
                isDarkWallpaper = assets.isDarkWallpaper,
                supportsDarkText = !assets.isDarkWallpaper,
                headerTintColorArgb = assets.headerTintColorArgb
            ).let { rememberWallpaperInfo(PREFIX_CUSTOM, customRevision(assets.cacheFile), it) }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private data class ExtractedBitmap(val bitmap: Bitmap, val ownsBitmap: Boolean)

    @SuppressLint("MissingPermission")
    private fun extractSystemWallpaperBitmap(wallpaperManager: WallpaperManager): ExtractedBitmap? {
        try {
            val pfd = wallpaperManager.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)
            if (pfd != null) {
                pfd.use {
                    decodeSampledFromFileDescriptor(it.fileDescriptor, maxDim = 1080)?.let { bmp ->
                        return ExtractedBitmap(bmp, ownsBitmap = true)
                    }
                }
            }
        } catch (e: Exception) {
            Log.i(TAG, "getWallpaperFile(FLAG_SYSTEM) unavailable: ${e.message}")
        }

        val drawable = try {
            wallpaperManager.drawable ?: wallpaperManager.peekDrawable()
        } catch (_: Exception) {
            null
        }
        if (drawable != null) {
            return if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
                ExtractedBitmap(drawable.bitmap, ownsBitmap = false)
            } else {
                try {
                    val rawW = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 720
                    val rawH = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 1600
                    val scale = if (max(rawW, rawH) > 1080) 1080f / max(rawW, rawH) else 1f
                    val width = (rawW * scale).toInt().coerceAtLeast(1)
                    val height = (rawH * scale).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                    drawable.draw(canvas)
                    ExtractedBitmap(bmp, ownsBitmap = true)
                } catch (_: OutOfMemoryError) {
                    null
                }
            }
        }
        return null
    }

    private suspend fun processBitmapForWallpaper(bitmap: Bitmap, prefix: String): ProcessedWallpaperAssets {
        var calculatedLuminance = 0.5f
        var isDarkWallpaper = false
        var headerTintColorArgb: Int? = null
        var adaptiveHeaderTintColorArgb: Int? = null
        var dominantColorArgb: Int? = null
        withContext(Dispatchers.Default) {
            try {
                val sampleSize = 32
                val thumb = Bitmap.createScaledBitmap(bitmap, sampleSize, sampleSize, true)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    dominantColorArgb = WallpaperColors.fromBitmap(thumb).primaryColor.toArgb()
                }
                var totalLum = 0.0
                val totalCount = thumb.width * thumb.height
                val topRows = (thumb.height / 4).coerceAtLeast(1)
                var topR = 0L
                var topG = 0L
                var topB = 0L
                var topCount = 0L
                for (x in 0 until thumb.width) {
                    for (y in 0 until thumb.height) {
                        val pixel = thumb.getPixel(x, y)
                        val rInt = Color.red(pixel)
                        val gInt = Color.green(pixel)
                        val bInt = Color.blue(pixel)
                        totalLum += 0.299 * (rInt / 255.0) + 0.587 * (gInt / 255.0) + 0.114 * (bInt / 255.0)
                        if (y < topRows) {
                            topR += rInt
                            topG += gInt
                            topB += bInt
                            topCount++
                        }
                    }
                }
                if (thumb !== bitmap && !thumb.isRecycled) thumb.recycle()
                calculatedLuminance = if (totalCount > 0) (totalLum / totalCount).toFloat() else 0.5f
                isDarkWallpaper = calculatedLuminance < 0.48f
                if (topCount > 0) {
                    headerTintColorArgb = Color.rgb(
                        (topR / topCount).toInt(),
                        (topG / topCount).toInt(),
                        (topB / topCount).toInt()
                    )
                }
                val display = context.resources.displayMetrics
                var viewportWidth = display.widthPixels
                var viewportHeight = display.heightPixels
                var statusBarHeight = 24f * display.density
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    context.getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.let { window ->
                        viewportWidth = window.bounds.width()
                        viewportHeight = window.bounds.height()
                        statusBarHeight = window.windowInsets
                            .getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top.toFloat()
                    }
                }
                adaptiveHeaderTintColorArgb = headerPalette.colorFor(
                    source = prefix,
                    bitmap = bitmap,
                    viewportWidth = viewportWidth,
                    viewportHeight = viewportHeight,
                    headerHeight = statusBarHeight + 84f * display.density
                )
            } catch (_: OutOfMemoryError) {
                Log.w(TAG, "OOM sampling wallpaper colors")
            } catch (e: Exception) {
                Log.w(TAG, "Failed sampling wallpaper colors: ${e.message}")
            }
        }

        val cacheFile = File(context.filesDir, "${prefix}_cache.jpg")
        val maxDim = 1080
        val scaled = try {
            if (bitmap.width > maxDim || bitmap.height > maxDim) {
                val scale = maxDim.toFloat() / max(bitmap.width, bitmap.height)
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
        } catch (_: OutOfMemoryError) {
            bitmap
        }

        val monoFile = File(context.filesDir, "${prefix}_monochrome_cache.jpg")
        val frostedModalFile = File(context.filesDir, "${prefix}_frosted_modal.jpg")
        val sigFile = File(context.filesDir, "${prefix}_blur.sig")

        var extractedMonoFile: File? = null
        var cachedFrostedModal: File? = null

        try {
            val density = context.resources.displayMetrics.density
            val signature = computeBitmapSignature(scaled, "${prefix}_amb4_d$density")
            val sigMatches = sigFile.exists() && runCatching { sigFile.readText() == signature }.getOrDefault(false)

            if (!sigMatches || !cacheFile.exists()) {
                FileOutputStream(cacheFile).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
                }
            }

            if (!sigMatches || !monoFile.exists()) {
                try {
                    val monoBmp = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
                    val monoCanvas = Canvas(monoBmp)
                    val monoPaint = Paint().apply {
                        colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
                    }
                    monoCanvas.drawBitmap(scaled, 0f, 0f, monoPaint)
                    FileOutputStream(monoFile).use { out ->
                        monoBmp.compress(Bitmap.CompressFormat.JPEG, 86, out)
                    }
                    monoBmp.recycle()
                    extractedMonoFile = monoFile
                } catch (_: OutOfMemoryError) {
                    Log.w(TAG, "OOM generating monochrome wallpaper cache")
                } catch (monoEx: Exception) {
                    Log.w(TAG, "Failed generating monochrome wallpaper cache: ${monoEx.message}")
                }
            } else {
                extractedMonoFile = monoFile
            }

            val modalCache = AtomicFile(frostedModalFile)
            if (!sigMatches) modalCache.delete()
            if (frostedModalFile.length() == 0L) {
                withContext(Dispatchers.Default) {
                    createDownscaledBlurredBitmap(
                        source = scaled,
                        blurDp = FROSTED_BACKDROP_BLUR_DP,
                        density = density,
                        scaleFraction = 0.25f,
                        maxDimensionPx = 270
                    )?.let { bitmap ->
                        try {
                            val output = modalCache.startWrite()
                            try {
                                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output))
                                modalCache.finishWrite(output)
                            } catch (error: Exception) {
                                modalCache.failWrite(output)
                                throw error
                            }
                        } catch (error: Exception) {
                            Log.w(TAG, "Could not cache frosted modal wallpaper", error)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
            cachedFrostedModal = frostedModalFile.takeIf { it.length() > 0L }

            if (!sigMatches) {
                runCatching { sigFile.writeText(signature) }
            }
        } catch (_: OutOfMemoryError) {
            Log.w(TAG, "OOM during wallpaper asset processing")
        } finally {
            if (scaled !== bitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }

        return ProcessedWallpaperAssets(
            cacheFile = cacheFile,
            monochromeFile = extractedMonoFile,
            frostedModalFile = cachedFrostedModal,
            luminance = calculatedLuminance,
            isDarkWallpaper = isDarkWallpaper,
            headerTintColorArgb = headerTintColorArgb,
            adaptiveHeaderTintColorArgb = adaptiveHeaderTintColorArgb,
            dominantColorArgb = dominantColorArgb ?: headerTintColorArgb
        )
    }

    private fun buildWallpaperInfo(
        assets: ProcessedWallpaperAssets?,
        isCustomWallpaper: Boolean,
        isLiveWallpaper: Boolean,
        luminance: Float,
        isDarkWallpaper: Boolean,
        supportsDarkText: Boolean?,
        headerTintColorArgb: Int?
    ): WallpaperInfo {
        val hasBitmap = assets != null && assets.cacheFile.exists()
        val uri = if (hasBitmap) {
            "file://${assets!!.cacheFile.absolutePath}?t=${assets.cacheFile.lastModified()}"
        } else {
            null
        }
        val monoUri = if (hasBitmap && assets!!.monochromeFile?.exists() == true) {
            "file://${assets.monochromeFile.absolutePath}?t=${assets.monochromeFile.lastModified()}"
        } else {
            uri
        }
        return WallpaperInfo(
            supported = true,
            hasBitmap = hasBitmap,
            uri = uri,
            monochromeUri = monoUri,
            frostedModalUri = assets?.frostedModalFile?.let { "file://${it.absolutePath}?t=${it.lastModified()}" },
            isCustomWallpaper = isCustomWallpaper,
            isLiveWallpaper = isLiveWallpaper,
            method = if (hasBitmap) WallpaperMethod.BITMAP else WallpaperMethod.WINDOW,
            sdkVersion = Build.VERSION.SDK_INT,
            isDarkWallpaper = isDarkWallpaper,
            luminance = luminance,
            supportsDarkText = supportsDarkText,
            headerTintColorArgb = headerTintColorArgb,
            adaptiveHeaderTintColorArgb = assets?.adaptiveHeaderTintColorArgb,
            dominantColorArgb = assets?.dominantColorArgb
        )
    }

    private fun calculateSampleSize(bounds: BitmapFactory.Options, maxDim: Int): Int {
        var inSampleSize = 1
        while (bounds.outWidth / inSampleSize > maxDim * 2 || bounds.outHeight / inSampleSize > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun decodeSampledFromFileDescriptor(fd: java.io.FileDescriptor, maxDim: Int): Bitmap? {
        var inSampleSize = 1
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFileDescriptor(fd, null, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                inSampleSize = calculateSampleSize(bounds, maxDim)
            }
            android.system.Os.lseek(fd, 0L, android.system.OsConstants.SEEK_SET)
        } catch (_: Exception) {
            // If lseek is unsupported on this FD, reset best-effort and fall back with OOM backoff.
            runCatching { android.system.Os.lseek(fd, 0L, android.system.OsConstants.SEEK_SET) }
        }

        for (attempt in 0 until 3) {
            try {
                val opts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
                return BitmapFactory.decodeFileDescriptor(fd, null, opts)
            } catch (_: OutOfMemoryError) {
                inSampleSize *= 2
                runCatching { android.system.Os.lseek(fd, 0L, android.system.OsConstants.SEEK_SET) }
            } catch (_: Exception) {
                return null
            }
        }
        return null
    }

    private fun decodeSampledFile(file: File, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var inSampleSize = if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            calculateSampleSize(bounds, maxDim)
        } else {
            1
        }
        for (attempt in 0 until 3) {
            try {
                val opts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
                return BitmapFactory.decodeFile(file.absolutePath, opts)
            } catch (_: OutOfMemoryError) {
                inSampleSize *= 2
            }
        }
        return null
    }

    private fun decodeSampledBitmapFromUri(uri: Uri, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = context.contentResolver.openInputStream(uri) ?: return null
        boundsStream.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var inSampleSize = calculateSampleSize(bounds, maxDim)
        for (attempt in 0 until 3) {
            try {
                val opts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
                return context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, opts)
                }
            } catch (_: OutOfMemoryError) {
                inSampleSize *= 2
            }
        }
        return null
    }
}
