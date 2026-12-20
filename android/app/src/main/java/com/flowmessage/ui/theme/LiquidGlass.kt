package com.flowmessage.ui.theme

import android.app.ActivityManager
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BlendMode
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlendMode as ComposeBlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow as BackdropShadow
import com.kyant.shapes.Capsule
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.system.FROSTED_BACKDROP_BLUR_DP
import dev.chrisbanes.haze.HazeState
import kotlin.math.ceil
import kotlin.math.roundToInt

internal enum class GlassTier { OFF, TINT, BLUR, REFRACTION }

internal val LocalGlassTier = compositionLocalOf { GlassTier.OFF }
internal val LocalLiquidGlassStyle = compositionLocalOf { LiquidGlassStyle.ACCENTED }
internal const val WALLPAPER_BACKDROP = "liquid-glass-wallpaper"

internal val FlowThemeTokens.clearLiquidGlassFaceTint: Color
    get() = surfaceSolid.copy(alpha = 0.20f)

@Composable
internal fun frostedBackdropGlass(
    shape: Shape,
    wallpaperOnly: Boolean = true,
    backdropWindowId: Any? = null,
    drawShadow: Boolean = true
): Modifier {
    val theme = LocalFlowTheme.current
    val view = LocalView.current
    val sourceWindow = backdropWindowId ?: LocalFrostedBackdropWindow.current
    val neutralTint = lerp(theme.surfaceSolid, theme.textPrimary, if (theme.isDark) 0.09f else 0.05f)
    val wallpaperTint = theme.wallpaperDominantColor?.takeIf { theme.isWallpaperActive }
    val panelTint = if (wallpaperTint != null) lerp(neutralTint, wallpaperTint, 0.08f) else neutralTint
    val backdropAlpha = 0.18f
    val wallpaperSample = Modifier.sampleFrostedWallpaper(alpha = backdropAlpha)
    val liveWallpaper = theme.wallpaperRenderMode.usesSystemWallpaper
    val backdrop = wallpaperSample ?: if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && view.isHardwareAccelerated &&
        LocalHazeState.current != null
    ) {
        Modifier.sampleGlassBackdrop(
            tier = GlassTier.BLUR,
            optics = GlassOptics(FROSTED_BACKDROP_BLUR_DP * 2f, edgeWidthDp = 0f, bendDp = 0f),
            shape = shape,
            wallpaperOnly = wallpaperOnly,
            saturation = FrostedBackdropSaturation,
            backdropWindowId = sourceWindow,
            sourceMaxZ = null,
            base = Color.Transparent,
            skipWallpaperSource = liveWallpaper,
            contrastRange = Offset(0f, 1f),
            fallbackWash = Color.Transparent,
            missingBackdrop = Color.Transparent,
            replaceBackdrop = false,
            frostedWindowDensity = false,
            sampleAlpha = backdropAlpha
        )
    } else {
        Modifier
    }
    // Keep wallpaper color visible through the sample and suppress sharp content behind the panel.
    return (if (drawShadow) Modifier.dropShadow(shape, Shadow(radius = 12.dp, color = Color.Black.copy(alpha = 0.20f))) else Modifier)
        .clip(shape)
        .background(panelTint.copy(alpha = 0.94f))
        .then(backdrop)
        .border(0.75.dp, Color.White.copy(alpha = if (theme.isDark) 0.16f else 0.56f), shape)
}

@Composable
internal fun glassModalForeground(default: Color): Color = default

@Composable
internal fun glassAwareScrimAlpha(defaultAlpha: Float): Float {
    if (LocalGlassTier.current == GlassTier.OFF) return defaultAlpha
    return when (LocalLiquidGlassStyle.current) {
        LiquidGlassStyle.CLEAR -> defaultAlpha * 0.36f
        LiquidGlassStyle.ACCENTED,
        LiquidGlassStyle.FROSTED -> defaultAlpha * 0.56f
    }
}

@Composable
internal fun rememberGlassTier(settings: AppSettings): GlassTier {
    if (!settings.liquidGlassEnabled || settings.style == SurfaceStyle.RETRO) return GlassTier.OFF
    val context = LocalContext.current.applicationContext
    val view = LocalView.current
    if (!view.isHardwareAccelerated || Build.VERSION.SDK_INT < 31) return GlassTier.TINT

    val lowRam = remember(context) { context.getSystemService(ActivityManager::class.java).isLowRamDevice }
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var batterySaver by remember(power) { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(context, power) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                batterySaver = power.isPowerSaveMode
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    return when {
        lowRam || batterySaver -> GlassTier.TINT
        Build.VERSION.SDK_INT >= 33 -> GlassTier.REFRACTION
        else -> GlassTier.BLUR
    }
}

@Composable
internal fun Modifier.liquidGlass(
    tint: Color,
    shape: Shape,
    existingBlur: Float = 0f,
    dense: Boolean = false,
    modal: Boolean = false,
    wallpaperOnly: Boolean = false,
    sampleBackdrop: Boolean = true,
    disabledTint: Color = tint,
    clearForeground: Color? = null,
    sheet: Boolean = false,
    strongAccent: Boolean = false,
    clearSourceMaxZ: Float? = null,
    backdropWindowId: Any? = null,
    pressed: Boolean = false,
    floatingLens: Boolean = modal,
    allowWallpaperOnlyPreset: Boolean = false,
    drawShadow: Boolean = true
): Modifier {
    val tier = LocalGlassTier.current
    if (tier == GlassTier.OFF) return background(disabledTint, shape)

    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val style = LocalLiquidGlassStyle.current
    val clear = style == LiquidGlassStyle.CLEAR
    val clearModal = modal && clear
    val accentedModal = modal && style == LiquidGlassStyle.ACCENTED
    val presetAllowed = modal || !wallpaperOnly || allowWallpaperOnlyPreset
    val frosted = style == LiquidGlassStyle.FROSTED && sampleBackdrop && presetAllowed
    val frostedModal = modal && frosted
    val replaceBackdrop = frostedModal || clearModal
    val useAccentFinish = strongAccent || accentedModal
    val liveWindowWallpaper = modal && theme.wallpaperRenderMode.usesSystemWallpaper
    val separateWindow = backdropWindowId != null
    val highContrast = Build.VERSION.SDK_INT >= 34 &&
        context.getSystemService(UiModeManager::class.java).contrast > 0.5f
    if ((clearModal || accentedModal) && sampleBackdrop) {
        val catalogSurface = catalogGlassSurface(
            shape,
            modal = true,
            backdropWindowId = backdropWindowId,
            wallpaperOnly = wallpaperOnly,
            drawShadow = drawShadow,
        )
        if (catalogSurface != null) return then(catalogSurface)
    }
    val foreground = clearForeground ?: when {
        modal -> theme.textPrimary
        else -> theme.textSecondary
    }
    val foregroundLuminance = foreground.luminance()
    // Dark themes can use a muted gray foreground while still needing a dark surface.
    // For an explicit foreground, 0.18 is where contrast against black overtakes white.
    val lightForeground = if (clearForeground == null) theme.isDark else foregroundLuminance >= 0.18f
    val material = when {
        !useAccentFinish && sampleBackdrop && clear && presetAllowed -> ClearGlass
        !useAccentFinish && frosted -> FrostedGlass
        else -> null
    }
    if (material != null) {
        return then(
            glassPresetSurface(
                material = if (clear && floatingLens) FloatingGlass else material,
                shape = if (modal && !separateWindow) material.modalShape(shape) else shape,
                tier = tier,
                dark = lightForeground,
                highContrast = highContrast,
                pressed = pressed,
                backdropWindowId = backdropWindowId,
                wallpaperOnly = wallpaperOnly,
                sourceMaxZ = clearSourceMaxZ.takeIf { clear },
                backdropColor = lerp(theme.bg, theme.wallpaperHeaderTint ?: theme.bg, 0.20f).copy(alpha = 1f),
                faceTint = theme.clearLiquidGlassFaceTint.takeIf { clear && !highContrast } ?: Color.Transparent,
                liveWindowBackdrop = (theme.wallpaperHeaderTint ?: disabledTint)
                    .takeIf { liveWindowWallpaper },
                drawShadow = drawShadow,
            )
        )
    }
    val neutralWash = if (lightForeground) Color.Black else Color.White
    val clearSheet = clear && sheet
    val refractiveSheet = clearSheet && tier == GlassTier.REFRACTION
    val opacity = when {
        frosted -> 0f
        accentedModal -> 0.14f
        strongAccent -> if (highContrast) 0.97f else 0.72f
        clearModal -> 0f
        refractiveSheet && highContrast -> 0.80f
        refractiveSheet -> if (lightForeground) 0.23f else 0.18f
        clearSheet -> if (highContrast) 0.93f else 0.74f
        clear && !sampleBackdrop -> 0.08f
        clear && highContrast -> 0.55f
        clear -> if (lightForeground) 0.12f else 0.10f
        highContrast -> 0.97f
        sheet -> 0.23f
        else -> 0.11f
    }
    val blurRadius = when {
        useAccentFinish -> 8f
        frostedModal -> 8f
        clearModal -> if (tier == GlassTier.REFRACTION) 1.25f else 8f
        refractiveSheet -> 1.25f
        clearSheet -> 14f
        clear -> if (tier == GlassTier.REFRACTION) 0.65f else 3f
        dense -> existingBlur.coerceIn(8f, 10f)
        else -> 8f
    }
    val optics = if (clearSheet && !refractiveSheet) {
        GlassOptics(blurRadius, edgeWidthDp = 0f, bendDp = 0f)
    } else if (clear) {
        GlassOptics(
            blurRadius,
            edgeWidthDp = if (clearModal) 10f else if (clearSheet) 20f else 16f,
            bendDp = 0f,
            clearLens = true,
            faceBlurDp = if (clearSheet) 11f else if (clearModal) 9f else 5f
        )
    } else {
        GlassOptics(blurRadius, edgeWidthDp = 12f, bendDp = 1.25f)
    }
    // A single path clip keeps the modal's padded sample, highlights and content within the same outline.
    val clipped = if (modal) {
        drawWithCache {
            val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
            onDrawWithContent { clipPath(path) { this@onDrawWithContent.drawContent() } }
        }
    } else {
        clip(shape)
    }
    val base = when {
        replaceBackdrop && separateWindow && liveWindowWallpaper ->
            (theme.wallpaperHeaderTint ?: disabledTint).copy(alpha = 1f)
        accentedModal -> theme.surfaceSolid
        modal || frosted -> Color.Transparent
        else -> theme.bg.copy(alpha = 1f)
    }
    // A floor or ceiling for the backdrop's relative luminance under the text.
    val target = if (highContrast) 7f else 4.5f
    val contrastRange = if (lightForeground) {
        Offset(0f, ((foregroundLuminance + 0.05f) / target - 0.05f).coerceIn(0f, 1f))
    } else {
        Offset((target * (foregroundLuminance + 0.05f) - 0.05f).coerceIn(0f, 1f), 1f)
    }
    val fallbackWash = neutralWash.copy(alpha = if (highContrast) 0.80f else 0.18f)
    val saturation = when {
        frosted -> 1.22f
        useAccentFinish || theme.isMonochrome || (!modal && !clear) -> 0f
        else -> 1f
    }
    val optical = when {
        accentedModal -> Modifier.background(base)
        sampleBackdrop && Build.VERSION.SDK_INT >= 31 && tier >= GlassTier.BLUR -> {
            Modifier.sampleGlassBackdrop(
                tier, optics, shape, wallpaperOnly && !replaceBackdrop && !(clear && clearSourceMaxZ != null),
                saturation = saturation,
                backdropWindowId = backdropWindowId,
                sourceMaxZ = clearSourceMaxZ.takeIf { clear },
                base = base,
                skipWallpaperSource = liveWindowWallpaper && !replaceBackdrop,
                contrastRange = contrastRange,
                fallbackWash = if (replaceBackdrop || modal || frosted || (clearSheet && !refractiveSheet)) {
                    Color.Transparent
                } else fallbackWash,
                missingBackdrop = if (replaceBackdrop) {
                    disabledTint.copy(alpha = 0.94f)
                } else Color.Transparent,
                replaceBackdrop = replaceBackdrop && !separateWindow,
                frostedWindowDensity = frostedModal && liveWindowWallpaper && !separateWindow,
                sampleAlpha = when {
                    frosted -> 1f
                    replaceBackdrop -> 1f
                    highContrast -> 1f
                    clearSheet || (clear && tier == GlassTier.REFRACTION) -> 1f
                    clear -> 0.76f
                    else -> 0.84f
                }
            )
        }
        sampleBackdrop && replaceBackdrop -> Modifier.background(disabledTint.copy(alpha = 0.94f))
        sampleBackdrop && clear && !clearSheet && !modal -> Modifier.background(fallbackWash)
        else -> Modifier
    }
    return clipped.then(optical).drawWithCache {
        val rim = if (frosted) {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.20f),
                0.55f to Color.White.copy(alpha = 0.06f),
                1f to Color.Black.copy(alpha = 0.16f)
            )
        } else if (clear && (!clearSheet || refractiveSheet)) {
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.92f),
                0.23f to Color.White.copy(alpha = 0.65f),
                0.58f to Color.White.copy(alpha = 0.17f),
                0.82f to Color.White.copy(alpha = 0.32f),
                1f to Color.White.copy(alpha = 0.70f),
                end = Offset(size.width * 0.54f, size.height)
            )
        } else {
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (lightForeground) 0.24f else 0.52f),
                0.55f to Color.White.copy(alpha = 0.08f),
                1f to (if (lightForeground) Color.White else Color.Black).copy(alpha = 0.13f)
            )
        }
        val stroke = Stroke(width = (if (clear) 1.25f else 1f).dp.toPx())
        val outline = shape.createOutline(size, layoutDirection, this)
        val modalRim = if (modal) Path().apply { addOutline(outline) } else null
        val surfaceTint = when {
            strongAccent -> tint
            accentedModal -> theme.accent
            style == LiquidGlassStyle.FROSTED -> neutralWash
            modal -> theme.surfaceSolid
            clear && !sampleBackdrop -> theme.textPrimary
            clear -> neutralWash
            highContrast -> lerp(neutralWash, theme.accent, 0.15f)
            else -> theme.accent
        }
        onDrawWithContent {
            if (opacity > 0f) drawRect(surfaceTint.copy(alpha = opacity))
            if (clear && !highContrast) drawRect(theme.clearLiquidGlassFaceTint)
            if (modalRim != null) {
                drawPath(modalRim, rim, style = stroke)
            } else {
                drawOutline(outline, rim, style = stroke)
            }
            drawContent()
        }
    }
}

private data class GlassMaterial(
    val opacity: Float,
    val darkOpacity: Float,
    val blurDp: Float,
    val tint: Color,
    val darkTint: Color,
    val borderOpacity: Float,
    val highlightOpacity: Float,
    val highlightDirection: Float,
    val shadowOpacity: Float,
    val cornerDp: Int,
    val saturation: Float,
    val refracts: Boolean,
) {
    fun modalShape(shape: Shape): Shape {
        if (shape !is RoundedCornerShape) return shape
        val zero = CornerSize(0.dp)
        val radius = CornerSize(cornerDp.dp)
        return shape.copy(
            topStart = if (shape.topStart == zero) zero else radius,
            topEnd = if (shape.topEnd == zero) zero else radius,
            bottomEnd = if (shape.bottomEnd == zero) zero else radius,
            bottomStart = if (shape.bottomStart == zero) zero else radius,
        )
    }
}

private val ClearGlass = GlassMaterial(
    opacity = 0.14f,
    darkOpacity = 0.14f,
    blurDp = 2f,
    tint = Color(0xFFEDF5FF),
    darkTint = Color(0xFF121826),
    borderOpacity = 0.42f,
    highlightOpacity = 0.20f,
    highlightDirection = 0.44f,
    shadowOpacity = 0.13f,
    cornerDp = 28,
    saturation = 2f,
    refracts = true,
)

private val FloatingGlass = ClearGlass.copy(
    opacity = 0.11f,
    darkOpacity = 0.19f,
    blurDp = 1.25f,
    borderOpacity = 0.19f,
    highlightOpacity = 0.09f,
    shadowOpacity = 0.035f,
    saturation = 1.08f,
)

private val FrostedGlass = GlassMaterial(
    opacity = 0.62f,
    darkOpacity = 0.68f,
    blurDp = 7.08f,
    tint = Color(0xFFF5F7FE),
    darkTint = Color(0xFF202737),
    borderOpacity = 0.28f,
    highlightOpacity = 0.12f,
    highlightDirection = 0.28f,
    shadowOpacity = 0.10f,
    cornerDp = 24,
    saturation = 2f,
    refracts = false,
)

@Composable
internal fun Modifier.anchoredMenuBlur(
    shape: Shape,
    fade: Modifier,
    useSoftwareWallpaperBackdrop: Boolean = false
): Modifier {
    val theme = LocalFlowTheme.current
    val surface = (theme.collectionColors?.modal ?: theme.surfaceSolid).copy(alpha = 1f)
    val frosted = theme.style == SurfaceStyle.FROSTED_BLUR
    val supportsBlur = frosted || theme.style == SurfaceStyle.BLUR || theme.style == SurfaceStyle.MICA
    val haze = LocalHazeState.current
    val canSample = Build.VERSION.SDK_INT >= 31 && LocalView.current.isHardwareAccelerated
    if (!supportsBlur || haze == null || (!canSample && !useSoftwareWallpaperBackdrop)) {
        val panel = Modifier.clip(shape).background(surface).border(0.75.dp, theme.border, shape)
        val opacity = LocalMenuOpacity.current
        val panelOpacity = LocalMenuPanelOpacity.current
        if (!theme.isDark || opacity == null || panelOpacity == null) return then(fade).then(panel)

        // Content opacity is absolute. Account for the panel layer so it is only applied once.
        return graphicsLayer { alpha = panelOpacity.value }
            .then(panel)
            .graphicsLayer {
                val panelAlpha = panelOpacity.value
                alpha = if (panelAlpha > 0f) (opacity.value / panelAlpha).coerceIn(0f, 1f) else 0f
            }
    }

    val wallpaperTint = theme.wallpaperDominantColor?.takeIf { theme.isWallpaperActive }
    val wash = wallpaperTint?.let { lerp(surface, it, 0.12f).copy(alpha = 1f) } ?: surface
    val showWallpaperThroughPanel = theme.wallpaperRenderMode.usesSystemWallpaper || useSoftwareWallpaperBackdrop
    // The window or the root wallpaper layer already draws the backdrop. Clip
    // the inbox content at the panel so the wallpaper shows through the tint.
    val region = if (showWallpaperThroughPanel) clearModalBackdropRegion(shape, haze) else Modifier
    val backdrop = if (showWallpaperThroughPanel) Modifier else {
        Modifier.background(wash).sampleGlassBackdrop(
            tier = GlassTier.BLUR,
            optics = GlassOptics(if (frosted) 60f else 38f, edgeWidthDp = 0f, bendDp = 0f),
            shape = shape,
            wallpaperOnly = theme.isWallpaperActive,
            saturation = 1f,
            backdropWindowId = null,
            sourceMaxZ = null,
            base = wash,
            skipWallpaperSource = false,
            contrastRange = Offset(0f, 1f),
            fallbackWash = Color.Transparent,
            missingBackdrop = Color.Transparent,
            replaceBackdrop = false,
            frostedWindowDensity = false,
            sampleAlpha = 1f
        )
    }
    return then(fade).then(region).clip(shape).then(backdrop)
        .background(wash.copy(alpha = if (frosted) 0.76f else 0.58f))
}

@Composable
private fun glassPresetSurface(
    material: GlassMaterial,
    shape: Shape,
    tier: GlassTier,
    dark: Boolean,
    highContrast: Boolean,
    pressed: Boolean,
    backdropWindowId: Any?,
    wallpaperOnly: Boolean,
    sourceMaxZ: Float?,
    backdropColor: Color,
    faceTint: Color,
    liveWindowBackdrop: Color?,
    drawShadow: Boolean,
): Modifier {
    val clear = material.refracts
    val curvedLens = material === FloatingGlass
    val tint = if (dark) material.darkTint else material.tint
    val opacity = when {
        highContrast -> 0.85f
        dark -> material.darkOpacity
        else -> material.opacity
    }
    val canSample = tier >= GlassTier.BLUR
    val backdrop = if (canSample && Build.VERSION.SDK_INT >= 31) {
        Modifier.sampleGlassBackdrop(
            tier = if (clear) tier else GlassTier.BLUR,
            optics = GlassOptics(
                blurDp = material.blurDp,
                edgeWidthDp = if (clear) 12f else 0f,
                bendDp = if (clear) 5f else 0f,
                clearLens = curvedLens,
                magnification = if (curvedLens) (if (pressed) 1.23f else 1.12f) else 1f,
                faceBlurDp = if (curvedLens) 2.5f else 5f,
                faceDiffusionDp = if (clear && !curvedLens) 8f else 0f,
            ),
            shape = shape,
            wallpaperOnly = wallpaperOnly,
            saturation = material.saturation,
            backdropWindowId = backdropWindowId,
            sourceMaxZ = sourceMaxZ,
            base = when {
                material === FloatingGlass -> Color.Transparent
                clear -> backdropColor
                backdropWindowId != null -> liveWindowBackdrop?.copy(alpha = 1f) ?: Color.Transparent
                else -> Color.Transparent
            },
            skipWallpaperSource = false,
            contrastRange = Offset(0f, 1f),
            fallbackWash = Color.Transparent,
            missingBackdrop = if (clear) tint else tint.copy(alpha = 0.55f),
            replaceBackdrop = !clear && backdropWindowId == null,
            frostedWindowDensity = false,
            sampleAlpha = 1f,
            reuseRefractionShader = clear,
        )
    } else Modifier

    val tintAlpha = when {
        canSample -> opacity
        clear -> 1f
        else -> 0.55f + opacity * 0.45f
    }
    return (if (drawShadow) Modifier.dropShadow(shape, Shadow(radius = 9.dp, color = Color.Black.copy(alpha = material.shadowOpacity))) else Modifier)
        .clip(shape)
        .then(backdrop)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val direction = Offset(size.width * material.highlightDirection, size.height)
            val reflection = Brush.linearGradient(
                0f to Color.White.copy(alpha = material.highlightOpacity),
                (if (clear) 0.48f else 0.82f) to Color.Transparent,
                1f to Color.White.copy(alpha = material.highlightOpacity * 0.28f),
                start = Offset.Zero,
                end = direction,
            )
            val rim = Brush.linearGradient(
                0f to Color.White.copy(alpha = material.borderOpacity),
                0.42f to Color.White.copy(alpha = material.borderOpacity * 0.12f),
                0.69f to if (material === FloatingGlass) Color.Transparent else Color.Black.copy(alpha = material.borderOpacity * 0.20f),
                1f to Color.White.copy(alpha = material.borderOpacity * 0.8f),
                start = Offset.Zero,
                end = direction,
            )
            // The clip exposes the inner half of the centered stroke.
            val stroke = Stroke(width = 2.dp.toPx())
            onDrawWithContent {
                drawRect(tint.copy(alpha = tintAlpha))
                if (canSample && faceTint.alpha > 0f) drawRect(faceTint)
                drawRect(reflection)
                if (pressed && clear) drawRect(Color.White.copy(alpha = 0.10f))
                drawOutline(outline, rim, style = stroke)
                drawContent()
            }
        }
}

private data class GlassOptics(
    val blurDp: Float,
    val edgeWidthDp: Float,
    val bendDp: Float,
    val clearLens: Boolean = false,
    val faceBlurDp: Float = 5f,
    val magnification: Float = 1f,
    val faceDiffusionDp: Float = 0f
)

private fun HazeState.glassSources(
    bounds: Rect,
    window: Any?,
    wallpaperOnly: Boolean,
    maxZ: Float?,
    skipWallpaperSource: Boolean
) =
    areas.filter { area ->
        area.windowId == window &&
            (!wallpaperOnly || area.key == WALLPAPER_BACKDROP) &&
            (!skipWallpaperSource || area.key != WALLPAPER_BACKDROP) &&
            (maxZ == null || area.zIndex <= maxZ) &&
            area.positionOnScreen.isSpecified &&
            area.size.width > 0f && area.size.height > 0f &&
            bounds.overlaps(Rect(area.positionOnScreen, area.size)) &&
            area.contentLayer?.isReleased == false
    }.sortedWith(compareBy({ it.zIndex }, { it.key != WALLPAPER_BACKDROP }))

/** Replays the app's existing backdrop display lists into Kyant's effect layer. */
@Composable
internal fun catalogGlassSurface(
    shape: Shape = Capsule(),
    modal: Boolean = false,
    backdropWindowId: Any? = null,
    scrollContainer: Boolean = false,
    wallpaperOnly: Boolean = false,
    drawShadow: Boolean = true,
): Modifier? {
    val tier = LocalGlassTier.current
    val style = LocalLiquidGlassStyle.current
    val accentedModal = modal && style == LiquidGlassStyle.ACCENTED
    val clearModal = modal && style == LiquidGlassStyle.CLEAR
    val sectionMaterial = scrollContainer || accentedModal
    val minimumTier = if (sectionMaterial && style != LiquidGlassStyle.CLEAR) GlassTier.BLUR else GlassTier.REFRACTION
    if (tier < minimumTier || (!sectionMaterial && style != LiquidGlassStyle.CLEAR)) return null
    val haze = LocalHazeState.current ?: return null
    val theme = LocalFlowTheme.current
    val clear = style == LiquidGlassStyle.CLEAR
    val clearSection = scrollContainer && clear
    if (clearSection && theme.wallpaperRenderMode.usesSystemWallpaper) {
        // The system wallpaper is composited outside the app's backdrop layer.
        return (if (drawShadow) Modifier.dropShadow(shape, Shadow(radius = 12.dp, color = Color.Black.copy(alpha = 0.04f))) else Modifier)
            .clearSettingsGlassFinish(shape, theme)
    }
    val window = backdropWindowId ?: LocalView.current.windowId
    val systemWallpaper = theme.wallpaperRenderMode.usesSystemWallpaper
    val inlineAccent = accentedModal && backdropWindowId == null && !wallpaperOnly
    val showLiveWallpaper = systemWallpaper && (clearModal || inlineAccent)
    val modalBacking = if (accentedModal && !showLiveWallpaper) {
        lerp(theme.bg, theme.wallpaperDominantColor ?: theme.bg, 0.18f).copy(alpha = 1f)
    } else Color.Transparent
    val sampleWallpaperOnly = wallpaperOnly || (sectionMaterial && !inlineAccent)
    val softenedContent = clearModal || inlineAccent
    val backdrop = remember(haze, window, sampleWallpaperOnly, modalBacking, softenedContent, showLiveWallpaper) {
        object : Backdrop {
            override val isCoordinatesDependent = true

            override fun DrawScope.drawBackdrop(
                density: Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (GraphicsLayerScope.() -> Unit)?,
            ) {
                val origin = coordinates?.takeIf { it.isAttached }?.positionOnScreen() ?: return
                if (!origin.isSpecified) return
                val padding = with(density) { 64.dp.toPx() }
                val bounds = Rect(origin, size).inflate(padding)
                if (modalBacking != Color.Transparent) {
                    drawRect(modalBacking, topLeft = Offset(-padding, -padding), size = bounds.size)
                }
                val areas = haze.glassSources(bounds, window, sampleWallpaperOnly, null, showLiveWallpaper)
                val canvas = drawContext.canvas
                for (area in areas) {
                    val layer = area.contentLayer ?: continue
                    val offset = area.positionOnScreen - origin
                    if (softenedContent && area.key != WALLPAPER_BACKDROP) {
                        // Let the wallpaper carry the panel's color. Screen
                        // content only contributes faint detail to the blur.
                        canvas.saveLayer(
                            Rect(Offset(-padding, -padding), bounds.size),
                            Paint().apply { alpha = 0.24f }
                        )
                        try {
                            translate(offset.x, offset.y) { drawLayer(layer) }
                        } finally {
                            canvas.restore()
                        }
                    } else {
                        translate(offset.x, offset.y) { drawLayer(layer) }
                    }
                }
            }
        }
    }
    val dark = theme.isDark
    val surface = if (dark) Color(0xFF121212) else Color(0xFFFAFAFA)
    val surfaceColor = when {
        sectionMaterial -> when (style) {
            LiquidGlassStyle.CLEAR -> Color.Transparent
            LiquidGlassStyle.ACCENTED -> theme.accent.copy(alpha = if (dark) 0.14f else 0.11f)
            LiquidGlassStyle.FROSTED -> surface.copy(alpha = if (dark) 0.22f else 0.18f)
        }
        modal -> Color.Transparent
        else -> surface.copy(alpha = 0.4f)
    }
    val effect = Modifier.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            if (clearSection) {
                blur(2.dp.toPx())
                lens(
                    refractionHeight = minOf(size.minDimension * 0.22f, 18.dp.toPx()),
                    refractionAmount = 27.dp.toPx(),
                    depthEffect = true,
                )
            } else if (sectionMaterial) {
                if (inlineAccent) blur((if (dark) 20.dp else 24.dp).toPx())
                vibrancy()
                if (style == LiquidGlassStyle.FROSTED) {
                    blur(4.dp.toPx())
                } else if (tier == GlassTier.REFRACTION) {
                    lens(16.dp.toPx(), 32.dp.toPx())
                }
            } else if (modal) {
                blur((if (dark) 24.dp else 32.dp).toPx())
                lens(24.dp.toPx(), 48.dp.toPx(), depthEffect = true)
            } else {
                vibrancy()
                blur(8.dp.toPx())
                lens(24.dp.toPx(), 24.dp.toPx())
            }
        },
        highlight = if (sectionMaterial) null else ({ if (modal) Highlight.Plain else Highlight.Default }),
        shadow = {
            when {
                !drawShadow -> BackdropShadow(radius = 12.dp, alpha = 0f)
                sectionMaterial -> BackdropShadow(radius = 12.dp, alpha = 0.4f)
                else -> BackdropShadow.Default
            }
        },
        onDrawSurface = {
            if (inlineAccent && showLiveWallpaper) {
                // The OS wallpaper is outside the app's sample. Let it through the accent
                // while keeping the labels readable over bright or dark colors.
                drawRect(theme.surfaceSolid.copy(alpha = if (dark) 0.54f else 0.46f))
            }
            if (surfaceColor.alpha > 0f) drawRect(surfaceColor)
            if (clear && !clearSection) drawRect(theme.clearLiquidGlassFaceTint)
        },
    )
    return when {
        clearSection -> effect.clearSettingsGlassFinish(shape, theme)
        // Cut out sharp screen content so only its softened sample is visible.
        (clearModal && !wallpaperOnly) || (inlineAccent && showLiveWallpaper) ->
            clearModalBackdropRegion(shape, haze).then(effect)
        else -> effect
    }
}

private fun Modifier.clearSettingsGlassFinish(shape: Shape, theme: FlowThemeTokens): Modifier =
    clip(shape).drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val rimStroke = Stroke(width = 2.dp.toPx())
        val faceTint = theme.clearLiquidGlassFaceTint
        val sheen = Brush.verticalGradient(
            0f to Color.White.copy(alpha = if (theme.isDark) 0.18f else 0.36f),
            0.55f to Color.Transparent,
            0.85f to Color.Transparent,
            1f to Color.Black.copy(alpha = if (theme.isDark) 0.12f else 0.05f)
        )
        val rim = Brush.linearGradient(
            0f to Color.White.copy(alpha = 0.96f),
            0.24f to Color.White.copy(alpha = 0.54f),
            0.52f to Color.White.copy(alpha = 0.19f),
            0.73f to Color.Black.copy(alpha = if (theme.isDark) 0.22f else 0.11f),
            1f to Color.White.copy(alpha = 0.76f),
            end = Offset(size.width * 0.8f, size.height)
        )
        onDrawWithContent {
            drawRect(faceTint)
            drawRect(sheen)
            drawContent()
            drawOutline(outline, rim, style = rimStroke)
        }
    }

@RequiresApi(31)
@Composable
private fun Modifier.sampleGlassBackdrop(
    tier: GlassTier,
    optics: GlassOptics,
    shape: Shape,
    wallpaperOnly: Boolean,
    saturation: Float,
    backdropWindowId: Any?,
    sourceMaxZ: Float?,
    base: Color,
    skipWallpaperSource: Boolean,
    contrastRange: Offset,
    fallbackWash: Color,
    missingBackdrop: Color,
    replaceBackdrop: Boolean,
    frostedWindowDensity: Boolean,
    sampleAlpha: Float,
    reuseRefractionShader: Boolean = false
): Modifier {
    val haze = LocalHazeState.current ?: return background(
        if (missingBackdrop != Color.Transparent) missingBackdrop else fallbackWash
    )
    val view = LocalView.current
    val layer = rememberGraphicsLayer()
    val reusableShader = if (reuseRefractionShader && tier == GlassTier.REFRACTION && Build.VERSION.SDK_INT >= 33) {
        remember { runCatching { compileGlassShader() }.getOrNull() }
    } else null
    var origin by remember { mutableStateOf(Offset.Unspecified) }
    return onGloballyPositioned { origin = it.positionOnScreen() }
        .drawWithCache {
            val diffusion = optics.faceDiffusionDp.dp.toPx()
            val radius = maxOf(optics.blurDp.dp.toPx(), diffusion * 0.75f)
            val bevel = if (optics.clearLens) {
                minOf(size.minDimension * 0.22f, optics.edgeWidthDp.dp.toPx())
            } else optics.edgeWidthDp.dp.toPx()
            // A paraxial lens with index 1.24 and effective depth eight times the bevel.
            // Cap the sampled distance on small pills so opposite rims never overlap.
            val bend = if (optics.clearLens) minOf(bevel * 8f * 0.24f, size.minDimension * 0.42f) else optics.bendDp.dp.toPx()
            // Include the displaced face samples in the recording so they can pull color across the rim.
            val padding = ceil(radius * 1.25f + bend + diffusion * 2f).toInt()
            val paddingPx = padding.toFloat()
            val regionWidth = size.width + paddingPx * 2
            val regionHeight = size.height + paddingPx * 2
            // Broad glass is already optically soft. Record it at half resolution to bound GPU work.
            val sampleScale = if (regionWidth * regionHeight > 480.dp.toPx() * 240.dp.toPx()) 0.5f else 1f
            val regionSize = IntSize(
                ceil(regionWidth * sampleScale).roundToInt().coerceAtLeast(1),
                ceil(regionHeight * sampleScale).roundToInt().coerceAtLeast(1)
            )
            val sampledRadius = radius * sampleScale
            val effect = RenderEffect.createBlurEffect(sampledRadius, sampledRadius, Shader.TileMode.CLAMP)
            val shaderEffect = if (tier == GlassTier.REFRACTION && Build.VERSION.SDK_INT >= 33) {
                val outline = shape.createOutline(size, layoutDirection, this)
                val radii = when (outline) {
                    is Outline.Rectangle -> FloatArray(4)
                    is Outline.Rounded -> with(outline.roundRect) {
                        floatArrayOf(topLeftCornerRadius.x, topRightCornerRadius.x,
                            bottomRightCornerRadius.x, bottomLeftCornerRadius.x)
                    }
                    is Outline.Generic -> FloatArray(4) { optics.edgeWidthDp.dp.toPx() * 1.6f }
                }
                try {
                    createGlassEffect(
                        effect,
                        size.width * sampleScale,
                        size.height * sampleScale,
                        paddingPx * sampleScale,
                        bevel * sampleScale,
                        bend * sampleScale,
                        radii,
                        sampleScale,
                        contrastRange,
                        saturation,
                        frostedWindowDensity,
                        optics.clearLens,
                        optics.magnification,
                        optics.faceBlurDp.dp.toPx() * sampleScale,
                        diffusion * sampleScale,
                        reusableShader
                    )
                } catch (error: IllegalArgumentException) {
                    Log.w("LiquidGlass", "Refraction shader unavailable. Using backdrop blur.", error)
                    null
                }
            } else {
                null
            }
            val backdropEffect = shaderEffect ?: if (diffusion > 0f) {
                val fallbackRadius = (diffusion * 1.35f) * sampleScale
                RenderEffect.createBlurEffect(fallbackRadius, fallbackRadius, Shader.TileMode.CLAMP)
            } else effect
            layer.renderEffect = backdropEffect.asComposeRenderEffect()
            // Replace the sharp pixels with the blurred sample, including where a transparent
            // activity lets the system wallpaper show through.
            layer.blendMode = if (replaceBackdrop) ComposeBlendMode.Src else ComposeBlendMode.SrcOver
            // Blend the diffused sample over the live scene so broad shapes stay visible.
            layer.alpha = sampleAlpha
            layer.colorFilter = if (shaderEffect == null && frostedWindowDensity) {
                val densityMatrix = ColorMatrix().apply { setToSaturation(saturation) }
                densityMatrix *= ColorMatrix().apply { setToScale(1f, 1f, 1f, 1.3f) }
                ColorFilter.colorMatrix(densityMatrix)
            } else if (saturation != 1f && (shaderEffect == null || saturation == 0f)) {
                ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(saturation) })
            } else null
            onDrawWithContent {
                var sampledBackdrop = false
                val position = origin
                if (position.isSpecified && size.minDimension > 0f) {
                    val regionOrigin = position - Offset(paddingPx, paddingPx)
                    val bounds = Rect(
                        regionOrigin.x,
                        regionOrigin.y,
                        regionOrigin.x + regionWidth,
                        regionOrigin.y + regionHeight,
                    )
                    val areas = haze.glassSources(
                        bounds,
                        backdropWindowId ?: view.windowId,
                        wallpaperOnly,
                        sourceMaxZ,
                        skipWallpaperSource,
                    )
                    if (areas.isNotEmpty()) {
                        layer.record(size = regionSize) {
                            // For overlays, gaps reveal the composited scene, including OS wallpaper.
                            if (base != Color.Transparent) drawRect(base)
                            scale(sampleScale, sampleScale, pivot = Offset.Zero) {
                                for (area in areas) {
                                    val offset = area.positionOnScreen - regionOrigin
                                    val source = area.contentLayer ?: continue
                                    translate(offset.x, offset.y) { drawLayer(source) }
                                }
                            }
                        }
                        translate(-paddingPx, -paddingPx) {
                            scale(1f / sampleScale, 1f / sampleScale, pivot = Offset.Zero) {
                                drawLayer(layer)
                            }
                        }
                        sampledBackdrop = true
                    }
                }
                if (!sampledBackdrop || shaderEffect == null) {
                    drawRect(fallbackWash)
                }
                if (!sampledBackdrop && missingBackdrop != Color.Transparent) {
                    drawRect(missingBackdrop)
                }
                drawContent()
            }
        }
}

@RequiresApi(33)
private fun createGlassEffect(
    blur: RenderEffect,
    width: Float,
    height: Float,
    padding: Float,
    edgeWidth: Float,
    strength: Float,
    radii: FloatArray,
    sampleScale: Float,
    contrastRange: Offset,
    saturation: Float,
    frostedWindowDensity: Boolean,
    clearLens: Boolean,
    magnification: Float,
    faceBlurRadius: Float,
    faceDiffusion: Float,
    reusableShader: RuntimeShader?
): RenderEffect {
    val shader = reusableShader ?: compileGlassShader()
    shader.setFloatUniform("center", width / 2f + padding, height / 2f + padding)
    shader.setFloatUniform("halfSize", width / 2f, height / 2f)
    shader.setFloatUniform("cornerRadii", radii[0] * sampleScale, radii[1] * sampleScale,
        radii[2] * sampleScale, radii[3] * sampleScale)
    shader.setFloatUniform("edgeWidth", edgeWidth)
    shader.setFloatUniform("strength", strength)
    shader.setFloatUniform("frostedWindowDensity", if (frostedWindowDensity) 0.75f else 0f)
    shader.setFloatUniform("clearLens", if (clearLens) 1f else 0f)
    shader.setFloatUniform("contrastRange", contrastRange.x, contrastRange.y)
    shader.setFloatUniform("saturation", maxOf(1f, saturation))
    shader.setFloatUniform("faceDiffusion", faceDiffusion)
    shader.setFloatUniform("magnification", magnification)
    val rim = RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "backdrop"), blur)
    if (!clearLens || magnification > 1f) return rim

    // Each runtime effect captures its uniforms at creation. Use the same contrast correction on
    // a gently diffused, unwarped face so rows behind a label lose their letter shapes.
    shader.setFloatUniform("strength", 0f)
    val face = RenderEffect.createChainEffect(
        RenderEffect.createRuntimeShaderEffect(shader, "backdrop"),
        RenderEffect.createBlurEffect(faceBlurRadius, faceBlurRadius, Shader.TileMode.CLAMP)
    )
    return RenderEffect.createBlendModeEffect(face, rim, BlendMode.SRC_OVER)
}

@RequiresApi(33)
private fun compileGlassShader(): RuntimeShader = RuntimeShader(
        """
        uniform shader backdrop;
        uniform float2 center;
        uniform float2 halfSize;
        uniform float4 cornerRadii;
        uniform float edgeWidth;
        uniform float strength;
        uniform float frostedWindowDensity;
        uniform float clearLens;
        uniform float2 contrastRange;
        uniform float saturation;
        uniform float faceDiffusion;
        uniform float magnification;

        half4 main(float2 pixel) {
            float2 source = pixel;
            float2 fringe = float2(0.0);
            float contrastWeight = 1.0;
            float coverage = 1.0;
            float reflection = 0.0;
            if (strength > 0.0) {
                float2 local = pixel - center;
                float corner = local.y < 0.0
                    ? (local.x < 0.0 ? cornerRadii.x : cornerRadii.y)
                    : (local.x < 0.0 ? cornerRadii.w : cornerRadii.z);
                corner = min(corner, min(halfSize.x, halfSize.y));
                float2 rounded = abs(local) - halfSize + corner;
                float2 outside = max(rounded, 0.0);
                float distanceToRim = corner - length(outside) - min(max(rounded.x, rounded.y), 0.0);
                float2 axis = rounded.x > rounded.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
                float2 normal = sign(local) * (length(outside) > 0.001 ? normalize(outside) : axis);
                // The rounded bevel's lateral normal decreases linearly toward its flat face.
                // Squaring it below folds a compressed strip of the interior back into the rim.
                float bend = clearLens > 0.5
                    ? clamp(1.0 - distanceToRim / edgeWidth, 0.0, 1.0)
                    : 1.0 - smoothstep(0.0, edgeWidth, max(distanceToRim, 0.0));
                source -= normal * (strength * bend * bend);
                // Keep detail in the bevel. Flattening its luminance erases the folded image.
                if (clearLens > 0.5) {
                    fringe = normal * min(edgeWidth * 0.034, 1.25) * bend * bend;
                    contrastWeight = smoothstep(0.20, 1.0, distanceToRim / edgeWidth);
                    coverage = 1.0 - smoothstep(0.18, 0.78, distanceToRim / edgeWidth);
                    if (magnification > 1.0) {
                        // One continuous optical surface: magnify the face and pull the
                        // surrounding scene through the curved lip at grazing incidence.
                        source = center + local / magnification + normal * strength * bend * bend;
                        float incident = dot(normal, float2(-0.57, -0.82));
                        reflection = 0.20 * max(incident, 0.0) * bend * bend;
                        coverage = 1.0;
                    }
                }
            }
            half4 color;
            if (faceDiffusion > 0.0) {
                float2 uv = (pixel - center) / max(halfSize, float2(1.0));
                // Bend the whole face, then spread the prefiltered sample in two directions
                // to break up lettering while retaining the location of larger color regions.
                source += 0.75 * faceDiffusion * float2(
                    sin(3.6 * uv.y + uv.x),
                    cos(3.1 * uv.x - 1.2 * uv.y)
                );
                float2 a = float2(0.85, 0.50) * faceDiffusion;
                float2 b = float2(-0.50, 0.85) * faceDiffusion;
                color = backdrop.eval(source) * 0.28
                    + (backdrop.eval(source - a) + backdrop.eval(source + a)) * 0.18
                    + (backdrop.eval(source - b) + backdrop.eval(source + b)) * 0.18;
            } else {
                color = backdrop.eval(source);
                if (clearLens > 0.5 && strength > 0.0) {
                    color.r = min(color.a, backdrop.eval(source + fringe).r);
                    color.b = min(color.a, backdrop.eval(source - fringe).b);
                }
            }
            if (color.a <= 0.0) return color;
            float3 linearColor = toLinearSrgb(color.rgb / color.a);
            float luma = dot(linearColor, float3(0.2126, 0.7152, 0.0722));
            linearColor = clamp(mix(float3(luma), linearColor, saturation), 0.0, 1.0);
            float3 original = linearColor;
            luma = dot(linearColor, float3(0.2126, 0.7152, 0.0722));
            // Preserve the original sample wherever it already supports the foreground.
            if (luma < contrastRange.x) {
                if (saturation > 1.0 && luma > 0.0) {
                    // Raise exposure before compressing gamut to fit the required luminance.
                    float peak = max(max(linearColor.r, linearColor.g), linearColor.b);
                    float gain = min(contrastRange.x / luma, 1.0 / peak);
                    linearColor *= gain;
                    luma *= gain;
                }
                linearColor = mix(linearColor, float3(1.0), (contrastRange.x - luma) / max(1.0 - luma, 0.0001));
            } else if (luma > contrastRange.y) {
                linearColor *= contrastRange.y / max(luma, 0.0001);
            }
            // Give the replacement sample the density of the frosted button over the
            // system wallpaper. Increase coverage without substituting a tint color.
            float alpha = color.a + frostedWindowDensity * color.a * (1.0 - color.a);
            float3 lit = mix(original, linearColor, contrastWeight);
            lit = mix(lit, float3(1.0), reflection);
            return half4(fromLinearSrgb(lit) * alpha, alpha) * coverage;
        }
        """.trimIndent()
    )
