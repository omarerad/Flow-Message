package com.flowmessage.system

import android.graphics.Bitmap
import com.flowmessage.data.model.SurfaceStyle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal const val FROSTED_BACKDROP_BLUR_DP = 10f

private const val WALLPAPER_BLUR_SCALE = 0.5f
private const val WALLPAPER_BLUR_MAX_LONG_EDGE_PX = 540

internal enum class WallpaperBlur(
    val radiusDp: Float,
    val saturation: Float,
    val cacheName: String,
    private val android12SmoothingDp: Float,
    private val smoothingDp: Float,
    val maxStackRadiusPx: Int
) {
    BLUR(28f, 1.10f, "blur_v3", 12f, 4f, 25),
    FROSTED(40f, 1.08f, "frosted_blur_v3", 16f, 6f, 40);

    fun hardwareRadiusDp(sdkInt: Int): Float = when {
        sdkInt < 31 -> 0f
        sdkInt < 33 -> android12SmoothingDp
        else -> smoothingDp
    }

    companion object {
        fun forStyle(style: SurfaceStyle): WallpaperBlur? = when (style) {
            SurfaceStyle.BLUR, SurfaceStyle.MICA -> BLUR
            SurfaceStyle.FROSTED_BLUR -> FROSTED
            else -> null
        }
    }
}

data class WallpaperViewport(val widthPx: Int, val heightPx: Int, val density: Float)

/**
 * Resolved runtime strategy for rendering wallpaper-backed Blur / Frosted Blur backgrounds.
 */
enum class WallpaperRenderMode(val usesSystemWallpaper: Boolean = false) {
    /** Wallpaper background is disabled or the selected SurfaceStyle does not support it. */
    NONE,

    /** Render an accessible or user-selected bitmap inside Compose with RenderEffect Modifier.blur (API 31+). */
    HARDWARE_BITMAP_BLUR,

    /** Render a disk-cached software-blurred bitmap inside Compose (API < 31 fallback). */
    SOFTWARE_BITMAP_BLUR,

    /** Render the live system wallpaper outside Compose via FLAG_SHOW_WALLPAPER + FLAG_BLUR_BEHIND (API 31+ with active cross-window blur). */
    WINDOW_CROSS_BLUR(usesSystemWallpaper = true),

    /** Show the system-composited wallpaper under a readability tint on Android 11 and 12. */
    WINDOW_TINT(usesSystemWallpaper = true),

    /** Render a backdrop using the system wallpaper's colors when its pixels cannot be blurred. */
    FROSTED_TINT_FALLBACK
}

/**
 * Pure capability-aware hybrid blur resolver.
 * Never depends solely on SDK version for window blur: requires [isCrossWindowBlurEnabled] for live window blur.
 */
fun resolveWallpaperRenderMode(
    isWallpaperActive: Boolean,
    hasBitmap: Boolean,
    sdkInt: Int,
    isCrossWindowBlurEnabled: Boolean
): WallpaperRenderMode {
    if (!isWallpaperActive) return WallpaperRenderMode.NONE
    val supportsRenderEffect = sdkInt >= 31
    return when {
        hasBitmap && supportsRenderEffect -> WallpaperRenderMode.HARDWARE_BITMAP_BLUR
        hasBitmap -> WallpaperRenderMode.SOFTWARE_BITMAP_BLUR
        supportsRenderEffect && isCrossWindowBlurEnabled -> WallpaperRenderMode.WINDOW_CROSS_BLUR
        sdkInt in 30..32 -> WallpaperRenderMode.WINDOW_TINT
        else -> WallpaperRenderMode.FROSTED_TINT_FALLBACK
    }
}

/**
 * Computes bounded target dimensions for a downscaled ambient blur bitmap while preserving aspect ratio.
 */
internal fun computeAmbientTargetDimensions(
    sourceWidth: Int,
    sourceHeight: Int,
    scaleFraction: Float = WALLPAPER_BLUR_SCALE,
    minLongEdgePx: Int = 2,
    maxLongEdgePx: Int = WALLPAPER_BLUR_MAX_LONG_EDGE_PX
): Pair<Int, Int> {
    if (sourceWidth <= 1 || sourceHeight <= 1) return 2 to 2
    val clampedScale = scaleFraction.coerceIn(0.04f, 1f)
    val longEdge = max(sourceWidth, sourceHeight).toFloat()
    val effectiveMax = maxLongEdgePx.coerceAtLeast(2)
    val effectiveMin = minLongEdgePx.coerceIn(2, min(longEdge.roundToInt(), effectiveMax))
    val desiredLongEdge = (longEdge * clampedScale).roundToInt().coerceIn(effectiveMin, effectiveMax)
    val finalScale = desiredLongEdge.toFloat() / longEdge
    val targetW = (sourceWidth * finalScale).roundToInt().coerceAtLeast(2)
    val targetH = (sourceHeight * finalScale).roundToInt().coerceAtLeast(2)
    return targetW to targetH
}

/**
 * Computes scaled software blur radius matching a full-resolution RenderEffect blur radius.
 */
fun computeDownscaledBlurRadiusPx(
    sourceWidth: Int,
    sourceHeight: Int,
    scaledWidth: Int,
    scaledHeight: Int,
    blurDp: Float,
    density: Float
): Int {
    if (sourceWidth <= 0 || sourceHeight <= 0 || scaledWidth <= 0 || scaledHeight <= 0 || blurDp <= 0f) {
        return 1
    }
    val scaleX = scaledWidth.toFloat() / sourceWidth.toFloat()
    val scaleY = scaledHeight.toFloat() / sourceHeight.toFloat()
    val scale = min(scaleX, scaleY).coerceIn(0.05f, 1f)
    val effectiveDensity = density.coerceAtLeast(1f)
    return (blurDp * effectiveDensity * scale * 0.72f).roundToInt().coerceIn(2, 64)
}

internal fun computeWallpaperStackBlurRadiusPx(
    scaledWidth: Int,
    scaledHeight: Int,
    viewport: WallpaperViewport,
    blur: WallpaperBlur,
    sdkInt: Int
): Int {
    if (min(scaledWidth, scaledHeight) <= 1 || min(viewport.widthPx, viewport.heightPx) <= 0) return 0
    // Match ContentScale.Crop: on each axis, one bitmap pixel covers cropScale screen pixels.
    val cropScale = max(viewport.widthPx.toFloat() / scaledWidth, viewport.heightPx.toFloat() / scaledHeight)
    val targetSigma = renderEffectSigma(blur.radiusDp * viewport.density)
    val hardwareSigma = renderEffectSigma(blur.hardwareRadiusDp(sdkInt) * viewport.density)
    val bitmapVariance = (targetSigma * targetSigma - hardwareSigma * hardwareSigma) / (cropScale * cropScale)
    // StackBlur's triangular kernel has per-axis variance r * (r + 2) / 6.
    return (sqrt(1f + 6f * bitmapVariance) - 1f).roundToInt()
        .coerceIn(0, min(blur.maxStackRadiusPx, min(scaledWidth, scaledHeight) / 3))
}

// Android HWUI converts RenderEffect radius to Skia sigma before applying the blur.
private fun renderEffectSigma(radiusPx: Float): Float =
    if (radiusPx > 0f) radiusPx * 0.57735f + 0.5f else 0f

internal fun createWallpaperBlurBitmap(
    source: Bitmap,
    viewport: WallpaperViewport,
    blur: WallpaperBlur,
    sdkInt: Int
): Bitmap? = createDownscaledBlurredBitmap(
    source, WALLPAPER_BLUR_SCALE, 2, WALLPAPER_BLUR_MAX_LONG_EDGE_PX
) { width, height -> computeWallpaperStackBlurRadiusPx(width, height, viewport, blur, sdkInt) }

internal fun createDownscaledBlurredBitmap(
    source: Bitmap,
    blurDp: Float,
    density: Float,
    scaleFraction: Float,
    maxDimensionPx: Int
): Bitmap? = createDownscaledBlurredBitmap(
    source, scaleFraction, 40, maxDimensionPx
) { width, height ->
    computeDownscaledBlurRadiusPx(source.width, source.height, width, height, blurDp, density)
}

private fun createDownscaledBlurredBitmap(
    source: Bitmap,
    scaleFraction: Float,
    minLongEdgePx: Int,
    maxDimensionPx: Int,
    radiusPx: (width: Int, height: Int) -> Int
): Bitmap? {
    if (source.isRecycled) return null
    val srcW = source.width
    val srcH = source.height
    if (srcW <= 1 || srcH <= 1) return null

    var attemptMax = maxDimensionPx
    var attempt = 0
    while (attempt < 2) {
        var scaled: Bitmap? = null
        var mutable: Bitmap? = null
        try {
            val (targetW, targetH) = computeAmbientTargetDimensions(
                sourceWidth = srcW,
                sourceHeight = srcH,
                scaleFraction = scaleFraction,
                minLongEdgePx = minLongEdgePx,
                maxLongEdgePx = attemptMax
            )
            scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
            mutable = if (scaled !== source && scaled.config == Bitmap.Config.ARGB_8888 && scaled.isMutable) {
                scaled
            } else {
                scaled.copy(Bitmap.Config.ARGB_8888, true).also {
                    if (scaled !== source && scaled !== it) scaled.recycle()
                }
            }
            if (mutable == null) return null

            val radius = radiusPx(targetW, targetH)
            if (radius > 0) {
                val pixels = IntArray(targetW * targetH)
                mutable.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
                stackBlurPixels(pixels, targetW, targetH, radius)
                mutable.setPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
            }
            return mutable
        } catch (_: OutOfMemoryError) {
            if (mutable != null && mutable !== source && !mutable.isRecycled) mutable.recycle()
            if (scaled != null && scaled !== source && scaled !== mutable && !scaled.isRecycled) scaled.recycle()
            attemptMax = (attemptMax / 2).coerceAtLeast(32)
            attempt++
        } catch (_: Throwable) {
            if (mutable != null && mutable !== source && !mutable.isRecycled) mutable.recycle()
            if (scaled != null && scaled !== source && scaled !== mutable && !scaled.isRecycled) scaled.recycle()
            return null
        }
    }
    return null
}

/**
 * Lightweight deterministic signature for skipping redundant disk blur recalculations on unchanged bitmaps.
 */
fun computeBitmapSignature(bitmap: Bitmap, tag: String): String {
    val w = bitmap.width
    val h = bitmap.height
    var hash = 17L
    hash = 31L * hash + tag.hashCode()
    hash = 31L * hash + w
    hash = 31L * hash + h
    if (w > 0 && h > 0) {
        val steps = 4
        for (ix in 0 until steps) {
            val x = ((ix * 2 + 1) * w) / (steps * 2)
            for (iy in 0 until steps) {
                val y = ((iy * 2 + 1) * h) / (steps * 2)
                hash = 31L * hash + bitmap.getPixel(x.coerceIn(0, w - 1), y.coerceIn(0, h - 1))
            }
        }
    }
    return "${tag}_${w}x${h}_${hash.toULong().toString(16)}"
}

/**
 * Fast two-pass StackBlur operating in-place on ARGB pixel buffers.
 * Pure Kotlin (no Android framework dependencies) so blur behavior is directly unit-testable.
 */
fun stackBlurPixels(pixels: IntArray, width: Int, height: Int, radius: Int) {
    if (radius < 1 || width <= 1 || height <= 1 || pixels.size < width * height) return

    val w = width
    val h = height
    val wm = w - 1
    val hm = h - 1
    val wh = w * h
    val div = radius + radius + 1

    val r = IntArray(wh)
    val g = IntArray(wh)
    val b = IntArray(wh)
    val vmin = IntArray(max(w, h))

    var divsum = (div + 1) shr 1
    divsum *= divsum
    val dv = IntArray(256 * divsum)
    for (i in dv.indices) {
        dv[i] = i / divsum
    }

    val stack = Array(div) { IntArray(3) }
    val r1 = radius + 1

    var yw = 0
    var yi = 0
    for (y in 0 until h) {
        var rsum = 0
        var gsum = 0
        var bsum = 0
        var routsum = 0
        var goutsum = 0
        var boutsum = 0
        var rinsum = 0
        var ginsum = 0
        var binsum = 0

        for (i in -radius..radius) {
            val p = pixels[yi + min(wm, max(i, 0))]
            val sir = stack[i + radius]
            sir[0] = (p and 0xff0000) shr 16
            sir[1] = (p and 0x00ff00) shr 8
            sir[2] = p and 0x0000ff
            val rbs = r1 - kotlin.math.abs(i)
            rsum += sir[0] * rbs
            gsum += sir[1] * rbs
            bsum += sir[2] * rbs
            if (i > 0) {
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
            } else {
                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]
            }
        }
        var stackpointer = radius
        for (x in 0 until w) {
            r[yi] = dv[rsum]
            g[yi] = dv[gsum]
            b[yi] = dv[bsum]

            rsum -= routsum
            gsum -= goutsum
            bsum -= boutsum

            val stackstart = stackpointer - radius + div
            var sir = stack[stackstart % div]
            routsum -= sir[0]
            goutsum -= sir[1]
            boutsum -= sir[2]

            if (y == 0) {
                vmin[x] = min(x + radius + 1, wm)
            }
            val p = pixels[yw + vmin[x]]
            sir[0] = (p and 0xff0000) shr 16
            sir[1] = (p and 0x00ff00) shr 8
            sir[2] = p and 0x0000ff

            rinsum += sir[0]
            ginsum += sir[1]
            binsum += sir[2]

            rsum += rinsum
            gsum += ginsum
            bsum += binsum

            stackpointer = (stackpointer + 1) % div
            sir = stack[stackpointer % div]
            routsum += sir[0]
            goutsum += sir[1]
            boutsum += sir[2]

            rinsum -= sir[0]
            ginsum -= sir[1]
            binsum -= sir[2]
            yi++
        }
        yw += w
    }

    for (x in 0 until w) {
        var rsum = 0
        var gsum = 0
        var bsum = 0
        var routsum = 0
        var goutsum = 0
        var boutsum = 0
        var rinsum = 0
        var ginsum = 0
        var binsum = 0
        var yp = -radius * w

        for (i in -radius..radius) {
            yi = max(0, yp) + x
            val sir = stack[i + radius]
            sir[0] = r[yi]
            sir[1] = g[yi]
            sir[2] = b[yi]
            val rbs = r1 - kotlin.math.abs(i)
            rsum += r[yi] * rbs
            gsum += g[yi] * rbs
            bsum += b[yi] * rbs
            if (i > 0) {
                rinsum += sir[0]
                ginsum += sir[1]
                binsum += sir[2]
            } else {
                routsum += sir[0]
                goutsum += sir[1]
                boutsum += sir[2]
            }
            if (i < hm) {
                yp += w
            }
        }
        yi = x
        var stackpointer = radius
        for (y in 0 until h) {
            pixels[yi] = (pixels[yi] and -0x1000000) or (dv[rsum] shl 16) or (dv[gsum] shl 8) or dv[bsum]

            rsum -= routsum
            gsum -= goutsum
            bsum -= boutsum

            val stackstart = stackpointer - radius + div
            var sir = stack[stackstart % div]
            routsum -= sir[0]
            goutsum -= sir[1]
            boutsum -= sir[2]

            if (x == 0) {
                vmin[y] = min(y + r1, hm) * w
            }
            val p = x + vmin[y]
            sir[0] = r[p]
            sir[1] = g[p]
            sir[2] = b[p]

            rinsum += sir[0]
            ginsum += sir[1]
            binsum += sir[2]

            rsum += rinsum
            gsum += ginsum
            bsum += binsum

            stackpointer = (stackpointer + 1) % div
            sir = stack[stackpointer % div]
            routsum += sir[0]
            goutsum += sir[1]
            boutsum += sir[2]

            rinsum -= sir[0]
            ginsum -= sir[1]
            binsum -= sir[2]
            yi += w
        }
    }
}
