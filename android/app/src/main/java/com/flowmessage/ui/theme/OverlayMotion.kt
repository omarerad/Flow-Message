package com.flowmessage.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
internal fun Transition<Boolean>.OverlayMenu(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interactive = targetState
    val motion = LocalMotionConfig.current
    if (interactive) MenuTouchArea(onDismiss)
    OverlaySurface(EnterTransition.None, ExitTransition.None, modifier) {
        val opacity = transition.animateFloat(
            transitionSpec = {
                ModalMotion.opacity(motion, opening = targetState == EnterExitState.Visible, menu = true)
            },
            label = "Menu opacity"
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        val panelOpacity = transition.animateFloat(
            transitionSpec = {
                ModalMotion.opacity(motion, opening = targetState == EnterExitState.Visible, menu = true)
            },
            label = "Opaque menu panel opacity"
        ) { if (it == EnterExitState.PostExit) 0f else 1f }
        CompositionLocalProvider(
            LocalMenuOpacity provides opacity,
            LocalMenuPanelOpacity provides panelOpacity,
            content = content
        )
    }
    if (!interactive) MenuTouchArea({})
}

internal val LocalMenuOpacity = compositionLocalOf<State<Float>?> { null }
internal val LocalMenuPanelOpacity = compositionLocalOf<State<Float>?> { null }

@Composable
private fun MenuTouchArea(onClick: () -> Unit) {
    Box(
        Modifier.fillMaxSize().clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    )
}

@Composable
internal fun Transition<Boolean>.OverlayScrim(
    color: Color,
    onDismiss: () -> Unit,
    menu: Boolean = false,
    dismissEnabled: Boolean = true,
    sheet: Boolean = false
) {
    val motion = LocalMotionConfig.current
    AnimatedVisibility(visible = { it }, enter = EnterTransition.None, exit = ExitTransition.None) {
        val alpha = transition.animateFloat(
            transitionSpec = {
                val opening = targetState == EnterExitState.Visible
                if (sheet) ModalMotion.sheetOpacity(motion, opening) else ModalMotion.opacity(motion, opening, menu)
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

internal fun contextMenuPlacement(
    anchor: Rect?,
    x: Int,
    top: Float,
    bottom: Float,
    overlap: Float,
    fallbackTop: Float
): Modifier {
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
        layout(
            if (constraints.hasBoundedWidth) constraints.maxWidth else menu.width,
            if (constraints.hasBoundedHeight) constraints.maxHeight else menu.height
        ) {
            menu.place(x, y)
        }
    }
}
