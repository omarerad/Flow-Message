package com.flowmessage.system

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max

/** Uses the wallpaper renderer's centered Crop and samples only the glass header footprint. */
internal class WallpaperHeaderPalette {
    private data class Entry(val pixels: IntArray, val color: Int)

    private val entries = mutableMapOf<String, Entry>()

    fun colorFor(
        source: String,
        bitmap: Bitmap,
        viewportWidth: Int,
        viewportHeight: Int,
        headerHeight: Float
    ): Int? {
        if (viewportWidth <= 0 || viewportHeight <= 0) return null

        val scale = max(viewportWidth.toFloat() / bitmap.width, viewportHeight.toFloat() / bitmap.height)
        val imageLeft = (viewportWidth - bitmap.width * scale) / 2f
        val imageTop = (viewportHeight - bitmap.height * scale) / 2f
        val bandHeight = headerHeight.coerceIn(1f, viewportHeight.toFloat())
        val columns = 32
        val rows = 12
        val pixels = IntArray(columns * rows) { index ->
            val screenX = (index % columns + 0.5f) * viewportWidth / columns
            val screenY = (index / columns + 0.5f) * bandHeight / rows
            val x = ((screenX - imageLeft) / scale).toInt().coerceIn(0, bitmap.width - 1)
            val y = ((screenY - imageTop) / scale).toInt().coerceIn(0, bitmap.height - 1)
            bitmap.getPixel(x, y)
        }
        entries[source]?.let { if (it.pixels.contentEquals(pixels)) return it.color }

        val color = dominantColor(pixels)
        entries[source] = Entry(pixels, color)
        return color
    }

    private fun dominantColor(pixels: IntArray): Int {
        val bucketCount = 24
        val hueBuckets = IntArray(pixels.size)
        val weights = FloatArray(bucketCount)
        val hsv = FloatArray(3)
        for (index in pixels.indices) {
            Color.colorToHSV(pixels[index], hsv)
            val saturation = hsv[1]
            val bucket = (hsv[0] * bucketCount / 360f).toInt().coerceIn(0, bucketCount - 1)
            // Ignore near-grays and near-blacks, and give muted samples priority over vivid highlights.
            val hasHue = saturation >= 0.12f && hsv[2] >= 0.10f
            hueBuckets[index] = if (hasHue) bucket else -1
            if (hasHue) weights[bucket] += 1f - 0.55f * saturation
        }

        fun neighboringWeight(bucket: Int): Float = weights[bucket] +
            weights[(bucket + bucketCount - 1) % bucketCount] +
            weights[(bucket + 1) % bucketCount]

        val dominant = weights.indices.maxBy(::neighboringWeight)
        val hasDominantHue = neighboringWeight(dominant) >= pixels.size * 0.13f
        var red = 0
        var green = 0
        var blue = 0
        var count = 0
        for (index in pixels.indices) {
            val bucket = hueBuckets[index]
            val hueDistance = (bucket - dominant + bucketCount) % bucketCount
            if (hasDominantHue && (bucket < 0 || hueDistance in 2 until bucketCount - 1)) continue
            val pixel = pixels[index]
            red += Color.red(pixel)
            green += Color.green(pixel)
            blue += Color.blue(pixel)
            count++
        }
        return Color.rgb(red / count, green / count, blue / count)
    }
}
