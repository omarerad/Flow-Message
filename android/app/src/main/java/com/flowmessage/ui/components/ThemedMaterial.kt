package com.flowmessage.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.LocalLiquidGlassStyle
import com.flowmessage.ui.theme.liquidGlass
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.opaqueHeaderBackground
import com.flowmessage.ui.theme.glassAwareScrimAlpha
import com.flowmessage.ui.theme.LocalHazeState
import com.flowmessage.ui.theme.ModalMotion
import com.flowmessage.ui.theme.OverlayScrim
import com.flowmessage.ui.theme.OverlaySurface
import com.flowmessage.ui.theme.resolveGlassBlurRadius
import com.flowmessage.ui.theme.resolveGlassFallbackAlpha
import com.flowmessage.ui.theme.resolveGlassTintAlpha
import com.flowmessage.ui.theme.resolveHeaderBlurSpec
import com.flowmessage.ui.theme.frostedBackdropGlass
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import com.flowmessage.ui.theme.WALLPAPER_BACKDROP

enum class MaterialVariant {
    SURFACE,
    ACCENT,
    MODAL
}

@Composable
fun ThemedMaterial(
    modifier: Modifier = Modifier,
    variant: MaterialVariant = MaterialVariant.SURFACE,
    shape: Shape = RoundedCornerShape(16.dp),
    overrideStyle: SurfaceStyle? = null,
    borderWidth: Dp? = null,
    allowLiquidGlass: Boolean = variant == MaterialVariant.MODAL,
    glassModal: Boolean = variant == MaterialVariant.MODAL,
    glassBackdropWallpaperOnly: Boolean = false,
    glassSheet: Boolean = false,
    glassPressed: Boolean = false,
    drawShadow: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val theme = LocalFlowTheme.current
    val hazeState = LocalHazeState.current
    val collectionModal = variant == MaterialVariant.MODAL && theme.collectionColors != null
    val currentStyle = if (collectionModal) SurfaceStyle.SOLID else overrideStyle ?: theme.style
    val isDark = theme.isDark
    val useLiquidGlass = !collectionModal && allowLiquidGlass && LocalGlassTier.current != GlassTier.OFF &&
        currentStyle != SurfaceStyle.RETRO
    val isBlurStyle = when (currentStyle) {
        SurfaceStyle.MICA, SurfaceStyle.BLUR, SurfaceStyle.FROSTED_BLUR -> true
        else -> false
    }
    val useModalMaterial = variant == MaterialVariant.MODAL ||
        (glassModal && isBlurStyle && !useLiquidGlass)

    val spec = remember(theme, currentStyle, variant, useModalMaterial) {
        val tintAlpha = resolveGlassTintAlpha(currentStyle, isDark, theme.isWallpaperActive)
        val blurRadius = resolveGlassBlurRadius(currentStyle, theme.isWallpaperActive)
        val fallbackAlpha = resolveGlassFallbackAlpha(currentStyle)

        if (variant == MaterialVariant.ACCENT) {
            when (currentStyle) {
                SurfaceStyle.MICA, SurfaceStyle.BLUR -> MaterialSpec(
                    blurRadius = blurRadius,
                    overlayColor = theme.accent.copy(alpha = tintAlpha),
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    solidBg = theme.accent.copy(alpha = fallbackAlpha),
                    noiseFactor = 0.015f,
                    elevation = 6.dp
                )
                SurfaceStyle.FROSTED_BLUR -> MaterialSpec(
                    blurRadius = blurRadius,
                    overlayColor = theme.accent.copy(alpha = tintAlpha),
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    solidBg = theme.accent.copy(alpha = fallbackAlpha),
                    noiseFactor = 0.055f,
                    elevation = 8.dp
                )
                SurfaceStyle.MONOCHROME -> MaterialSpec(
                    blurRadius = 0.dp,
                    overlayColor = theme.accent,
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    solidBg = theme.accent,
                    noiseFactor = 0f,
                    elevation = 6.dp
                )
                SurfaceStyle.SOLID -> MaterialSpec(
                    blurRadius = 0.dp,
                    overlayColor = Color.Transparent,
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    solidBg = theme.accent,
                    noiseFactor = 0f,
                    elevation = 6.dp
                )
                SurfaceStyle.RETRO -> MaterialSpec(
                    blurRadius = 0.dp,
                    overlayColor = Color.Transparent,
                    borderColor = theme.border,
                    borderWidth = 1.dp,
                    solidBg = theme.accent,
                    noiseFactor = 0f,
                    elevation = 2.dp
                )
            }
        } else if (useModalMaterial) {
            when (currentStyle) {
                SurfaceStyle.MICA, SurfaceStyle.BLUR -> MaterialSpec(
                    blurRadius = if (theme.isWallpaperActive) 38.dp else 30.dp,
                    overlayColor = theme.surfaceSolid.copy(alpha = if (isDark) 0.72f else 0.76f),
                    borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                    borderWidth = 0.75.dp,
                    solidBg = theme.surfaceSolid.copy(alpha = 0.94f),
                    noiseFactor = 0.015f,
                    elevation = 12.dp
                )
                SurfaceStyle.FROSTED_BLUR -> MaterialSpec(
                    blurRadius = if (theme.isWallpaperActive) 60.dp else 48.dp,
                    overlayColor = theme.surfaceSolid.copy(alpha = if (isDark) 0.80f else 0.84f),
                    borderColor = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.09f),
                    borderWidth = 0.75.dp,
                    solidBg = theme.surfaceSolid.copy(alpha = 0.96f),
                    noiseFactor = 0.055f,
                    elevation = 12.dp
                )
                SurfaceStyle.MONOCHROME -> MaterialSpec(
                    blurRadius = if (theme.isWallpaperActive) 28.dp else 0.dp,
                    overlayColor = (if (isDark) Color(0xFF141416) else Color.White).copy(alpha = 0.78f),
                    borderColor = theme.border,
                    borderWidth = 0.75.dp,
                    solidBg = if (isDark) Color(0xFF141416) else Color.White,
                    noiseFactor = 0.03f,
                    elevation = 10.dp
                )
                SurfaceStyle.SOLID -> MaterialSpec(
                    blurRadius = 0.dp,
                    overlayColor = Color.Transparent,
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    solidBg = theme.collectionColors?.modal ?: theme.surfaceSolid,
                    noiseFactor = 0f,
                    elevation = 12.dp
                )
                SurfaceStyle.RETRO -> MaterialSpec(
                    blurRadius = 0.dp,
                    overlayColor = Color.Transparent,
                    borderColor = theme.border,
                    borderWidth = 1.dp,
                    solidBg = theme.surfaceSolid,
                    noiseFactor = 0f,
                    elevation = 6.dp
                )
            }
        } else {
            when (currentStyle) {
                SurfaceStyle.MICA, SurfaceStyle.BLUR -> MaterialSpec(
                    blurRadius = blurRadius,
                    overlayColor = theme.surfaceSolid.copy(alpha = tintAlpha),
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    solidBg = theme.surfaceSolid.copy(alpha = fallbackAlpha),
                    noiseFactor = 0.015f,
                    elevation = 0.dp
                )
                SurfaceStyle.FROSTED_BLUR -> MaterialSpec(
                    blurRadius = blurRadius,
                    overlayColor = theme.surfaceSolid.copy(alpha = tintAlpha),
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    solidBg = theme.surfaceSolid.copy(alpha = fallbackAlpha),
                    noiseFactor = 0.055f,
                    elevation = 0.dp
                )
                SurfaceStyle.MONOCHROME -> MaterialSpec(
                    blurRadius = blurRadius,
                    overlayColor = if (isDark) Color(0xFF141416).copy(alpha = tintAlpha) else Color.White.copy(alpha = tintAlpha),
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    solidBg = if (isDark) Color(0xFF141416) else Color.White,
                    noiseFactor = 0.03f,
                    elevation = 0.dp
                )
                SurfaceStyle.SOLID -> MaterialSpec(
                    blurRadius = 0.dp,
                    overlayColor = Color.Transparent,
                    borderColor = Color.Transparent,
                    borderWidth = 0.dp,
                    solidBg = theme.surfaceSolid,
                    noiseFactor = 0f,
                    elevation = 0.dp
                )
                SurfaceStyle.RETRO -> MaterialSpec(
                    blurRadius = 0.dp,
                    overlayColor = Color.Transparent,
                    borderColor = theme.border,
                    borderWidth = 1.dp,
                    solidBg = theme.surface,
                    noiseFactor = 0f,
                    elevation = 0.dp
                )
            }
        }
    }

    val isBlurEnabled = currentStyle != SurfaceStyle.SOLID &&
        currentStyle != SurfaceStyle.RETRO &&
        spec.blurRadius > 0.dp &&
        hazeState != null &&
        hazeState.blurEnabled
    val resolvedBorderWidth = borderWidth ?: spec.borderWidth
    val frostedMaterial = if (useModalMaterial && currentStyle == SurfaceStyle.FROSTED_BLUR && !useLiquidGlass) {
        frostedBackdropGlass(shape, wallpaperOnly = glassBackdropWallpaperOnly, drawShadow = drawShadow)
    } else {
        null
    }
    val glassTint = if (variant == MaterialVariant.ACCENT) theme.accent else theme.surfaceSolid
    val glassModifier = if (useLiquidGlass) {
        val accentControl = variant == MaterialVariant.ACCENT
        val strongAccent = accentControl && LocalLiquidGlassStyle.current == LiquidGlassStyle.ACCENTED
        Modifier.liquidGlass(
            tint = glassTint,
            shape = shape,
            existingBlur = spec.blurRadius.value,
            dense = variant != MaterialVariant.ACCENT,
            modal = glassModal,
            sheet = glassSheet,
            wallpaperOnly = glassBackdropWallpaperOnly,
            allowWallpaperOnlyPreset = glassBackdropWallpaperOnly && !glassModal,
            strongAccent = strongAccent,
            pressed = glassPressed,
            drawShadow = drawShadow,
            floatingLens = glassModal || accentControl,
            clearForeground = when {
                strongAccent -> theme.accentText
                accentControl -> theme.textPrimary
                else -> null
            }
        )
    } else {
        Modifier
    }

    val baseModifier = modifier
        .then(
            if (drawShadow && !useLiquidGlass && frostedMaterial == null && spec.elevation > 0.dp) {
                Modifier.shadow(elevation = spec.elevation, shape = shape, clip = false)
            } else {
                Modifier
            }
        )
        .then(
            if (frostedMaterial != null || useLiquidGlass) {
                Modifier
            } else {
                Modifier.graphicsLayer {
                    this.shape = shape
                    clip = true
                }
            }
        )
        .then(
            if (frostedMaterial != null) {
                frostedMaterial
            } else if (useLiquidGlass) {
                glassModifier
            } else if (isBlurEnabled) {
                val backingBg = when {
                    variant == MaterialVariant.ACCENT -> theme.accent
                    currentStyle == SurfaceStyle.MONOCHROME -> {
                        val mono = if (isDark) Color(0xFF141416) else Color.White
                        if (theme.isWallpaperActive) mono.copy(alpha = 0.25f) else mono
                    }
                    else -> {
                        if (useModalMaterial) {
                            theme.surfaceSolid.copy(alpha = 0.18f)
                        } else if (theme.isWallpaperActive) {
                            theme.bg.copy(alpha = 0.25f)
                        } else {
                            theme.bg.copy(alpha = 0.35f)
                        }
                    }
                }
                Modifier.hazeEffect(
                    state = hazeState!!,
                    style = HazeStyle(
                        backgroundColor = backingBg,
                        tint = HazeTint(spec.overlayColor),
                        blurRadius = spec.blurRadius,
                        noiseFactor = spec.noiseFactor
                    )
                ) {
                    if (glassBackdropWallpaperOnly) canDrawArea = { it.key == WALLPAPER_BACKDROP }
                }
            } else {
                Modifier.background(spec.solidBg)
            }
        )
        .then(
            if (!useLiquidGlass && frostedMaterial == null &&
                resolvedBorderWidth > 0.dp && spec.borderColor != Color.Transparent
            ) {
                Modifier.border(resolvedBorderWidth, spec.borderColor, shape)
            } else {
                Modifier
            }
        )

    Box(
        modifier = baseModifier,
        content = content
    )
}

/**
 * Renders an in-window modal overlay with a dimmed backdrop and [ThemedMaterial] surface
 * so Haze Blur and Frosted Blur blur the underlying screen and wallpaper directly.
 */
@Composable
fun ThemedModalOverlay(
    onDismiss: () -> Unit,
    visible: Boolean = true,
    dismissEnabled: Boolean = true,
    maxWidth: Dp = 360.dp,
    shape: Shape = RoundedCornerShape(28.dp),
    zIndex: Float = 80f,
    content: @Composable BoxScope.() -> Unit
) {
    val scrimAlpha = glassAwareScrimAlpha(0.50f)
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible
    val overlayTransition = rememberTransition(transitionState)
    if (transitionState.isIdle && !transitionState.targetState) return

    BackHandler(enabled = dismissEnabled && transitionState.targetState) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .zIndex(zIndex),
        contentAlignment = Alignment.Center
    ) {
        overlayTransition.OverlayScrim(
            Color.Black.copy(alpha = scrimAlpha),
            onDismiss,
            dismissEnabled = dismissEnabled
        )

        overlayTransition.OverlaySurface(
            enter = ModalMotion.dialogEnter(),
            exit = ModalMotion.dialogExit()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                ThemedMaterial(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = maxWidth)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    variant = MaterialVariant.MODAL,
                    shape = shape,
                    content = content
                )
            }
        }
    }
}

/**
 * Renders a continuous top header backdrop covering both the status bar and toolbar that blends
 * smoothly into the background wallpaper using a multi-stop eased vertical gradient (no abrupt
 * horizontal seams, no double-tinting, and no foreground blur artifacts).
 */
@Composable
fun HeaderGradientBackdrop(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    fadeStartFraction: Float = 0.72f,
    useAppBackground: Boolean = false
) {
    val fraction = intensity.coerceIn(0f, 1f)
    if (fraction <= 0.005f) return

    val theme = LocalFlowTheme.current
    if (useAppBackground || theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        val background = theme.opaqueHeaderBackground
        val topColor = background.copy(alpha = background.alpha * fraction)
        val midStop = fadeStartFraction.coerceIn(0.3f, 0.85f)
        Box(
            modifier = modifier.background(
                Brush.verticalGradient(
                    0.0f to topColor,
                    midStop to topColor.copy(alpha = topColor.alpha * 0.88f),
                    ((midStop + 1f) * 0.5f) to topColor.copy(alpha = topColor.alpha * 0.35f),
                    1.0f to topColor.copy(alpha = 0f)
                )
            )
        )
        return
    }

    val headerSpec = remember(
        theme.style,
        theme.mode,
        theme.isDark,
        theme.isWallpaperActive,
        theme.wallpaperLuminance,
        theme.surfaceSolid,
        theme.bg
    ) {
        resolveHeaderBlurSpec(
            style = theme.style,
            mode = theme.mode,
            isDark = theme.isDark,
            isWallpaperActive = theme.isWallpaperActive,
            wallpaperLuminance = theme.wallpaperLuminance,
            surfaceSolid = theme.surfaceSolid,
            bg = theme.bg
        )
    }

    val base = headerSpec.fallbackTopColor
    val topAlpha = base.alpha * fraction
    val fadeMid = (fadeStartFraction.coerceIn(0.35f, 0.85f) * 0.65f).coerceIn(0.28f, 0.58f)
    val fadeShoulder = fadeStartFraction.coerceIn(0.45f, 0.80f)
    val fadeTail = ((fadeShoulder + 1f) * 0.5f).coerceIn(fadeShoulder + 0.05f, 0.94f)

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                0.0f to base.copy(alpha = topAlpha),
                fadeMid to base.copy(alpha = topAlpha * 0.92f),
                fadeShoulder to base.copy(alpha = topAlpha * 0.60f),
                fadeTail to base.copy(alpha = topAlpha * 0.18f),
                1.0f to base.copy(alpha = 0f)
            )
        )
    )
}

internal val HeaderFadeExtension = 28.dp

@Composable
internal fun ProgressiveHeaderBackdrop(modifier: Modifier) {
    val background = LocalFlowTheme.current.opaqueHeaderBackground
    Box(modifier.drawWithCache {
        val fadeHeight = (HeaderFadeExtension * 2).toPx()
        val gradient = Brush.verticalGradient(
            0f to background,
            0.25f to background.copy(alpha = background.alpha * 0.95f),
            0.5f to background.copy(alpha = background.alpha * 0.45f),
            0.75f to background.copy(alpha = background.alpha * 0.10f),
            1f to background.copy(alpha = 0f),
            startY = (size.height - fadeHeight).coerceAtLeast(0f),
            endY = size.height
        )
        onDrawBehind { drawRect(gradient) }
    })
}

/**
 * Applies a subtle top-edge feather fade inside a clipped scrolling container so items softly
 * disappear as they reach the bottom edge of the fixed toolbar instead of hard-chopping.
 */
fun Modifier.softTopClipFade(fadeHeightDp: Dp = 10.dp): Modifier {
    if (fadeHeightDp <= 0.dp) return this
    return this
        .graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
        .drawWithContent {
            drawContent()
            val totalH = size.height.coerceAtLeast(1f)
            val fadeEnd = (fadeHeightDp.toPx() / totalH).coerceIn(0.002f, 0.25f)
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    fadeEnd to Color.Black,
                    1.0f to Color.Black
                ),
                blendMode = BlendMode.DstIn
            )
        }
}

private data class MaterialSpec(
    val blurRadius: Dp,
    val overlayColor: Color,
    val borderColor: Color,
    val borderWidth: Dp,
    val solidBg: Color,
    val noiseFactor: Float,
    val elevation: Dp
)
