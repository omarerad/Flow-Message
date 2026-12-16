package com.flowmessage.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt

@Composable
internal fun Transition<Boolean>.OverlaySurface(
    enter: EnterTransition,
    exit: ExitTransition,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit
) {
    AnimatedVisibility(visible = { it }, modifier = modifier, enter = enter, exit = exit, content = content)
}

@Composable
internal fun Transition<Boolean>.OverlayScrim(
    color: Color,
    onDismiss: () -> Unit,
    menu: Boolean = false,
    dismissEnabled: Boolean = true
) {
    val mode = LocalMotionConfig.current.mode
    AnimatedVisibility(visible = { it }, enter = EnterTransition.None, exit = ExitTransition.None) {
        val alpha = transition.animateFloat(
            transitionSpec = {
                val opening = targetState == EnterExitState.Visible
                when {
                    mode == MotionMode.NONE -> snap()
                    mode == MotionMode.REDUCED -> tween(if (opening) 120 else 90)
                    opening -> tween(
                        if (menu) ModalMotion.MENU_OPEN_DURATION else ModalMotion.OPEN_DURATION,
                        easing = MotionEasings.EaseOut
                    )
                    else -> tween(
                        if (menu) ModalMotion.MENU_CLOSE_DURATION else ModalMotion.CLOSE_DURATION,
                        easing = MotionEasings.ModalClose
                    )
                }
            },
            label = "Scrim opacity"
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    this.alpha = alpha.value
                }
                .background(color)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (dismissEnabled && this@OverlayScrim.targetState) onDismiss() }
                )
        )
    }
}

@Composable
internal fun Transition<Boolean>.OverlaySheet(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    OverlaySurface(enter = ModalMotion.sheetEnter(), exit = ModalMotion.sheetExit(), modifier = modifier) {
        content()
    }
}

@Composable
internal fun AnimatedVisibilityScope.contextMenuPlacement(
    anchor: Rect?,
    x: Int,
    leftAligned: Boolean,
    top: Float,
    bottom: Float,
    overlap: Float,
    fallbackTop: Float
): Modifier {
    val mode = LocalMotionConfig.current.mode
    val opacity = transition.animateFloat(
        transitionSpec = {
            when {
                mode == MotionMode.NONE -> snap()
                mode == MotionMode.REDUCED -> tween(if (targetState == EnterExitState.Visible) 100 else 90)
                targetState == EnterExitState.Visible ->
                    tween(ModalMotion.MENU_OPEN_DURATION, easing = MotionEasings.EaseOut)
                else -> tween(ModalMotion.MENU_CLOSE_DURATION, easing = MotionEasings.ModalClose)
            }
        },
        label = "Context menu opacity"
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val scale = transition.animateFloat(
        transitionSpec = {
            if (mode != MotionMode.NORMAL) snap()
            else if (targetState == EnterExitState.Visible) {
                tween(ModalMotion.MENU_OPEN_DURATION, easing = MotionEasings.ModalOpen)
            } else {
                tween(ModalMotion.MENU_CLOSE_DURATION, easing = MotionEasings.ModalClose)
            }
        },
        label = "Context menu scale"
    ) {
        if (mode == MotionMode.NORMAL && it != EnterExitState.Visible) ModalMotion.MENU_SCALE_FROM else 1f
    }
    return Modifier.layout { measurable, constraints ->
        val menu = measurable.measure(constraints)
        val anchorBelow = anchor?.bottom?.minus(overlap)
        val fitsBelow = anchorBelow != null && anchorBelow + menu.height <= bottom
        val opensUp = anchor != null && !fitsBelow &&
            (anchor.top + overlap - top >= menu.height || anchor.center.y > (top + bottom) / 2)
        val preferredY = when {
            anchor == null -> fallbackTop
            fitsBelow -> anchor.bottom - overlap
            opensUp -> anchor.top + overlap - menu.height
            else -> anchor.center.y - menu.height / 2f
        }
        val y = preferredY.coerceIn(top, (bottom - menu.height).coerceAtLeast(top)).roundToInt()
        val origin = TransformOrigin(if (leftAligned) 0f else 1f, if (opensUp) 1f else 0f)
        layout(
            if (constraints.hasBoundedWidth) constraints.maxWidth else menu.width,
            if (constraints.hasBoundedHeight) constraints.maxHeight else menu.height
        ) {
            menu.placeWithLayer(x, y) {
                transformOrigin = origin
                alpha = opacity.value
                scaleX = scale.value
                scaleY = scale.value
            }
        }
    }
}
