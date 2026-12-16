package com.flowmessage.ui.theme

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

@Immutable
data class WallpaperSeedColors(
    val primaryArgb: Int,
    val secondaryArgb: Int? = null,
    val tertiaryArgb: Int? = null
)

object MaterialYouResolver {

    @Volatile
    private var cachedSeedColors: WallpaperSeedColors? = null

    @Volatile
    private var hasAttemptedExtraction: Boolean = false

    fun getCachedSeedColors(): WallpaperSeedColors? = cachedSeedColors

    suspend fun extractWallpaperSeedColors(
        context: Context,
        forceRefresh: Boolean = false
    ): WallpaperSeedColors? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Native dynamic color APIs handle wallpaper extraction directly on API 31+.
            return null
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            return null
        }
        if (!forceRefresh && hasAttemptedExtraction) {
            return cachedSeedColors
        }

        return withContext(Dispatchers.IO) {
            val extracted = runCatching {
                val wm = WallpaperManager.getInstance(context.applicationContext)
                val colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM) ?: return@runCatching null
                WallpaperSeedColors(
                    primaryArgb = colors.primaryColor.toArgb(),
                    secondaryArgb = colors.secondaryColor?.toArgb(),
                    tertiaryArgb = colors.tertiaryColor?.toArgb()
                )
            }.getOrNull()

            cachedSeedColors = extracted
            hasAttemptedExtraction = true
            extracted
        }
    }

    fun resolveColorScheme(
        context: Context,
        isDark: Boolean,
        seedColors: WallpaperSeedColors?,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): ColorScheme {
        if (sdkInt >= Build.VERSION_CODES.S && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return if (isDark) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
        }

        if (sdkInt >= Build.VERSION_CODES.P && seedColors != null) {
            return buildTonalColorSchemeFromSeed(
                seed = seedColors,
                isDark = isDark
            )
        }

        return buildGenericMaterial3ColorScheme(isDark = isDark)
    }

    /**
     * Generates a coordinated Material 3-inspired ColorScheme from wallpaper seed colors
     * for Android 9-11 (API 28-30).
     */
    internal fun buildTonalColorSchemeFromSeed(
        seed: WallpaperSeedColors,
        isDark: Boolean
    ): ColorScheme {
        val primaryHsl = argbToHsl(seed.primaryArgb)
        val hue = primaryHsl[0]
        val baseSat = primaryHsl[1].coerceIn(0.25f, 0.78f)

        val secondaryHue = seed.secondaryArgb?.let { argb ->
            argbToHsl(argb)[0]
        } ?: ((hue + 32f) % 360f)

        val tertiaryHue = seed.tertiaryArgb?.let { argb ->
            argbToHsl(argb)[0]
        } ?: ((hue + 64f) % 360f)

        return if (isDark) {
            val primary = hslColor(hue, (baseSat * 0.85f).coerceIn(0.35f, 0.75f), 0.76f)
            val onPrimary = hslColor(hue, (baseSat * 0.75f).coerceIn(0.30f, 0.70f), 0.18f)
            val primaryContainer = hslColor(hue, (baseSat * 0.68f).coerceIn(0.25f, 0.65f), 0.28f)
            val onPrimaryContainer = hslColor(hue, (baseSat * 0.80f).coerceIn(0.35f, 0.80f), 0.90f)

            val secondary = hslColor(secondaryHue, 0.34f, 0.74f)
            val onSecondary = hslColor(secondaryHue, 0.32f, 0.20f)
            val secondaryContainer = hslColor(secondaryHue, 0.28f, 0.27f)
            val onSecondaryContainer = hslColor(secondaryHue, 0.34f, 0.88f)

            val tertiary = hslColor(tertiaryHue, 0.42f, 0.76f)
            val onTertiary = hslColor(tertiaryHue, 0.38f, 0.19f)

            val background = hslColor(hue, 0.10f, 0.08f)
            val onBackground = Color(0xFFE6E1E5)
            val surface = hslColor(hue, 0.11f, 0.11f)
            val onSurface = Color(0xFFE6E1E5)
            val surfaceVariant = hslColor(hue, 0.13f, 0.17f)
            val onSurfaceVariant = Color(0xFFCAC4D0)
            val outline = hslColor(hue, 0.12f, 0.32f)

            darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondary = secondary,
                onSecondary = onSecondary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = tertiary,
                onTertiary = onTertiary,
                background = background,
                onBackground = onBackground,
                surface = surface,
                onSurface = onSurface,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onSurfaceVariant,
                outline = outline,
                error = Color(0xFFF2B8B5),
                onError = Color(0xFF601410)
            )
        } else {
            val primary = hslColor(hue, (baseSat * 0.92f).coerceIn(0.38f, 0.78f), 0.42f)
            val onPrimary = Color.White
            val primaryContainer = hslColor(hue, (baseSat * 0.82f).coerceIn(0.35f, 0.78f), 0.89f)
            val onPrimaryContainer = hslColor(hue, (baseSat * 0.85f).coerceIn(0.35f, 0.80f), 0.16f)

            val secondary = hslColor(secondaryHue, 0.32f, 0.44f)
            val onSecondary = Color.White
            val secondaryContainer = hslColor(secondaryHue, 0.34f, 0.89f)
            val onSecondaryContainer = hslColor(secondaryHue, 0.38f, 0.18f)

            val tertiary = hslColor(tertiaryHue, 0.38f, 0.44f)
            val onTertiary = Color.White

            val background = hslColor(hue, 0.14f, 0.97f)
            val onBackground = Color(0xFF1C1B1F)
            val surface = hslColor(hue, 0.16f, 0.99f)
            val onSurface = Color(0xFF1C1B1F)
            val surfaceVariant = hslColor(hue, 0.16f, 0.91f)
            val onSurfaceVariant = Color(0xFF49454F)
            val outline = hslColor(hue, 0.12f, 0.68f)

            lightColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondary = secondary,
                onSecondary = onSecondary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = tertiary,
                onTertiary = onTertiary,
                background = background,
                onBackground = onBackground,
                surface = surface,
                onSurface = onSurface,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onSurfaceVariant,
                outline = outline,
                error = Color(0xFFB3261E),
                onError = Color.White
            )
        }
    }

    /**
     * Built-in generic Material 3-inspired ColorScheme for Android 8.1 and older
     * or when wallpaper color extraction is unavailable.
     */
    internal fun buildGenericMaterial3ColorScheme(isDark: Boolean): ColorScheme {
        return if (isDark) {
            darkColorScheme(
                primary = Color(0xFFD0BCFF),
                onPrimary = Color(0xFF381E72),
                primaryContainer = Color(0xFF4F378B),
                onPrimaryContainer = Color(0xFFEADDFF),
                secondary = Color(0xFFCCC2DC),
                onSecondary = Color(0xFF332D41),
                secondaryContainer = Color(0xFF4A4458),
                onSecondaryContainer = Color(0xFFE8DEF8),
                tertiary = Color(0xFFEFB8C8),
                onTertiary = Color(0xFF492532),
                background = Color(0xFF141218),
                onBackground = Color(0xFFE6E0E9),
                surface = Color(0xFF1C1B20),
                onSurface = Color(0xFFE6E0E9),
                surfaceVariant = Color(0xFF2B2930),
                onSurfaceVariant = Color(0xFFCAC4D0),
                outline = Color(0xFF49454F),
                error = Color(0xFFF2B8B5),
                onError = Color(0xFF601410)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF6750A4),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFEADDFF),
                onPrimaryContainer = Color(0xFF21005D),
                secondary = Color(0xFF625B71),
                onSecondary = Color.White,
                secondaryContainer = Color(0xFFE8DEF8),
                onSecondaryContainer = Color(0xFF1D192B),
                tertiary = Color(0xFF7D5260),
                onTertiary = Color.White,
                background = Color(0xFFFEF7FF),
                onBackground = Color(0xFF1D1B20),
                surface = Color(0xFFFFFFFF),
                onSurface = Color(0xFF1D1B20),
                surfaceVariant = Color(0xFFE7E0EC),
                onSurfaceVariant = Color(0xFF49454F),
                outline = Color(0xFF79747E),
                error = Color(0xFFB3261E),
                onError = Color.White
            )
        }
    }

    private fun argbToHsl(argb: Int): FloatArray {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        val l = (max + min) / 2f
        val s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f))
        val h = when {
            delta == 0f -> 0f
            max == r -> 60f * (((g - b) / delta) % 6f)
            max == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        return floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    private fun hslColor(hue: Float, saturation: Float, lightness: Float): Color {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Color(
            red = (r1 + m).coerceIn(0f, 1f),
            green = (g1 + m).coerceIn(0f, 1f),
            blue = (b1 + m).coerceIn(0f, 1f),
            alpha = 1f
        )
    }
}
