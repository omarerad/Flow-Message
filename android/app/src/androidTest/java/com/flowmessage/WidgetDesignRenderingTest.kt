package com.flowmessage.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.flowmessage.data.local.ProfilePhotos
import com.flowmessage.data.model.UserProfile
import com.flowmessage.ui.avatar.loadProfileAvatar
import java.io.File
import kotlinx.coroutines.runBlocking
import java.util.zip.CRC32
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.roundToInt

@RunWith(AndroidJUnit4::class)
class WidgetDesignRenderingTest {
    @Test
    fun profileWidgetUsesTheSharedProfileAvatar() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val profile = UserProfile(name = "Widget test")
        val sampleColor = Color.rgb(37, 191, 109)
        val sourceFile = File.createTempFile("widget-profile", ".png", context.cacheDir)
        var uploaded: File? = null
        try {
            val sample = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            sample.eraseColor(sampleColor)
            sourceFile.outputStream().use { sample.compress(Bitmap.CompressFormat.PNG, 100, it) }
            sample.recycle()
            val avatars = runBlocking {
                val photo = ProfilePhotos.import(context, Uri.fromFile(sourceFile))
                uploaded = photo
                listOf(
                    checkNotNull(loadProfileAvatar(context, profile)).asAndroidBitmap(),
                    checkNotNull(loadProfileAvatar(context, profile.copy(photoFileName = photo.name))).asAndroidBitmap()
                )
            }
            assertEquals(sampleColor, avatars.last().getPixel(32, 32))
            for (avatar in avatars) {
                lateinit var rendered: Bitmap
                instrumentation.runOnMainSync {
                    val host = FrameLayout(context)
                    val widget = DesignedWidgetViews(
                        context, WidgetKind.PROFILE, WidgetConfig(design = WidgetDesign.SOLID),
                        widgetExample(WidgetKind.PROFILE, context.resources).copy(profileAvatar = avatar), WidgetExtent(320, 200)
                    ).render().apply(context, host)
                    val profileImages = ArrayList<View>()
                    widget.findViewsWithText(profileImages, "Profile picture", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                    rendered = ((profileImages.single() as ImageView).drawable as BitmapDrawable).bitmap
                }
                val reference = Bitmap.createScaledBitmap(avatar, rendered.width, rendered.height, true)
                for (y in 32..80 step 12) for (x in 32..80 step 12) {
                    val expected = reference.getPixel(x, y)
                    val actual = rendered.getPixel(x, y)
                    assertTrue("The widget avatar should match the shared image at ($x, $y)",
                        kotlin.math.abs(Color.red(actual) - Color.red(expected)) < 12 &&
                        kotlin.math.abs(Color.green(actual) - Color.green(expected)) < 12 &&
                        kotlin.math.abs(Color.blue(actual) - Color.blue(expected)) < 12)
                }
                if (reference !== avatar) reference.recycle()
            }
        } finally {
            uploaded?.delete()
            sourceFile.delete()
        }
    }


    @Test
    fun everyPresetInflatesAndRendersDistinctly() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val screenshots = File(context.cacheDir, "widget-design-verification").apply { mkdirs() }
        val fingerprints = WidgetKind.gallery.associateWith { mutableSetOf<Long>() }
        val density = context.resources.displayMetrics.density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { textSize = 15f }

        for (design in WidgetDesign.entries) for (dark in listOf(false, true)) {
            val board = Bitmap.createBitmap(1280, 584, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(board)
            canvas.drawColor(Color.rgb(224, 225, 233))
            paint.color = Color.rgb(25, 27, 38)
            canvas.drawText("${context.getString(design.labelRes)} · ${if (dark) "Dark" else "Light"}", 18f, 28f, paint)
            WidgetKind.gallery.forEachIndexed { index, kind ->
                val width = if (kind == WidgetKind.COUNTER) 170 else 280
                val height = (width.toFloat() * kind.designHeight / kind.designWidth).roundToInt()
                val widthPx = (width * density).roundToInt()
                val heightPx = (height * density).roundToInt()
                val image = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
                instrumentation.runOnMainSync {
                    val host = FrameLayout(context)
                    val view = DesignedWidgetViews(
                        context, kind, WidgetConfig(design = design, dark = dark), widgetExample(kind, context.resources),
                        WidgetExtent(width, height)
                    ).render().apply(context, host)
                    host.addView(view, FrameLayout.LayoutParams(-1, -1))
                    host.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY))
                    host.layout(0, 0, widthPx, heightPx)
                    host.draw(Canvas(image))
                }
                val label = "${context.getString(kind.titleRes)}, ${context.getString(design.labelRes)}, ${if (dark) "Dark" else "Light"}"
                assertTrue("$label has no visible surface", Color.alpha(image.getPixel(widthPx / 2, heightPx / 2)) > 0)
                val pixels = IntArray(widthPx)
                val crc = CRC32()
                for (y in 0 until heightPx step 3) {
                    image.getPixels(pixels, 0, widthPx, 0, y, widthPx, 1)
                    for (x in 0 until widthPx step 3) {
                        val pixel = pixels[x]
                        crc.update(pixel ushr 16)
                        crc.update(pixel ushr 8)
                        crc.update(pixel)
                    }
                }
                assertTrue("$label matches another preset", fingerprints.getValue(kind).add(crc.value))
                val left = 18f + index % 4 * 320
                val top = 52f + index / 4 * 264
                canvas.drawBitmap(image, null, RectF(left, top, left + width, top + height), paint)
                canvas.drawText(context.getString(kind.titleRes), left + 1, top + height + 23, paint)
                image.recycle()
            }
            File(screenshots, "${design.name.lowercase()}-${if (dark) "dark" else "light"}.png").outputStream().use {
                board.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            board.recycle()
        }
        fingerprints.forEach { (kind, values) -> assertEquals(context.getString(kind.titleRes), 10, values.size) }
    }
}
