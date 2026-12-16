package com.flowmessage.ui.components

import android.app.ActivityManager
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalHazeState
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.WALLPAPER_BACKDROP
import com.flowmessage.ui.theme.resolveHeaderBlurSpec
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

internal const val CHAT_TIMELINE_BACKDROP = "chat-timeline"
internal const val HOME_TIMELINE_BACKDROP = "home-timeline"
internal val HomeHeaderGlassFadeHeight = 28.dp
internal val ChatHeaderRowHeight = 48.dp
internal val ChatHeaderTopPadding = 10.dp
internal val ChatHeaderBottomPadding = 26.dp
internal val ChatHeaderContentHeight = ChatHeaderTopPadding + ChatHeaderRowHeight + ChatHeaderBottomPadding
internal val ChatHeaderContentOverlap = 18.dp
internal val ChatHeaderEdgeFadeHeight = 10.dp

internal fun homeHeaderGlassStrength(progress: Float): Float =
    progress * progress * (3f - 2f * progress)

internal fun SurfaceStyle.usesAdaptiveGlassHeader(): Boolean =
    // Appearance stores its Blur option as MICA. BLUR is retained for existing settings.
    this == SurfaceStyle.MICA || this == SurfaceStyle.BLUR || this == SurfaceStyle.FROSTED_BLUR

private fun headerFade(color: Color, endY: Float = Float.POSITIVE_INFINITY) = Brush.verticalGradient(
    0f to color,
    0.45f to color,
    0.66f to color.copy(alpha = color.alpha * 0.88f),
    0.80f to color.copy(alpha = color.alpha * 0.54f),
    0.92f to color.copy(alpha = color.alpha * 0.14f),
    1f to color.copy(alpha = 0f),
    endY = endY
)

/**
 * Apply before hazeSource so Haze captures the full timeline while its sharp on-screen copy
 * fades out under translucent glass over the system wallpaper window.
 */
@Composable
internal fun Modifier.fadeTimelineUnderAdaptiveGlass(height: Dp, strength: () -> Float = { 1f }): Modifier {
    if (!LocalFlowTheme.current.wallpaperRenderMode.usesSystemWallpaper) return this

    return graphicsLayer {
        compositingStrategy = if (strength() > 0.005f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
    }
        .drawWithCache {
            val fadeHeight = height.toPx()
            val mask = headerFade(Color.Black, endY = fadeHeight)
            onDrawWithContent {
                drawContent()
                val alpha = strength()
                if (alpha > 0.005f) {
                    drawRect(
                        brush = mask,
                        size = size.copy(height = fadeHeight.coerceAtMost(size.height)),
                        alpha = alpha,
                        blendMode = BlendMode.DstOut
                    )
                }
            }
        }
}

@OptIn(ExperimentalHazeApi::class)
@Composable
internal fun AdaptiveGlassHeader(
    timelineSource: Any,
    modifier: Modifier = Modifier,
    intensity: Float = 1f
) {
    val strength = intensity.coerceIn(0f, 1f)
    if (strength <= 0.005f) return

    val theme = LocalFlowTheme.current
    if (!theme.style.usesAdaptiveGlassHeader()) {
        HeaderGradientBackdrop(
            modifier = modifier,
            intensity = strength,
            fadeStartFraction = 0.78f,
            useAppBackground = true
        )
        return
    }

    val hazeState = LocalHazeState.current
    val view = LocalView.current
    val lowRam = remember(view) {
        view.context.getSystemService(ActivityManager::class.java).isLowRamDevice
    }
    val frosted = theme.style == SurfaceStyle.FROSTED_BLUR
    val wallpaperBehindWindow = theme.isWallpaperActive &&
        theme.wallpaperRenderMode.usesSystemWallpaper
    val wallpaperColor = if (theme.isWallpaperActive) {
        theme.adaptiveHeaderTint ?: theme.wallpaperHeaderTint
    } else null
    val appBackground = theme.bg.copy(alpha = 1f)
    val targetSurface = remember(wallpaperColor, theme.isDark, theme.surfaceSolid, frosted) {
        wallpaperColor?.let { adaptiveSurface(it, theme.isDark, frosted) } ?: theme.surfaceSolid
    }
    val surface = animateColorAsState(
        targetValue = targetSurface,
        animationSpec = LocalMotionConfig.current.defaultEffects(),
        label = "headerGlassTint"
    )
    val themeSpec = remember(theme, wallpaperBehindWindow) {
        resolveHeaderBlurSpec(
            style = theme.style,
            mode = theme.mode,
            isDark = theme.isDark,
            isWallpaperActive = theme.isWallpaperActive,
            wallpaperLuminance = theme.wallpaperLuminance,
            surfaceSolid = theme.surfaceSolid,
            bg = theme.bg,
            isWindowCrossBlur = wallpaperBehindWindow
        )
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        !view.isHardwareAccelerated || lowRam || hazeState?.blurEnabled != true
    ) {
        Box(modifier.drawWithCache {
            val fallback = if (wallpaperColor != null) {
                surface.value.copy(alpha = if (frosted) 0.94f else 0.88f)
            } else {
                themeSpec.fallbackTopColor
            }
            val gradient = headerFade(fallback)
            onDrawBehind { drawRect(gradient, alpha = strength) }
        })
        return
    }

    val radius = if (frosted) 36.dp else 22.dp
    val tintAlpha = when {
        wallpaperColor == null -> themeSpec.tintColor.alpha
        frosted -> if (theme.isDark) 0.72f else 0.66f
        else -> if (theme.isDark) 0.58f else 0.50f
    } * if (wallpaperBehindWindow) 0.72f else 1f
    // The window compositor draws this wallpaper behind the app, outside the Haze source.
    val backing = if (wallpaperBehindWindow) {
        themeSpec.backingColor
    } else {
        appBackground
    }
    val style = remember(backing, radius) {
        HazeStyle(
            backgroundColor = backing,
            tint = null,
            blurRadius = radius,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color.Transparent)
        )
    }
    val progressiveBlur = remember {
        HazeProgressive.verticalGradient(
            easing = LinearEasing,
            startIntensity = 1f,
            endIntensity = 0.15f,
            preferPerformance = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        )
    }
    Box(
        modifier
            // Mask the blurred backdrop and tint together, independently of the Haze radius.
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = strength
            }
            .drawWithCache {
                val mask = headerFade(Color.Black)
                onDrawWithContent {
                    drawContent()
                    val tint = if (theme.isWallpaperActive) surface.value else appBackground
                    drawRect(tint.copy(alpha = tintAlpha))
                    drawRect(mask, blendMode = BlendMode.DstIn)
                }
            }
            .hazeEffect(state = hazeState, style = style) {
                progressive = progressiveBlur
                inputScale = HazeInputScale.Auto
                clipToAreasBounds = if (wallpaperBehindWindow) false else null
                // Keep the moving rows in the blur without sampling the ambient backdrop when wallpaper is off.
                canDrawArea = {
                    it.key == timelineSource || (theme.isWallpaperActive && it.key == WALLPAPER_BACKDROP)
                }
            }
    )
}

private fun adaptiveSurface(sample: Color, isDark: Boolean, frosted: Boolean): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(sample.toArgb(), hsl)
    if (frosted) {
        hsl[1] = (hsl[1] * 0.85f).coerceAtMost(0.64f)
        hsl[2] = if (isDark) hsl[2].coerceIn(0.22f, 0.30f) else hsl[2].coerceIn(0.69f, 0.80f)
    } else {
        hsl[1] = (hsl[1] * 1.55f).coerceAtMost(1f)
        hsl[2] = if (isDark) hsl[2].coerceIn(0.18f, 0.32f) else hsl[2].coerceIn(0.60f, 0.73f)
    }
    return Color(ColorUtils.HSLToColor(hsl))
}
