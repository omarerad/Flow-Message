package com.flowmessage.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import dev.chrisbanes.haze.HazeState

internal val LocalClearModalBackdrop = compositionLocalOf<ClearModalBackdrop?> { null }

internal class ClearModalBackdrop {
    val regions = mutableStateMapOf<Any, ModalRegion>()

    data class ModalRegion(val haze: HazeState, val window: Any, val outline: Path, val origin: Offset)
}

private class ModalOutline {
    var size = IntSize.Zero
    var path = Path()
}

@Composable
internal fun clearModalBackdropRegion(shape: Shape, haze: HazeState): Modifier {
    val backdrop = LocalClearModalBackdrop.current ?: return Modifier
    val token = remember { Any() }
    val view = LocalView.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val outline = remember(shape, density, direction) { ModalOutline() }
    DisposableEffect(backdrop, token) {
        onDispose { backdrop.regions.remove(token) }
    }
    return Modifier.onGloballyPositioned { coordinates ->
        val origin = coordinates.positionOnScreen()
        if (!origin.isSpecified || coordinates.size.width == 0 || coordinates.size.height == 0) {
            backdrop.regions.remove(token)
            return@onGloballyPositioned
        }
        if (outline.size != coordinates.size) {
            outline.size = coordinates.size
            outline.path = Path().apply { addOutline(shape.createOutline(outline.size.toSize(), direction, density)) }
        }
        backdrop.regions[token] = ClearModalBackdrop.ModalRegion(
            haze, view.windowId, outline.path, origin
        )
    }
}

@Composable
internal fun Modifier.hideDirectContentBehindClearModal(haze: HazeState): Modifier {
    val backdrop = LocalClearModalBackdrop.current ?: return this
    val view = LocalView.current
    val source = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onGloballyPositioned { source[0] = it }.drawWithContent {
        val regions = backdrop.regions.values
        if (regions.isEmpty()) {
            drawContent()
            return@drawWithContent
        }
        val origin = source[0]?.takeIf { it.isAttached }?.positionOnScreen() ?: Offset.Unspecified
        if (!origin.isSpecified) {
            drawContent()
            return@drawWithContent
        }
        // Clip only the direct draw. The inner Haze source still records the full
        // screen content so the modal can draw a faint, blurred copy of it.
        val canvas = drawContext.canvas
        val window = view.windowId
        canvas.save()
        try {
            for (region in regions) {
                if (region.haze !== haze || region.window != window) continue
                val offset = region.origin - origin
                canvas.translate(offset.x, offset.y)
                canvas.clipPath(region.outline, ClipOp.Difference)
                canvas.translate(-offset.x, -offset.y)
            }
            drawContent()
        } finally {
            canvas.restore()
        }
    }
}
