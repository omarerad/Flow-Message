package com.flowmessage.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.flowmessage.data.model.ChatBubbleAppearance
import com.flowmessage.data.model.ChatBubbleShape
import com.flowmessage.data.model.ChatBubbleSpacing
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.theme.FlowThemeTokens
import com.flowmessage.ui.theme.RetroThemes
import com.flowmessage.ui.theme.parseColorHex

internal val ChatBubbleSpacing.bubbleSpacingOffset: Int
    get() = when (this) {
        ChatBubbleSpacing.COMPACT -> -2
        ChatBubbleSpacing.DEFAULT -> 0
        ChatBubbleSpacing.SPACIOUS -> 4
    }

internal val ChatBubbleShape.presetRadius: Int
    get() = when (this) {
        ChatBubbleShape.DEFAULT -> 18
        ChatBubbleShape.CLASSIC -> 10
        ChatBubbleShape.ROUNDED -> 16
        ChatBubbleShape.SOFT -> 23
        ChatBubbleShape.CAPSULE -> 50
        ChatBubbleShape.MINIMAL -> 4
        ChatBubbleShape.ASYMMETRIC -> 25
    }

internal val ChatBubbleShape.supportsBubbleTails: Boolean
    get() = this != ChatBubbleShape.MINIMAL && this != ChatBubbleShape.CAPSULE

internal fun ChatBubbleAppearance.bubbleShape(sent: Boolean, grouped: Boolean, continues: Boolean = false): Shape {
    val radius = cornerRadius?.coerceIn(2, 30)
    val normal = radius ?: shape.presetRadius
    val nearTop = when {
        grouped && (shape != ChatBubbleShape.DEFAULT || radius != null) -> minOf(normal, 6)
        shape == ChatBubbleShape.DEFAULT && radius == null -> 4
        shape == ChatBubbleShape.CLASSIC -> minOf(normal, 3)
        else -> normal
    }
    val nearBottom = if (shape == ChatBubbleShape.ASYMMETRIC) minOf(normal, 6) else normal
    val rounded = RoundedCornerShape(
        topStart = (if (sent) normal else nearTop).dp,
        topEnd = (if (sent) nearTop else normal).dp,
        bottomStart = (if (sent) normal else nearBottom).dp,
        bottomEnd = (if (sent) nearBottom else normal).dp
    )
    if (!tails || continues || !shape.supportsBubbleTails) return rounded

    return TailedBubbleShape(rounded, sent)
}

private data class TailedBubbleShape(val rounded: RoundedCornerShape, val sent: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        outline(size, layoutDirection, density)

    fun outline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
        source: RoundRect? = null,
        fraction: Float = 1f
    ): Outline {
        val onRight = sent == (layoutDirection == LayoutDirection.Ltr)
        val offset = with(density) { 6.dp.toPx() }.coerceAtMost(size.width / 4f) * fraction
        val bodyLeft = if (onRight) 0f else offset
        val bodySize = Size(size.width - offset, size.height)
        val roundRect = rounded.createOutline(bodySize, layoutDirection, density).asRoundRect(bodySize)
        val tailCorner = with(density) { 4.dp.toPx() }.coerceAtMost(size.height / 2f)
        val target = RoundRect(
            left = bodyLeft,
            top = 0f,
            right = bodyLeft + bodySize.width,
            bottom = size.height,
            topLeftCornerRadius = roundRect.topLeftCornerRadius,
            topRightCornerRadius = roundRect.topRightCornerRadius,
            bottomRightCornerRadius = if (onRight) CornerRadius(tailCorner) else roundRect.bottomRightCornerRadius,
            bottomLeftCornerRadius = if (onRight) roundRect.bottomLeftCornerRadius else CornerRadius(tailCorner)
        )
        val bodyOutline = source?.let { target.withCornersFrom(it, fraction) } ?: target
        val body = Path().apply {
            addRoundRect(bodyOutline)
        }
        val edge = if (onRight) size.width else 0f
        val inside = if (onRight) edge - 2f * offset else 2f * offset
        val tail = Path().apply {
            moveTo(inside, size.height - minOf(offset * 2f, size.height / 2f))
            quadraticTo((edge + inside) / 2f, size.height - 1f, edge, size.height)
            lineTo(inside, size.height)
            close()
        }
        return Outline.Generic(Path.combine(PathOperation.Union, body, tail))
    }
}

internal fun Outline.asRoundRect(size: Size): RoundRect =
    (this as? Outline.Rounded)?.roundRect ?: RoundRect(0f, 0f, size.width, size.height, CornerRadius.Zero)

internal fun Shape.sendMorphOutline(
    source: RoundRect,
    fraction: Float,
    size: Size,
    direction: LayoutDirection,
    density: Density
): Outline = when {
    fraction >= 1f -> createOutline(size, direction, density)
    this is TailedBubbleShape -> outline(size, direction, density, source, fraction)
    else -> Outline.Rounded(createOutline(size, direction, density).asRoundRect(size).withCornersFrom(source, fraction))
}

private fun RoundRect.withCornersFrom(source: RoundRect, fraction: Float): RoundRect {
    fun corner(start: CornerRadius, end: CornerRadius): CornerRadius =
        CornerRadius(lerp(start.x, end.x, fraction), lerp(start.y, end.y, fraction))

    return RoundRect(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        topLeftCornerRadius = corner(source.topLeftCornerRadius, topLeftCornerRadius),
        topRightCornerRadius = corner(source.topRightCornerRadius, topRightCornerRadius),
        bottomRightCornerRadius = corner(source.bottomRightCornerRadius, bottomRightCornerRadius),
        bottomLeftCornerRadius = corner(source.bottomLeftCornerRadius, bottomLeftCornerRadius)
    )
}

internal data class BubbleColors(
    val background: Color,
    val text: Color,
    val textAdjusted: Boolean,
    val isCustomized: Boolean = true
)

internal val FlowThemeTokens.supportsBubbleOpacity: Boolean
    get() = style == SurfaceStyle.SOLID && !isWallpaperActive

internal fun ChatBubbleAppearance.bubbleColors(
    theme: FlowThemeTokens,
    sent: Boolean,
    avatarColor: Color?
): BubbleColors {
    val glass = !sent && theme.style.hasBlurredSurfaces()
    val systemWallpaper = theme.wallpaperRenderMode.usesSystemWallpaper
    val glassAlpha = when (theme.style) {
        SurfaceStyle.FROSTED_BLUR -> if (systemWallpaper) 0.28f else 0.44f
        else -> if (systemWallpaper) 0.22f else 0.32f
    }
    val defaultBackground = when {
        sent -> theme.collectionColors?.sent ?: theme.retroPalette?.outgoingBubble ?: theme.accent
        glass -> (theme.collectionColors?.received
            ?: lerp(theme.surfaceSolid, theme.textPrimary, if (theme.isDark) 0.32f else 0.12f)).copy(alpha = glassAlpha)
        else -> theme.collectionColors?.received ?: theme.retroPalette?.incomingBubble ?: theme.surface
    }
    val defaultText = if (sent) {
        theme.collectionColors?.sentText ?: theme.retroPalette?.outgoingMessageText ?: theme.accentText
    } else {
        theme.collectionColors?.receivedText?.takeIf { !glass || !theme.isWallpaperActive } ?: theme.retroPalette?.incomingMessageText ?: theme.textPrimary
    }
    val customBackground = if (sent) sentBackground else receivedBackground
    val customText = (if (sent) sentText else receivedText).takeUnless { useAvatarColors }
    val workingOpacity = if (theme.supportsBubbleOpacity) opacity.coerceIn(65, 100) / 100f else 1f
    val colorOverride = when {
        useAvatarColors && avatarColor != null -> if (sent) {
            lerp(avatarColor, if (theme.isDark) Color.Black else Color.White, if (theme.isDark) 0.18f else 0.12f)
        } else {
            lerp(theme.surfaceSolid, avatarColor, if (theme.isDark) 0.42f else 0.33f)
        }
        useAvatarColors -> null
        customBackground != null -> parseColorHex(customBackground, defaultBackground)
        else -> null
    }
    if (colorOverride == null && customText == null && workingOpacity == 1f) {
        return BubbleColors(defaultBackground, defaultText, textAdjusted = false, isCustomized = theme.collectionColors != null)
    }
    val background = if (colorOverride != null) {
        colorOverride.copy(alpha = if (glass) glassAlpha else defaultBackground.alpha * workingOpacity)
    } else {
        defaultBackground.copy(alpha = defaultBackground.alpha * workingOpacity)
    }
    val backdrop = if (theme.isWallpaperActive && theme.wallpaperDominantColor != null) {
        theme.wallpaperDominantColor
    } else {
        theme.bg
    }
    val blended = background.compositeOver(backdrop.copy(alpha = 1f))
    val requestedText = customText?.let { parseColorHex(it, defaultText).copy(alpha = 1f) }
    val adjusted = requestedText != null && RetroThemes.contrastRatio(requestedText, blended) < 4.5f
    val text = if (requestedText == null || adjusted) {
        RetroThemes.bestOnColor(blended, preferredDark = Color.Black)
    } else {
        requestedText
    }
    return BubbleColors(background, text, adjusted)
}
