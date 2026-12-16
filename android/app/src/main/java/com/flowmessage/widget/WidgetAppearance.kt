package com.flowmessage.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import com.flowmessage.R
import kotlin.math.roundToInt

internal class WidgetPalette(context: Context, val options: WidgetAppearance, val dark: Boolean = when (options.colorMode) {
    "Dark" -> true
    "Light" -> false
    else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}) {
    private val dynamic = options.style == ReminderWidgetStyle.MATERIAL_YOU
    val base = color(options.background) ?: if (dynamic && Build.VERSION.SDK_INT >= 31) {
        context.getColor(if (dark) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_50)
    } else if (dark) 0xFF151620.toInt() else 0xFFF6F7FC.toInt()
    private val systemAccent = if (dynamic && Build.VERSION.SDK_INT >= 31) {
        context.getColor(if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_700)
    } else if (dark) 0xFFC9B9FF.toInt() else 0xFF5945A2.toInt()
    private val contrastSurface = if (options.style == ReminderWidgetStyle.BLURRED) {
        ColorUtils.blendARGB(base, if (dark) Color.BLACK else Color.WHITE, 0.12f)
    } else base
    private val contrastText = if (ColorUtils.calculateLuminance(contrastSurface) > 0.21) 0xFF191C2B.toInt() else 0xFFF7F7FC.toInt()
    val primary = color(options.primary) ?: contrastText
    val secondary = color(options.secondary) ?: ColorUtils.blendARGB(primary, contrastSurface, 0.22f)
    val accent = color(options.accent) ?: if (ColorUtils.calculateContrast(systemAccent, contrastSurface) >= 4.5) {
        systemAccent
    } else ColorUtils.blendARGB(systemAccent, contrastText, 0.62f)
    val icons = color(options.icons) ?: accent
    val card = ColorUtils.blendARGB(base, accent, if (dark) 0.16f else 0.09f)
    val buttonText = if (options.filledButtons) {
        if (ColorUtils.calculateLuminance(accent) > 0.24) Color.BLACK else Color.WHITE
    } else accent

    companion object {
        fun color(value: String): Int? = if (value.matches(Regex("#[0-9a-fA-F]{6}"))) Color.parseColor(value) else null
    }
}

internal object WidgetBitmaps {
    private val photos = object : LruCache<String, Bitmap>(768 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val backgrounds = object : LruCache<String, Bitmap>(7 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun invalidateContactPhotos() = photos.evictAll()

    private fun source(context: Context, raw: String, size: Int): Bitmap? {
        if (raw.isBlank()) return null
        return runCatching {
            val uri = Uri.parse(raw)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sample = Integer.highestOneBit(maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / size))
            val decode = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decode) }
        }.getOrNull()
    }

    fun photo(context: Context, uri: String, name: String, color: Int, pixels: Int): Bitmap {
        val key = "$uri/$name/$color/$pixels"
        photos.get(key)?.let { return it }
        val picture = source(context, uri, pixels)
        val bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
        val c = Canvas(bitmap)
        val center = pixels / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (picture != null) {
            paint.shader = crop(picture, pixels, pixels)
            c.drawCircle(center, center, center, paint)
        } else {
            paint.color = color
            c.drawCircle(center, center, center, paint)
            val foreground = if (ColorUtils.calculateLuminance(color) > 0.25) Color.BLACK else Color.WHITE
            val letter = name.firstOrNull()?.takeIf(Char::isLetter)?.uppercase()
            if (letter == null) {
                context.getDrawable(R.drawable.hi_user)?.mutate()?.apply {
                    val inset = pixels / 4
                    setTint(foreground)
                    setBounds(inset, inset, pixels - inset, pixels - inset)
                    draw(c)
                }
            } else {
                paint.color = foreground
                paint.textSize = pixels * 0.49f
                paint.textAlign = Paint.Align.CENTER
                c.drawText(letter, center, center - (paint.ascent() + paint.descent()) / 2, paint)
            }
        }
        photos.put(key, bitmap)
        return bitmap
    }

    fun thumbnail(context: Context, uri: String, width: Int = 88): Bitmap? {
        val key = "thumb/$uri/$width"
        photos.get(key)?.let { return it }
        val input = source(context, uri, width) ?: return null
        val output = Bitmap.createBitmap(width, width, Bitmap.Config.ARGB_8888)
        Canvas(output).drawRoundRect(RectF(0f, 0f, width.toFloat(), width.toFloat()), 10f, 10f,
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = crop(input, width, width) })
        photos.put(key, output)
        return output
    }

    fun background(context: Context, width: Int, height: Int, palette: WidgetPalette): Bitmap {
        val scale = minOf(1f, 350f / maxOf(width, height, 1))
        val w = (width * scale).roundToInt().coerceAtLeast(64)
        val h = (height * scale).roundToInt().coerceAtLeast(48)
        val options = palette.options
        val key = "$w/$h/${palette.dark}/${palette.base}/${palette.accent}/$options"
        backgrounds.get(key)?.let { return it }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rect = RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f)
        val radius = options.radius * scale
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val opacity = options.opacity.coerceIn(0, 100) / 100f
        val image = if (options.style == ReminderWidgetStyle.BLURRED) source(context, options.image, 520) else null
        if (image != null) {
            val processed = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val matrix = ColorMatrix().apply {
                setSaturation(options.saturation / 100f)
                val scale = options.brightness / 100f
                postConcat(ColorMatrix().apply { setScale(scale, scale, scale, 1f) })
            }
            paint.shader = crop(image, w, h)
            paint.colorFilter = ColorMatrixColorFilter(matrix)
            Canvas(processed).drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            paint.colorFilter = null
            val blurred = blur(processed, (options.blur * 0.22f).roundToInt())
            paint.shader = BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
        }
        val glass = options.style == ReminderWidgetStyle.LIQUID_GLASS
        val tint = when {
            glass -> opacity * 0.78f
            image != null -> opacity * 0.72f
            options.style == ReminderWidgetStyle.BLURRED -> opacity * 0.90f
            else -> opacity
        }
        paint.color = ColorUtils.setAlphaComponent(palette.base, (255 * tint).roundToInt())
        canvas.drawRoundRect(rect, radius, radius, paint)
        if (glass) {
            val glow = options.light.coerceIn(0, 100)
            paint.alpha = 255
            paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(ColorUtils.setAlphaComponent(Color.WHITE, glow), Color.TRANSPARENT, 0x15000000),
                null, Shader.TileMode.CLAMP)
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
        }
        if (options.border || glass && options.light > 0) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = options.borderWidth.coerceIn(1, 5).toFloat()
            paint.color = ColorUtils.setAlphaComponent(if (glass) Color.WHITE else palette.accent,
                if (options.border) options.borderOpacity.coerceIn(0, 100) * 255 / 100 else options.light)
            rect.inset(paint.strokeWidth / 2f, paint.strokeWidth / 2f)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
        backgrounds.put(key, bitmap)
        return bitmap
    }

    private fun crop(image: Bitmap, w: Int, h: Int): BitmapShader {
        val scale = maxOf(w.toFloat() / image.width, h.toFloat() / image.height)
        return BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate((w - image.width * scale) / 2f, (h - image.height * scale) / 2f)
            })
        }
    }

    private fun blur(input: Bitmap, radius: Int): Bitmap {
        if (radius == 0) return input
        val width = input.width
        val height = input.height
        val pixels = IntArray(width * height)
        val scratch = IntArray(pixels.size)
        input.getPixels(pixels, 0, width, 0, 0, width, height)
        repeat(2) {
            blurLines(pixels, scratch, width, height, 1, width, radius)
            blurLines(scratch, pixels, height, width, width, 1, radius)
        }
        input.setPixels(pixels, 0, width, 0, 0, width, height)
        return input
    }

    private fun blurLines(input: IntArray, output: IntArray, length: Int, lines: Int, step: Int, stride: Int, radius: Int) {
        val diameter = radius * 2 + 1
        for (line in 0 until lines) {
            val start = line * stride
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val value = input[start + i.coerceIn(0, length - 1) * step]
                r += Color.red(value)
                g += Color.green(value)
                b += Color.blue(value)
            }
            for (i in 0 until length) {
                output[start + i * step] = Color.rgb(r / diameter, g / diameter, b / diameter)
                val remove = input[start + (i - radius).coerceIn(0, length - 1) * step]
                val add = input[start + (i + radius + 1).coerceIn(0, length - 1) * step]
                r += Color.red(add) - Color.red(remove)
                g += Color.green(add) - Color.green(remove)
                b += Color.blue(add) - Color.blue(remove)
            }
        }
    }
}
