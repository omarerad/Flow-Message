package com.flowmessage.ui.theme

import com.flowmessage.data.model.activeCollectionTheme
import com.flowmessage.data.model.activeCustomTheme
import com.flowmessage.data.model.activeThemePalette
import com.flowmessage.data.model.effectiveSurfaceStyle

import android.app.WallpaperManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.flowmessage.ui.icons.LocalRetroIcons
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.ContactAvatarStyle
import com.flowmessage.data.model.DesignPresets
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.ThemeMode
import com.flowmessage.data.model.WallpaperInfo
import com.flowmessage.system.WallpaperRenderMode
import com.flowmessage.system.resolveWallpaperRenderMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

@Immutable
data class FlowThemeTokens(
    val mode: ThemeMode,
    val isDark: Boolean,
    val isDarkWallpaper: Boolean?,
    val wallpaperLuminance: Float?,
    val bg: Color,
    val surface: Color,
    val surfaceSolid: Color,
    val searchBg: Color,
    val headerBg: Color,
    val cardBg: Color,
    val hoverBg: Color,
    val border: Color,
    val accent: Color,
    val accentText: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val sim1Color: Color,
    val sim2Color: Color,
    val dangerColor: Color,
    val warningColor: Color,
    val successColor: Color,
    val fontScale: Float,
    val fontFamilyName: String?,
    val style: SurfaceStyle,
    val wallpaperBackground: Boolean,
    val isWallpaperActive: Boolean,
    val isMonochrome: Boolean,
    val isRetro: Boolean = false,
    val isMaterialYou: Boolean = false,
    val retroPalette: RetroPalette? = null,
    val wallpaperHeaderTint: Color? = null,
    val adaptiveHeaderTint: Color? = null,
    val wallpaperRenderMode: WallpaperRenderMode = WallpaperRenderMode.NONE,
    val wallpaperDominantColor: Color? = null,
    val isCrossWindowBlurEnabled: Boolean = false,
    val collectionColors: CollectionColors? = null
)

internal val FlowThemeTokens.readableAccentText: Color
    get() = if (RetroThemes.contrastRatio(accentText, accent) >= 4.5f) accentText
    else RetroThemes.bestOnColor(accent, preferredDark = Color.Black)

internal val FlowThemeTokens.accentForeground: Color
    get() = collectionColors?.takeIf { it.derivesContrastColors }?.accentForeground
        ?: retroPalette?.takeIf { it.definition.baseSurface != null }?.accentForeground ?: accent

internal val FlowThemeTokens.usesDerivedPaletteContrast: Boolean
    get() = collectionColors?.derivesContrastColors == true || retroPalette?.definition?.baseSurface != null

internal val FlowThemeTokens.opaqueHeaderBackground: Color
    get() = collectionColors?.customHeaderBackground ?: bg

fun parseColorHex(hex: String?, fallback: Color = Color(0xFF2563EB)): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching {
        var cleaned = hex.trim()
        if (!cleaned.startsWith("#")) cleaned = "#$cleaned"
        if (cleaned.length == 4) {
            val r = cleaned[1]
            val g = cleaned[2]
            val b = cleaned[3]
            cleaned = "#$r$r$g$g$b$b"
        }
        Color(AndroidColor.parseColor(cleaned))
    }.getOrDefault(fallback)
}

fun resolveAccentColor(settings: AppSettings): Color {
    val hex = settings.accentColor.takeIf { it.isNotBlank() }
        ?: DesignPresets.ACCENT_PALETTES.firstOrNull {
            it.name.equals(settings.accentName, ignoreCase = true)
        }?.hex
        ?: "#2563eb"
    return parseColorHex(hex, Color(0xFF2563EB))
}

private val DarkPrimaryText = Color(0xFF0A0A0A)

private fun wallpaperUsesLightText(
    wallpaper: WallpaperInfo?,
    style: SurfaceStyle,
    themeIsDark: Boolean,
    renderMode: WallpaperRenderMode
): Boolean? {
    if (wallpaper == null) return null

    val wallpaperColor = when (renderMode) {
        WallpaperRenderMode.SOFTWARE_BITMAP_BLUR, WallpaperRenderMode.HARDWARE_BITMAP_BLUR -> {
            val brightness = wallpaper.luminance?.takeIf { it in 0f..1f }
                ?: wallpaper.isDarkWallpaper?.let { if (it) 0.18f else 0.82f }
                ?: return null
            Color(brightness, brightness, brightness)
        }
        WallpaperRenderMode.WINDOW_CROSS_BLUR -> {
            (wallpaper.headerTintColorArgb ?: wallpaper.dominantColorArgb)?.let { Color(it).copy(alpha = 1f) }
                ?: wallpaper.supportsDarkText?.let {
                    val brightness = if (it) 0.75f else 0.25f
                    Color(brightness, brightness, brightness)
                }
                ?: return null
        }
        else -> return null
    }
    val wallpaperTint = resolveWallpaperOverlayColor(
        style = style,
        isDark = themeIsDark,
        isWallpaperActive = true,
        wallpaperLuminance = wallpaper.luminance,
        isDarkWallpaper = wallpaper.isDarkWallpaper,
        renderMode = renderMode,
        surfaceSolid = Color.Transparent
    )
    val estimatedBackground = wallpaperTint.compositeOver(wallpaperColor)
    return RetroThemes.bestOnColor(estimatedBackground, preferredDark = DarkPrimaryText) == Color.White
}

fun buildThemeTokens(
    settings: AppSettings,
    wallpaperInfo: WallpaperInfo? = null,
    isAppearanceScreen: Boolean = false,
    isCrossWindowBlurEnabled: Boolean = true,
    sdkInt: Int = if (Build.VERSION.SDK_INT == 0) 34 else Build.VERSION.SDK_INT,
    materialYouColorScheme: ColorScheme? = null
): FlowThemeTokens {
    val style = settings.effectiveSurfaceStyle
    val collection = settings.activeCustomTheme?.let { CollectionColors(it.palette) }
        ?: settings.activeCollectionTheme?.let { CollectionColors(it) }
    val isRetro = style == SurfaceStyle.RETRO
    val retroPalette = if (isRetro) RetroThemes.paletteFor(settings.retroThemeId) else null
    val mode = settings.activeThemePalette?.base ?: settings.themeMode
    val isMaterialYou = collection == null && style == SurfaceStyle.SOLID &&
        settings.materialYouEnabled && materialYouColorScheme != null
    val accentColor = resolveAccentColor(settings)
    val rawFontScale = settings.customFontScale ?: settings.fontSize.scale
    val fontScale = if (isAppearanceScreen) 1.0f else rawFontScale
    val wallpaperBackground = settings.wallpaperBackground
    val isWallpaperSupported =
        style == SurfaceStyle.BLUR || style == SurfaceStyle.MICA || style == SurfaceStyle.FROSTED_BLUR
    val isWallpaperActive = isWallpaperSupported && wallpaperBackground
    val hasBitmap = (wallpaperInfo?.hasBitmap == true && !wallpaperInfo.uri.isNullOrBlank()) ||
        !settings.activeCustomWallpaperUri.isNullOrBlank()
    val wallpaperRenderMode = resolveWallpaperRenderMode(
        isWallpaperActive = isWallpaperActive,
        hasBitmap = hasBitmap,
        sdkInt = sdkInt,
        isCrossWindowBlurEnabled = isCrossWindowBlurEnabled
    )
    val isFrostedFallback = wallpaperRenderMode == WallpaperRenderMode.FROSTED_TINT_FALLBACK
    val paletteDark = collection?.isDark ?: mode.isDark
    val useLightWallpaperText = wallpaperUsesLightText(wallpaperInfo, style, paletteDark, wallpaperRenderMode)
    val isDark = useLightWallpaperText ?: retroPalette?.isDark ?: paletteDark
    // Keep the glass surfaces readable with the same foreground used over the wallpaper.
    val paletteMode = when (useLightWallpaperText) {
        null, mode.isDark -> mode
        true -> ThemeMode.DARK
        false -> ThemeMode.LIGHT
    }

    val baseBg = collection?.background ?: parseColorHex(paletteMode.bgHex)
    val baseSurface = collection?.elevated ?: parseColorHex(paletteMode.surfaceHex)
    val baseCardBg = collection?.card ?: parseColorHex(paletteMode.cardBgHex)
    val baseHeaderBg = collection?.header ?: parseColorHex(paletteMode.headerBgHex)
    val baseBorder = collection?.divider ?: parseColorHex(paletteMode.borderHex)
    val baseSearchBg = collection?.input ?: parseColorHex(paletteMode.searchBgHex)
    val baseHoverBg = collection?.selected ?: parseColorHex(paletteMode.hoverBgHex)

    var bg = baseBg
    var surface = baseSurface
    var cardBg = baseCardBg
    var headerBg = baseHeaderBg
    var border = baseBorder
    var searchBg = baseSearchBg

    val wallpaperLum = wallpaperInfo?.luminance ?: if (isDark) 0.20f else 0.80f
    val isDarkWallpaper = wallpaperInfo?.isDarkWallpaper ?: (wallpaperLum < 0.48f)
    val opposesWallpaper = isWallpaperActive && !isFrostedFallback && (isDark != isDarkWallpaper)

    when (style) {
        SurfaceStyle.MICA, SurfaceStyle.BLUR -> {
            val baseTint = resolveGlassTintAlpha(style, isDark, isWallpaperActive)
            val tintAlpha = when {
                isFrostedFallback -> if (isDark) 0.74f else 0.80f
                opposesWallpaper -> (baseTint + 0.16f).coerceAtMost(0.88f)
                else -> baseTint
            }
            val bgAlpha = when {
                isFrostedFallback -> if (isDark) 0.56f else 0.62f
                opposesWallpaper -> if (isDark) 0.56f else 0.62f
                isWallpaperActive -> if (isDark) 0.36f else 0.42f
                else -> if (isDark) 0.46f else 0.52f
            }
            bg = baseBg.copy(alpha = bgAlpha)
            surface = baseSurface.copy(alpha = tintAlpha)
            cardBg = baseCardBg.copy(alpha = tintAlpha)
            headerBg = (collection?.header ?: baseBg).copy(alpha = tintAlpha)
            searchBg = collection?.input?.copy(alpha = tintAlpha) ?: if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
            border = collection?.divider?.copy(alpha = 0.65f) ?: if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.12f)
        }

        SurfaceStyle.FROSTED_BLUR -> {
            val baseTint = resolveGlassTintAlpha(style, isDark, isWallpaperActive)
            val tintAlpha = when {
                isFrostedFallback -> if (isDark) 0.88f else 0.92f
                opposesWallpaper -> (baseTint + 0.14f).coerceAtMost(0.92f)
                else -> baseTint
            }
            val bgAlpha = when {
                isFrostedFallback -> if (isDark) 0.68f else 0.74f
                opposesWallpaper -> if (isDark) 0.68f else 0.74f
                isWallpaperActive -> if (isDark) 0.52f else 0.58f
                else -> if (isDark) 0.62f else 0.68f
            }
            bg = baseBg.copy(alpha = bgAlpha)
            surface = baseSurface.copy(alpha = tintAlpha)
            cardBg = baseCardBg.copy(alpha = tintAlpha)
            headerBg = (collection?.header ?: baseBg).copy(alpha = tintAlpha)
            searchBg = collection?.input?.copy(alpha = tintAlpha) ?: if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.07f)
            border = collection?.divider?.copy(alpha = 0.65f) ?: if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
        }

        SurfaceStyle.MONOCHROME -> {
            if (isWallpaperActive) {
                bg = if (isDark) Color(0xFF0B0B0C).copy(alpha = 0.65f) else Color(0xFFF8F8F8).copy(alpha = 0.72f)
                surface = if (isDark) Color(0xFF121214).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.94f)
                cardBg = if (isDark) Color(0xFF18181B).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.85f)
                headerBg = if (isDark) Color(0xFF0B0B0C).copy(alpha = 0.84f) else Color(0xFFF8F8F8).copy(alpha = 0.88f)
                searchBg = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
                border = if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
            } else {
                bg = if (isDark) {
                    if (mode == ThemeMode.PITCH_BLACK) Color.Black else Color(0xFF0B0B0C)
                } else {
                    Color(0xFFF6F6F6)
                }
                surface = if (isDark) {
                    if (mode == ThemeMode.PITCH_BLACK) Color(0xFF111113) else Color(0xFF141416)
                } else {
                    Color.White
                }
                cardBg = if (isDark) {
                    if (mode == ThemeMode.PITCH_BLACK) Color(0xFF141416) else Color(0xFF18181B)
                } else {
                    Color.White
                }
                headerBg = bg
                searchBg = if (isDark) Color(0xFF1C1C1F) else Color(0xFFEAEAEA)
                border = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
            }
        }

        SurfaceStyle.SOLID -> {
            if (isMaterialYou && materialYouColorScheme != null) {
                bg = materialYouColorScheme.background
                surface = materialYouColorScheme.surface
                cardBg = materialYouColorScheme.surface
                headerBg = materialYouColorScheme.background.copy(alpha = 0.95f)
                searchBg = materialYouColorScheme.surfaceVariant
                border = materialYouColorScheme.outline.copy(alpha = 0.45f)
            }
        }

        SurfaceStyle.RETRO -> {
            val rp = retroPalette!!
            bg = rp.background
            surface = rp.surface
            cardBg = rp.surface
            headerBg = rp.toolbarBackground
            searchBg = rp.composerBackground
            border = rp.border
        }
    }

    val isMonochrome = style == SurfaceStyle.MONOCHROME
    val effectiveAccent = when {
        collection != null -> collection.accent
        isRetro && retroPalette != null -> retroPalette.accent
        isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.primary
        isMonochrome -> if (isDark) Color.White else Color(0xFF09090B)
        else -> accentColor
    }
    val effectiveAccentText = when {
        collection != null -> collection.onAccent
        isRetro && retroPalette != null -> retroPalette.onPrimary
        isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.onPrimary
        isMonochrome -> if (isDark) Color(0xFF09090B) else Color.White
        else -> Color.White
    }

    val dangerColor = when {
        collection != null -> collection.danger
        isRetro && retroPalette != null -> retroPalette.danger
        isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.error
        isMonochrome -> if (isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
        else -> Color(0xFFEF4444)
    }
    val warningColor = when {
        collection != null -> collection.warning
        isRetro && retroPalette != null -> retroPalette.warning
        isMonochrome -> if (isDark) Color(0xFFD4D4D8) else Color(0xFF3F3F46)
        else -> Color(0xFFF59E0B)
    }
    val successColor = when {
        collection != null -> collection.success
        isRetro && retroPalette != null -> retroPalette.success
        isMonochrome -> if (isDark) Color.White else Color(0xFF09090B)
        else -> Color(0xFF10B981)
    }

    val surfaceSolid = when {
        isRetro && retroPalette != null -> retroPalette.dialogBackground
        isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.surface
        isMonochrome -> if (isDark) {
            if (mode == ThemeMode.PITCH_BLACK) Color.Black else Color(0xFF141416)
        } else {
            Color.White
        }
        else -> baseSurface
    }

    val hoverBg = when {
        isRetro && retroPalette != null -> retroPalette.surfaceVariant
        isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.surfaceVariant
        isMonochrome -> if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
        else -> baseHoverBg
    }

    val fontFamilyName = when {
        settings.fontFamily.equals("System", ignoreCase = true) ||
            settings.fontFamily.equals("Default", ignoreCase = true) ||
            settings.fontFamily.equals("System Font", ignoreCase = true) -> null
        settings.fontFamily.isNotBlank() -> settings.fontFamily
        !settings.customFontName.isNullOrBlank() -> settings.customFontName
        else -> null
    }

    val useLightText = isDark

    val resolvedTextPrimary = when {
        collection != null && (useLightWallpaperText == null || useLightWallpaperText == paletteDark) -> collection.text
        isRetro && retroPalette != null -> retroPalette.mainText
        isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.onBackground
        useLightText -> Color.White
        else -> DarkPrimaryText
    }
    val resolvedTextSecondary = when {
        collection != null && (useLightWallpaperText == null || useLightWallpaperText == paletteDark) -> collection.secondary
        isRetro && retroPalette != null -> retroPalette.secondaryText
        isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.onSurfaceVariant
        isWallpaperActive && useLightText -> if (isMonochrome) Color(0xFFD4D4D8) else Color(0xFFE2E8F0)
        isWallpaperActive && !useLightText -> if (isMonochrome) Color(0xFF3F3F46) else Color(0xFF334155)
        isDark -> if (isMonochrome) Color(0xFFA1A1AA) else Color(0xFF94A3B8)
        else -> if (isMonochrome) Color(0xFF71717A) else Color(0xFF64748B)
    }
    val resolvedTextMuted = when {
        collection != null && (useLightWallpaperText == null || useLightWallpaperText == paletteDark) -> collection.muted
        isRetro && retroPalette != null -> retroPalette.mutedText
        isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.onSurfaceVariant.copy(alpha = 0.72f)
        wallpaperRenderMode == WallpaperRenderMode.SOFTWARE_BITMAP_BLUR -> resolvedTextSecondary
        isWallpaperActive && useLightText -> if (isMonochrome) Color(0xFFA1A1AA) else Color(0xFFCBD5E1)
        isWallpaperActive && !useLightText -> if (isMonochrome) Color(0xFF52525B) else Color(0xFF475569)
        isDark -> if (isMonochrome) Color(0xFF52525B) else Color(0xFF64748B)
        else -> if (isMonochrome) Color(0xFFA1A1AA) else Color(0xFF94A3B8)
    }

    return FlowThemeTokens(
        mode = mode,
        isDark = isDark,
        isDarkWallpaper = wallpaperInfo?.isDarkWallpaper,
        wallpaperLuminance = wallpaperInfo?.luminance,
        bg = bg,
        surface = surface,
        surfaceSolid = surfaceSolid,
        searchBg = searchBg,
        headerBg = headerBg,
        cardBg = cardBg,
        hoverBg = hoverBg,
        border = border,
        accent = effectiveAccent,
        accentText = effectiveAccentText,
        textPrimary = resolvedTextPrimary,
        textSecondary = resolvedTextSecondary,
        textMuted = resolvedTextMuted,
        sim1Color = when {
            isRetro && retroPalette != null -> retroPalette.primary
            isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.primary
            isMonochrome -> if (isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
            else -> Color(0xFF10B981)
        },
        sim2Color = when {
            isRetro && retroPalette != null -> retroPalette.secondary
            isMaterialYou && materialYouColorScheme != null -> materialYouColorScheme.secondary
            isMonochrome -> if (isDark) Color(0xFFA1A1AA) else Color(0xFF71717A)
            else -> Color(0xFF3B82F6)
        },
        dangerColor = dangerColor,
        warningColor = warningColor,
        successColor = successColor,
        fontScale = fontScale,
        fontFamilyName = fontFamilyName,
        style = style,
        wallpaperBackground = wallpaperBackground,
        isWallpaperActive = isWallpaperActive,
        isMonochrome = isMonochrome,
        isRetro = isRetro,
        isMaterialYou = isMaterialYou,
        retroPalette = retroPalette,
        wallpaperHeaderTint = wallpaperInfo?.headerTintColorArgb?.let { Color(it) },
        adaptiveHeaderTint = wallpaperInfo?.adaptiveHeaderTintColorArgb?.let { Color(it) },
        wallpaperRenderMode = wallpaperRenderMode,
        wallpaperDominantColor = wallpaperInfo?.dominantColorArgb?.let { Color(it) },
        isCrossWindowBlurEnabled = isCrossWindowBlurEnabled,
        collectionColors = collection
    )
}

val LocalFlowTheme = staticCompositionLocalOf {
    buildThemeTokens(AppSettings())
}

val LocalHazeState = compositionLocalOf<HazeState?> { null }
internal val LocalHeaderHazeState = compositionLocalOf<HazeState?> { null }
val LocalContactAvatarStyle = compositionLocalOf { ContactAvatarStyle.ABSTRACT }
val LocalAssignContactPhotos = compositionLocalOf { true }

/**
 * Resolves theme-wide glass blur radius (adapted automatically by Haze for screen density).
 */
fun resolveGlassBlurRadius(style: SurfaceStyle, isWallpaperActive: Boolean): Dp {
    return when (style) {
        SurfaceStyle.MICA, SurfaceStyle.BLUR -> if (isWallpaperActive) 36.dp else 24.dp
        SurfaceStyle.FROSTED_BLUR -> if (isWallpaperActive) 64.dp else 48.dp
        SurfaceStyle.MONOCHROME -> if (isWallpaperActive) 22.dp else 0.dp
        SurfaceStyle.SOLID, SurfaceStyle.RETRO -> 0.dp
    }
}

/**
 * Resolves glass surface tint opacity above the blurred background.
 */
fun resolveGlassTintAlpha(style: SurfaceStyle, isDark: Boolean, isWallpaperActive: Boolean): Float {
    return when (style) {
        SurfaceStyle.MICA, SurfaceStyle.BLUR -> if (isWallpaperActive) {
            if (isDark) 0.70f else 0.75f
        } else {
            if (isDark) 0.60f else 0.65f
        }
        SurfaceStyle.FROSTED_BLUR -> if (isWallpaperActive) {
            if (isDark) 0.85f else 0.90f
        } else {
            if (isDark) 0.80f else 0.85f
        }
        SurfaceStyle.MONOCHROME -> if (isDark) 0.64f else 0.72f
        SurfaceStyle.SOLID, SurfaceStyle.RETRO -> 1f
    }
}

/**
 * Resolves subtle border opacity for Blur (12%) and Frosted Blur (8%) glass surfaces.
 */
fun resolveGlassBorderColor(style: SurfaceStyle, isDark: Boolean, fallback: Color): Color {
    return when (style) {
        SurfaceStyle.MICA, SurfaceStyle.BLUR ->
            if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.12f)
        SurfaceStyle.FROSTED_BLUR ->
            if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)
        SurfaceStyle.MONOCHROME ->
            if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
        SurfaceStyle.SOLID, SurfaceStyle.RETRO -> fallback
    }
}

/**
 * Resolved neutral header blur tint & backing colors for Blur and Frosted Blur themes.
 * Uses neutral dark charcoal/black in Dark Mode and soft off-white in Light Mode,
 * scaling opacity with cached wallpaper luminance to preserve white/black text readability.
 */
data class HeaderBlurSpec(
    val tintColor: Color,
    val backingColor: Color,
    val fallbackTopColor: Color
)

fun resolveHeaderBlurSpec(
    style: SurfaceStyle,
    mode: ThemeMode,
    isDark: Boolean,
    isWallpaperActive: Boolean,
    wallpaperLuminance: Float?,
    surfaceSolid: Color,
    bg: Color,
    isWindowCrossBlur: Boolean = false
): HeaderBlurSpec {
    val neutralBase = if (isDark) {
        if (mode == ThemeMode.PITCH_BLACK || style == SurfaceStyle.MONOCHROME) Color.Black else Color(0xFF0B0D10)
    } else {
        Color(0xFFFAFAFC)
    }

    if (!isWallpaperActive) {
        val tintAlpha = resolveGlassTintAlpha(style, isDark, isWallpaperActive = false)
        val fallbackAlpha = resolveGlassFallbackAlpha(style)
        return HeaderBlurSpec(
            tintColor = surfaceSolid.copy(alpha = tintAlpha),
            backingColor = surfaceSolid.copy(alpha = 0.92f),
            fallbackTopColor = bg.copy(alpha = fallbackAlpha)
        )
    }

    val lum = (wallpaperLuminance ?: if (isDark) 0.30f else 0.70f).coerceIn(0f, 1f)
    // Opposing brightness increases neutral tint opacity within a translucent range
    // so bright wallpapers never wash out white text (Dark Mode) and dark wallpapers
    // never obscure black text (Light Mode).
    val opposingBoost = if (isDark) {
        ((lum - 0.35f) / 0.65f).coerceIn(0f, 1f)
    } else {
        ((0.65f - lum) / 0.65f).coerceIn(0f, 1f)
    }

    val tintAlpha = when (style) {
        SurfaceStyle.MICA, SurfaceStyle.BLUR -> if (isDark) {
            0.26f + 0.14f * opposingBoost // 26%..40%
        } else {
            0.22f + 0.14f * opposingBoost // 22%..36%
        }
        SurfaceStyle.FROSTED_BLUR -> if (isDark) {
            0.40f + 0.14f * opposingBoost // 40%..54%
        } else {
            0.36f + 0.14f * opposingBoost // 36%..50%
        }
        SurfaceStyle.MONOCHROME -> 0.42f + 0.10f * opposingBoost
        SurfaceStyle.SOLID, SurfaceStyle.RETRO -> 1f
    }

    // In Compose bitmap modes (HARDWARE_BITMAP_BLUR / SOFTWARE_BITMAP_BLUR), WallpaperBackground
    // is inside HazeSource, so an opaque backingColor behind the blur layer prevents unblurred
    // scrolling list rows from bleeding through while keeping the blurred wallpaper 100% intact.
    // In WINDOW_CROSS_BLUR, sharp list rows above the header fade zone are masked cleanly via
    // headerContentFadeMask, so backing stays light enough to let the live wallpaper shine through.
    val backingAlpha = if (!isWindowCrossBlur) {
        1.0f
    } else {
        when (style) {
            SurfaceStyle.FROSTED_BLUR -> (if (isDark) 0.28f else 0.30f) + 0.10f * opposingBoost
            SurfaceStyle.MONOCHROME -> 0.34f + 0.08f * opposingBoost
            SurfaceStyle.MICA, SurfaceStyle.BLUR -> (if (isDark) 0.16f else 0.18f) + 0.10f * opposingBoost
            SurfaceStyle.SOLID, SurfaceStyle.RETRO -> 1f
        }
    }

    val fallbackAlpha = when (style) {
        SurfaceStyle.FROSTED_BLUR -> (if (isDark) 0.58f else 0.62f) + 0.12f * opposingBoost
        SurfaceStyle.MICA, SurfaceStyle.BLUR -> (if (isDark) 0.40f else 0.44f) + 0.14f * opposingBoost
        SurfaceStyle.MONOCHROME -> 0.62f + 0.10f * opposingBoost
        SurfaceStyle.SOLID, SurfaceStyle.RETRO -> 1f
    }

    return HeaderBlurSpec(
        tintColor = neutralBase.copy(alpha = tintAlpha),
        backingColor = neutralBase.copy(alpha = backingAlpha.coerceIn(0f, 1f)),
        fallbackTopColor = neutralBase.copy(alpha = fallbackAlpha.coerceIn(0f, 0.85f))
    )
}

/**
 * Resolves the wallpaper-only overlay in the selected render mode.
 *
 * Acrylic uses a neutral black tint in Dark Mode and a neutral white tint in Light Mode.
 * Its opacity increases when the wallpaper and foreground have opposing contrast needs.
 *
 * Blur keeps its bitmap colors and uses only a dark contrast scrim over the system wallpaper
 * in Dark Mode. An unavailable wallpaper uses the existing frosted tint fallback.
 *
 * Never uses dominant wallpaper color extraction to alter tint hue.
 */
fun resolveWallpaperOverlayColor(
    style: SurfaceStyle,
    isDark: Boolean,
    isWallpaperActive: Boolean,
    wallpaperLuminance: Float?,
    isDarkWallpaper: Boolean?,
    renderMode: WallpaperRenderMode,
    surfaceSolid: Color
): Color {
    val isFrosted = style == SurfaceStyle.FROSTED_BLUR
    val isMonochrome = style == SurfaceStyle.MONOCHROME
    if (renderMode == WallpaperRenderMode.FROSTED_TINT_FALLBACK) {
        val alpha = when {
            isMonochrome -> if (isDark) 0.56f else 0.62f
            isFrosted -> if (isDark) 0.42f else 0.48f
            else -> if (isDark) 0.26f else 0.30f
        }
        return surfaceSolid.copy(alpha = alpha)
    }

    if (renderMode == WallpaperRenderMode.WINDOW_TINT) {
        // The system image may have sharp, high-contrast details behind text.
        val tint = if (isDark) Color.Black else Color.White
        val alpha = if (isFrosted) 0.78f else 0.68f
        return tint.copy(alpha = alpha)
    }

    if (!isWallpaperActive) {
        return when {
            isMonochrome -> if (isDark) Color.Black.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.12f)
            isFrosted -> surfaceSolid.copy(alpha = if (isDark) 0.16f else 0.24f)
            else -> surfaceSolid.copy(alpha = if (isDark) 0.06f else 0.08f)
        }
    }

    val effectiveLum = (wallpaperLuminance ?: when (isDarkWallpaper) {
        true -> 0.22f
        false -> 0.78f
        null -> if (isDark) 0.25f else 0.75f
    }).coerceIn(0f, 1f)

    if (isFrosted) {
        // The Acrylic tint sits above either the bitmap or the system-rendered wallpaper.
        return if (isDark) {
            val brightBoost = ((effectiveLum - 0.35f) / 0.65f).coerceIn(0f, 1f)
            Color.Black.copy(alpha = 0.26f + 0.22f * brightBoost)
        } else {
            val darkBoost = ((0.65f - effectiveLum) / 0.65f).coerceIn(0f, 1f)
            Color.White.copy(alpha = 0.28f + 0.18f * darkBoost)
        }
    }

    if (style == SurfaceStyle.MICA || style == SurfaceStyle.BLUR) {
        if (renderMode != WallpaperRenderMode.WINDOW_CROSS_BLUR || !isDark) return Color.Transparent
        val brightBoost = ((effectiveLum - 0.35f) / 0.65f).coerceIn(0f, 1f)
        return Color.Black.copy(alpha = 0.12f + 0.26f * brightBoost)
    }

    val baseAlpha = 0x40 / 255f

    return if (isDark) {
        val brightBoost = ((effectiveLum - 0.35f) / 0.65f).coerceIn(0f, 1f)
        val alpha = when {
            isMonochrome -> 0.50f + 0.22f * brightBoost
            else -> baseAlpha + 0.34f * brightBoost
        }
        Color.Black.copy(alpha = alpha.coerceIn(0f, 0.85f))
    } else {
        val darkBoost = ((0.65f - effectiveLum) / 0.65f).coerceIn(0f, 1f)
        val alpha = when {
            isMonochrome -> 0.52f + 0.20f * darkBoost
            else -> baseAlpha + 0.36f * darkBoost
        }
        Color.White.copy(alpha = alpha.coerceIn(0f, 0.85f))
    }
}

/**
 * Resolves opaque fallback alpha when blur is unsupported or disabled on older APIs.
 */
fun resolveGlassFallbackAlpha(style: SurfaceStyle): Float {
    return when (style) {
        SurfaceStyle.FROSTED_BLUR -> 0.96f
        SurfaceStyle.MICA, SurfaceStyle.BLUR -> 0.94f
        SurfaceStyle.MONOCHROME -> 0.96f
        SurfaceStyle.SOLID, SurfaceStyle.RETRO -> 1f
    }
}

@Composable
fun Modifier.hazeSourceContent(zIndex: Float = 0f, key: Any? = null): Modifier {
    val hazeState = LocalHazeState.current
    return if (hazeState != null) {
        this.hideDirectContentBehindClearModal(hazeState)
            .hazeSource(state = hazeState, zIndex = zIndex, key = key)
    } else {
        this
    }
}

@Composable
fun FlowMessagesTheme(
    settings: AppSettings,
    wallpaperInfo: WallpaperInfo? = null,
    isCrossWindowBlurEnabled: Boolean = false,
    isAppearanceScreen: Boolean = false,
    animateThemeColors: Boolean = true,
    hazeState: HazeState = remember { HazeState() },
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var seedColors by remember { mutableStateOf(MaterialYouResolver.getCachedSeedColors()) }
    val shouldUseMaterialYou = settings.activeThemePalette == null && settings.style == SurfaceStyle.SOLID && settings.materialYouEnabled

    val usesLegacyWallpaperColors = shouldUseMaterialYou &&
        Build.VERSION.SDK_INT in Build.VERSION_CODES.O_MR1 until Build.VERSION_CODES.S
    var wallpaperColorVersion by remember { mutableIntStateOf(0) }
    if (usesLegacyWallpaperColors) {
        DisposableEffect(context) {
            val wallpaperManager = WallpaperManager.getInstance(context)
            val listener = WallpaperManager.OnColorsChangedListener { _, which ->
                if ((which and WallpaperManager.FLAG_SYSTEM) != 0) wallpaperColorVersion++
            }
            val registered = runCatching {
                wallpaperManager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper()))
            }.isSuccess
            onDispose {
                if (registered) runCatching { wallpaperManager.removeOnColorsChangedListener(listener) }
            }
        }
    }
    LaunchedEffect(usesLegacyWallpaperColors, wallpaperColorVersion, resumeTick) {
        if (usesLegacyWallpaperColors) {
            seedColors = MaterialYouResolver.extractWallpaperSeedColors(context, forceRefresh = true)
        }
    }

    val materialYouColorScheme = remember(
        shouldUseMaterialYou,
        settings.themeMode.isDark,
        seedColors,
        configuration,
        wallpaperInfo?.uri,
        wallpaperInfo?.headerTintColorArgb,
        resumeTick
    ) {
        if (shouldUseMaterialYou) {
            MaterialYouResolver.resolveColorScheme(
                context = context,
                isDark = settings.themeMode.isDark,
                seedColors = seedColors
            )
        } else {
            null
        }
    }

    val rawTokens = remember(
        settings,
        wallpaperInfo,
        isCrossWindowBlurEnabled,
        isAppearanceScreen,
        materialYouColorScheme
    ) {
        buildThemeTokens(
            settings = settings,
            wallpaperInfo = wallpaperInfo,
            isAppearanceScreen = isAppearanceScreen,
            isCrossWindowBlurEnabled = isCrossWindowBlurEnabled,
            sdkInt = Build.VERSION.SDK_INT,
            materialYouColorScheme = materialYouColorScheme
        )
    }

    val motionConfig = rememberMotionConfig(settings.animationsEnabled, settings.reduceMotion)
    val colorAnimSpec = remember(motionConfig, animateThemeColors) {
        if (animateThemeColors) motionConfig.defaultEffects<Color>() else snap()
    }
    val animBg by animateColorAsState(rawTokens.bg, colorAnimSpec, label = "themeBg")
    val animSurface by animateColorAsState(rawTokens.surface, colorAnimSpec, label = "themeSurface")
    val animSurfaceSolid by animateColorAsState(rawTokens.surfaceSolid, colorAnimSpec, label = "themeSurfaceSolid")
    val animSearchBg by animateColorAsState(rawTokens.searchBg, colorAnimSpec, label = "themeSearchBg")
    val animHeaderBg by animateColorAsState(rawTokens.headerBg, colorAnimSpec, label = "themeHeaderBg")
    val animCardBg by animateColorAsState(rawTokens.cardBg, colorAnimSpec, label = "themeCardBg")
    val animHoverBg by animateColorAsState(rawTokens.hoverBg, colorAnimSpec, label = "themeHoverBg")
    val animBorder by animateColorAsState(rawTokens.border, colorAnimSpec, label = "themeBorder")
    val animAccent by animateColorAsState(rawTokens.accent, colorAnimSpec, label = "themeAccent")
    val animAccentText by animateColorAsState(rawTokens.accentText, colorAnimSpec, label = "themeAccentText")
    val animTextPrimary by animateColorAsState(rawTokens.textPrimary, colorAnimSpec, label = "themeTextPrimary")
    val animTextSecondary by animateColorAsState(rawTokens.textSecondary, colorAnimSpec, label = "themeTextSecondary")
    val animTextMuted by animateColorAsState(rawTokens.textMuted, colorAnimSpec, label = "themeTextMuted")

    val tokens = if (!animateThemeColors) rawTokens else rawTokens.copy(
        bg = animBg,
        surface = animSurface,
        surfaceSolid = animSurfaceSolid,
        searchBg = animSearchBg,
        headerBg = animHeaderBg,
        cardBg = animCardBg,
        hoverBg = animHoverBg,
        border = animBorder,
        accent = animAccent,
        accentText = animAccentText,
        textPrimary = animTextPrimary,
        textSecondary = animTextSecondary,
        textMuted = animTextMuted
    )

    val fontKey = tokens.fontFamilyName ?: "System"
    val fontFamily = rememberFlowFontFamily(
        fontFamilyKey = fontKey,
        customFontUri = settings.customFontUri
    )

    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, tokens.fontScale, isAppearanceScreen) {
        val effectiveScale = if (isAppearanceScreen) 1.0f else tokens.fontScale.coerceIn(0.75f, MaxDisplayFontScalePercent / 100f)
        Density(density = baseDensity.density, fontScale = baseDensity.fontScale * effectiveScale)
    }

    val typography = remember(fontFamily, isAppearanceScreen) {
        buildFlowTypography(
            fontFamily = fontFamily,
            fontScale = 1.0f,
            isAppearancePage = isAppearanceScreen
        )
    }

    val typographyConfig = remember(fontKey, settings.customFontUri, isAppearanceScreen) {
        TypographyConfig(
            fontScale = 1.0f,
            fontFamilyKey = fontKey,
            customFontUri = settings.customFontUri,
            isAppearancePage = isAppearanceScreen
        )
    }

    val colorScheme = remember(tokens, materialYouColorScheme) {
        val scheme = when {
            materialYouColorScheme != null -> materialYouColorScheme
            tokens.isRetro && tokens.retroPalette != null -> {
                val rp = tokens.retroPalette
                if (tokens.isDark) {
                    darkColorScheme(
                        primary = rp.primary,
                        onPrimary = rp.onPrimary,
                        primaryContainer = rp.surfaceVariant,
                        onPrimaryContainer = rp.mainText,
                        secondary = rp.secondary,
                        onSecondary = rp.onSecondary,
                        tertiary = rp.accent,
                        background = rp.background,
                        onBackground = rp.mainText,
                        surface = rp.surface,
                        onSurface = rp.mainText,
                        surfaceVariant = rp.surfaceVariant,
                        onSurfaceVariant = rp.secondaryText,
                        outline = rp.border,
                        error = rp.danger,
                        onError = if (rp.definition.baseError == null) Color.White else onComposeSurface(rp.danger)
                    )
                } else {
                    lightColorScheme(
                        primary = rp.primary,
                        onPrimary = rp.onPrimary,
                        primaryContainer = rp.surfaceVariant,
                        onPrimaryContainer = rp.mainText,
                        secondary = rp.secondary,
                        onSecondary = rp.onSecondary,
                        tertiary = rp.accent,
                        background = rp.background,
                        onBackground = rp.mainText,
                        surface = rp.surface,
                        onSurface = rp.mainText,
                        surfaceVariant = rp.surfaceVariant,
                        onSurfaceVariant = rp.secondaryText,
                        outline = rp.border,
                        error = rp.danger,
                        onError = if (rp.definition.baseError == null) Color.White else onComposeSurface(rp.danger)
                    )
                }
            }
            tokens.isDark -> {
                darkColorScheme(
                    primary = tokens.accent,
                    onPrimary = tokens.accentText,
                    secondary = tokens.accent,
                    onSecondary = tokens.accentText,
                    background = tokens.surfaceSolid,
                    onBackground = tokens.textPrimary,
                    surface = tokens.surfaceSolid,
                    onSurface = tokens.textPrimary,
                    surfaceVariant = tokens.hoverBg,
                    onSurfaceVariant = tokens.textSecondary,
                    outline = tokens.border,
                    error = tokens.dangerColor,
                    onError = Color.White
                )
            }
            else -> {
                lightColorScheme(
                    primary = tokens.accent,
                    onPrimary = tokens.accentText,
                    secondary = tokens.accent,
                    onSecondary = tokens.accentText,
                    background = tokens.surfaceSolid,
                    onBackground = tokens.textPrimary,
                    surface = tokens.surfaceSolid,
                    onSurface = tokens.textPrimary,
                    surfaceVariant = tokens.hoverBg,
                    onSurfaceVariant = tokens.textSecondary,
                    outline = tokens.border,
                    error = tokens.dangerColor,
                    onError = Color.White
                )
            }
        }
        val palette = tokens.collectionColors
        if (palette == null) scheme else scheme.copy(
            primaryContainer = palette.selected,
            onPrimaryContainer = onComposeSurface(palette.selected, palette.text),
            secondaryContainer = palette.card,
            onSecondaryContainer = onComposeSurface(palette.card, palette.secondary),
            tertiary = tokens.accent,
            onTertiary = tokens.accentText,
            tertiaryContainer = palette.header,
            onTertiaryContainer = onComposeSurface(palette.header, palette.text),
            background = tokens.bg.copy(alpha = 1f),
            surfaceContainer = palette.elevated,
            surfaceContainerLow = palette.card,
            surfaceContainerHigh = palette.modal,
            surfaceTint = tokens.accent,
            outlineVariant = tokens.border,
            errorContainer = palette.card,
            onErrorContainer = onComposeSurface(palette.card, tokens.dangerColor),
            onError = onComposeSurface(tokens.dangerColor)
        )
    }

    val glassTier = if (settings.activeCustomTheme != null) GlassTier.OFF else rememberGlassTier(settings)
    val needsBackdrop = glassTier != GlassTier.OFF ||
        (tokens.style != SurfaceStyle.SOLID && tokens.style != SurfaceStyle.RETRO)

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalFlowTheme provides tokens,
        LocalRetroIcons provides settings.usesRetroIcons,
        LocalHazeState provides hazeState.takeIf { needsBackdrop },
        LocalHeaderHazeState provides hazeState,
        LocalClearModalBackdrop provides remember { ClearModalBackdrop() },
        LocalGlassTier provides glassTier,
        LocalLiquidGlassStyle provides settings.liquidGlassStyle,
        LocalTypographyConfig provides typographyConfig,
        LocalMotionConfig provides motionConfig,
        LocalContactAvatarStyle provides settings.contactAvatarStyle,
        LocalAssignContactPhotos provides settings.assignContactPhotos
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content
        )
    }
}
