package com.flowmessage.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.flowmessage.ui.theme.LocalMotionConfig

/** Apply outside the scrolling content so the mask stays at the viewport edges. */
@Composable
internal fun Modifier.horizontalFadingEdges(
    scrollState: ScrollableState,
    width: Dp = 24.dp
): Modifier = scrollFadingEdges(scrollState, width, Orientation.Horizontal)

/** Fade the content at the top and bottom while more items are available in that direction. */
@Composable
internal fun Modifier.verticalFadingEdges(
    scrollState: ScrollableState,
    height: Dp = 16.dp
): Modifier = scrollFadingEdges(scrollState, height, Orientation.Vertical)

@Composable
private fun Modifier.scrollFadingEdges(
    scrollState: ScrollableState,
    fadeLength: Dp,
    orientation: Orientation
): Modifier {
    if (fadeLength <= 0.dp) return this

    val motion = LocalMotionConfig.current
    val horizontal = orientation == Orientation.Horizontal
    val rtl = horizontal && LocalLayoutDirection.current == LayoutDirection.Rtl
    val start = animateFloatAsState(
        targetValue = if (scrollState.canScrollBackward) 1f else 0f,
        animationSpec = motion.effects(180),
        label = "startScrollFade"
    )
    val end = animateFloatAsState(
        targetValue = if (scrollState.canScrollForward) 1f else 0f,
        animationSpec = motion.effects(180),
        label = "endScrollFade"
    )
    val firstEdge = if (rtl) end else start
    val lastEdge = if (rtl) start else end

    return this
        .graphicsLayer {
            compositingStrategy = if (firstEdge.value > 0f || lastEdge.value > 0f) {
                CompositingStrategy.Offscreen
            } else {
                CompositingStrategy.Auto
            }
        }
        .drawWithCache {
            val viewportLength = if (horizontal) size.width else size.height
            val length = fadeLength.toPx().coerceAtMost(viewportLength / 2f)
            val axis = if (horizontal) Offset(1f, 0f) else Offset(0f, 1f)
            val edgeSize = if (horizontal) Size(length, size.height) else Size(size.width, length)
            val lastEdgeStart = axis * (viewportLength - length)
            val firstMask = Brush.linearGradient(
                0f to Color.Black,
                1f to Color.Transparent,
                start = Offset.Zero,
                end = axis * length
            )
            val lastMask = Brush.linearGradient(
                0f to Color.Transparent,
                1f to Color.Black,
                start = lastEdgeStart,
                end = axis * viewportLength
            )
            onDrawWithContent {
                drawContent()
                if (length > 0f && firstEdge.value > 0f) {
                    drawRect(firstMask, size = edgeSize, alpha = firstEdge.value, blendMode = BlendMode.DstOut)
                }
                if (length > 0f && lastEdge.value > 0f) {
                    drawRect(
                        lastMask,
                        topLeft = lastEdgeStart,
                        size = edgeSize,
                        alpha = lastEdge.value,
                        blendMode = BlendMode.DstOut
                    )
                }
            }
        }
}
