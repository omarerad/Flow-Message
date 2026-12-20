package com.flowmessage.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperBlurUtilsTest {

    @Test
    fun `resolveWallpaperRenderMode returns NONE when wallpaper is disabled`() {
        for (sdk in listOf(30, 31, 32, 33, 36, 37)) {
            assertEquals(
                WallpaperRenderMode.NONE,
                resolveWallpaperRenderMode(
                    isWallpaperActive = false,
                    hasBitmap = true,
                    sdkInt = sdk,
                    isCrossWindowBlurEnabled = true
                )
            )
            assertEquals(
                WallpaperRenderMode.NONE,
                resolveWallpaperRenderMode(
                    isWallpaperActive = false,
                    hasBitmap = false,
                    sdkInt = sdk,
                    isCrossWindowBlurEnabled = false
                )
            )
        }
    }

    @Test
    fun `resolveWallpaperRenderMode selects hybrid mode per device capability and SDK 30 to 37`() {
        // Android 11 uses software blur for accessible images and the system window otherwise.
        assertEquals(
            WallpaperRenderMode.SOFTWARE_BITMAP_BLUR,
            resolveWallpaperRenderMode(
                isWallpaperActive = true,
                hasBitmap = true,
                sdkInt = 30,
                isCrossWindowBlurEnabled = false
            )
        )
        assertEquals(
            WallpaperRenderMode.WINDOW_TINT,
            resolveWallpaperRenderMode(
                isWallpaperActive = true,
                hasBitmap = false,
                sdkInt = 30,
                isCrossWindowBlurEnabled = false
            )
        )

        // Android 12 and 13 support hardware blur, subject to the actual window capability.
        for (sdk in listOf(31, 32, 33)) {
            assertEquals(
                WallpaperRenderMode.HARDWARE_BITMAP_BLUR,
                resolveWallpaperRenderMode(
                    isWallpaperActive = true,
                    hasBitmap = true,
                    sdkInt = sdk,
                    isCrossWindowBlurEnabled = false
                )
            )
            assertEquals(
                WallpaperRenderMode.WINDOW_CROSS_BLUR,
                resolveWallpaperRenderMode(
                    isWallpaperActive = true,
                    hasBitmap = false,
                    sdkInt = sdk,
                    isCrossWindowBlurEnabled = true
                )
            )
            assertEquals(
                if (sdk <= 32) WallpaperRenderMode.WINDOW_TINT else WallpaperRenderMode.FROSTED_TINT_FALLBACK,
                resolveWallpaperRenderMode(
                    isWallpaperActive = true,
                    hasBitmap = false,
                    sdkInt = sdk,
                    isCrossWindowBlurEnabled = false
                )
            )
        }

        // Android 16 & 17 (API 36-37): preserves live window blur when enabled,
        // dynamically falls back if cross-window blur is turned off
        for (sdk in listOf(36, 37)) {
            assertEquals(
                WallpaperRenderMode.WINDOW_CROSS_BLUR,
                resolveWallpaperRenderMode(
                    isWallpaperActive = true,
                    hasBitmap = false,
                    sdkInt = sdk,
                    isCrossWindowBlurEnabled = true
                )
            )
            assertEquals(
                WallpaperRenderMode.FROSTED_TINT_FALLBACK,
                resolveWallpaperRenderMode(
                    isWallpaperActive = true,
                    hasBitmap = false,
                    sdkInt = sdk,
                    isCrossWindowBlurEnabled = false
                )
            )
        }
        assertFalse(WallpaperRenderMode.FROSTED_TINT_FALLBACK.usesSystemWallpaper)
        assertTrue(WallpaperRenderMode.WINDOW_CROSS_BLUR.usesSystemWallpaper)
        assertTrue(WallpaperRenderMode.WINDOW_TINT.usesSystemWallpaper)
        assertFalse(WallpaperRenderMode.HARDWARE_BITMAP_BLUR.usesSystemWallpaper)
        assertFalse(WallpaperRenderMode.SOFTWARE_BITMAP_BLUR.usesSystemWallpaper)
        assertFalse(WallpaperRenderMode.NONE.usesSystemWallpaper)
    }

    @Test
    fun `computeDownscaledBlurRadiusPx differentiates Blur and Frosted Blur proportionally`() {
        val micaRadius = computeDownscaledBlurRadiusPx(
            sourceWidth = 1080,
            sourceHeight = 2400,
            scaledWidth = 243,
            scaledHeight = 540,
            blurDp = 36f,
            density = 2.75f
        )
        val frostedRadius = computeDownscaledBlurRadiusPx(
            sourceWidth = 1080,
            sourceHeight = 2400,
            scaledWidth = 243,
            scaledHeight = 540,
            blurDp = 64f,
            density = 2.75f
        )
        assertTrue(micaRadius in 10..40)
        assertTrue(frostedRadius > micaRadius)
    }

    @Test
    fun `stackBlurPixels smooths high-contrast edge while preserving alpha channel`() {
        val width = 32
        val height = 32
        val pixels = IntArray(width * height) { index ->
            val x = index % width
            if (x < width / 2) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }

        stackBlurPixels(pixels, width, height, radius = 6)

        val boundaryLeft = pixels[16 * width + (width / 2 - 1)]
        val boundaryRight = pixels[16 * width + (width / 2)]
        val alphaLeft = (boundaryLeft ushr 24) and 0xFF
        val redLeft = (boundaryLeft ushr 16) and 0xFF
        val redRight = (boundaryRight ushr 16) and 0xFF

        assertEquals(0xFF, alphaLeft)
        assertTrue("Expected left edge pixel to lighten after blur, was $redLeft", redLeft in 20..220)
        assertTrue("Expected right edge pixel to darken after blur, was $redRight", redRight in 35..235)
    }

    @Test
    fun `stackBlurPixels ignores invalid radii or tiny images safely`() {
        val single = intArrayOf(0xFF123456.toInt())
        stackBlurPixels(single, width = 1, height = 1, radius = 8)
        assertEquals(0xFF123456.toInt(), single[0])

        val zeroRadius = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        stackBlurPixels(zeroRadius, width = 2, height = 2, radius = 0)
        assertEquals(0xFF000000.toInt(), zeroRadius[0])
    }

    @Test
    fun `wallpaper assets use half resolution up to the long edge cap`() {
        assertEquals(243 to 540, computeAmbientTargetDimensions(1080, 2400))
        assertEquals(200 to 400, computeAmbientTargetDimensions(400, 800))
        assertEquals(540 to 243, computeAmbientTargetDimensions(2400, 1080))
    }

    @Test
    fun `wallpaper software radius accounts for viewport crop and hardware smoothing`() {
        assertEquals(28f, WallpaperBlur.BLUR.radiusDp, 0f)
        assertEquals(40f, WallpaperBlur.FROSTED.radiusDp, 0f)
        val viewport = WallpaperViewport(1080, 2400, 2.75f)
        for (sdk in listOf(30, 31, 32, 33, 37)) {
            val blur = computeWallpaperStackBlurRadiusPx(243, 540, viewport, WallpaperBlur.BLUR, sdk)
            val frosted = computeWallpaperStackBlurRadiusPx(243, 540, viewport, WallpaperBlur.FROSTED, sdk)
            assertTrue(blur in 20..25)
            assertTrue(frosted in 29..36)
            assertTrue(frosted > blur)
        }
        val landscape = WallpaperViewport(2400, 1080, 2.75f)
        assertTrue(
            computeWallpaperStackBlurRadiusPx(243, 540, landscape, WallpaperBlur.FROSTED, 30) <
                computeWallpaperStackBlurRadiusPx(243, 540, viewport, WallpaperBlur.FROSTED, 30)
        )
        assertEquals(0, computeWallpaperStackBlurRadiusPx(2, 40, viewport, WallpaperBlur.BLUR, 30))
        assertTrue(WallpaperBlur.FROSTED.hardwareRadiusDp(31) > WallpaperBlur.FROSTED.hardwareRadiusDp(33))
    }
}
