package com.flowmessage.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.flowmessage.ui.theme.MotionConfig
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private const val LiftMillis = 85
private const val AlignMillis = 120
private const val HandoffMillis = 135
private const val MinGlideMillis = 285
private const val MaxGlideMillis = 550
private const val ComposerResetMillis = 200
private const val FadeMillis = 120
private const val WaitForBubbleMillis = 180L
private const val WaitForInsertionMillis = 850L
private val MaxGatherDistance = 24.dp
private val MaxHandoffTravel = 10.dp

internal data class SendSurface(
    val color: Color,
    val shape: Shape,
    val borderColor: Color = Color.Transparent,
    val borderWidth: Dp = 0.dp
)

internal data class SendTextSnapshot(
    val bounds: Rect,
    val textOrigin: Offset,
    val text: TextLayoutResult,
    val surface: SendSurface,
    val composerTop: Float = bounds.top
)

internal class ComposerSendLayout {
    var controls: LayoutCoordinates? = null
    var field: LayoutCoordinates? = null
    var textField: LayoutCoordinates? = null
    var text: TextLayoutResult? = null

    fun capture(root: LayoutCoordinates?, input: String, surface: SendSurface): SendTextSnapshot? {
        val bounds = root.boundsOf(field) ?: return null
        val textBounds = root.boundsOf(textField) ?: return null
        val layout = text?.takeIf {
            it.layoutInput.text.text == input && !it.hasVisualOverflow &&
                it.size.height <= textBounds.height + 1f
        } ?: return null
        return SendTextSnapshot(bounds, textBounds.topLeft, layout, surface, root.boundsOf(controls)?.top ?: bounds.top)
    }
}

internal class SendBubbleLayout {
    var coordinates: LayoutCoordinates? = null
    var textCoordinates: LayoutCoordinates? = null
    var text: TextLayoutResult? = null
    var surface: SendSurface? = null

    fun capture(root: LayoutCoordinates?): SendTextSnapshot? {
        val bounds = root.boundsOf(coordinates) ?: return null
        val origin = root.boundsOf(textCoordinates)?.topLeft ?: return null
        return SendTextSnapshot(bounds, origin, text ?: return null, surface ?: return null)
    }
}

@Stable
internal class MessageSendMotion {
    var root: LayoutCoordinates? = null
    var active by mutableStateOf<SendFlight?>(null)
        private set

    fun start(id: String, source: SendTextSnapshot?, composerHeight: Int = 0) {
        active = SendFlight(id, source, composerHeight)
    }

    fun finish(flight: SendFlight? = active) {
        if (active === flight) active = null
    }
}

@Stable
internal class SendFlight(val id: String, val source: SendTextSnapshot?, fieldHeight: Int) {
    val destination = SendBubbleLayout()
    val composerHeight = Animatable(fieldHeight.toFloat())
    val elapsed = Animatable(0f)
    val metadataAlpha = Animatable(0f)
    var glideMillis = MinGlideMillis
        private set
    var useHandoff = false
        private set
    var landed by mutableStateOf(false)
        private set
    var fadeOnly by mutableStateOf(source == null)
        private set

    val bubbleAlpha: Float
        get() = when {
            landed -> 1f
            fadeOnly -> metadataAlpha.value
            else -> 0f
        }

    val placeholderAlpha: Float
        get() = if (source == null || landed || fadeOnly) 1f
        else {
            val releaseMillis = if (useHandoff) HandoffMillis else LiftMillis
            ((elapsed.value - releaseMillis) / 65f).coerceIn(0f, 1f)
        }

    suspend fun play(
        controller: MessageSendMotion,
        motion: MotionConfig,
        longGlideDistance: Float,
        maxGatherDistance: Float,
        scrolling: () -> Boolean
    ) {
        try {
            if (!motion.allowsEffects || scrolling()) return
            coroutineScope {
                if (composerHeight.value > 0f) launch {
                    composerHeight.animateTo(0f, motion.effects(ComposerResetMillis))
                }
                // The optimistic row may need a list measure after ScrollToBottom.
                val placed = withTimeoutOrNull(if (source != null) WaitForBubbleMillis else WaitForInsertionMillis) {
                    while (!isDestinationVisible(controller.root)) withFrameNanos { }
                    true
                } == true
                if (placed && !scrolling()) {
                    val target = destination.capture(controller.root)
                    if (source != null && target != null) {
                        val sourceTextX = source.textOrigin.x + source.text.getLineLeft(0)
                        val targetTextX = target.textOrigin.x + target.text.getLineLeft(0)
                        useHandoff = abs(sourceTextX - targetTextX) > maxGatherDistance ||
                            abs(source.bounds.left - target.bounds.left) > maxGatherDistance
                        val distance = (source.bounds.top - target.bounds.top).coerceAtLeast(0f)
                        glideMillis = lerp(
                            MinGlideMillis, MaxGlideMillis, (distance / longGlideDistance).coerceIn(0f, 1f)
                        )
                        val duration = AlignMillis + glideMillis
                        elapsed.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing)) {
                            if (scrolling() || !isDestinationVisible(controller.root)) {
                                controller.finish(this@SendFlight)
                            }
                        }
                        landed = true
                    } else {
                        fadeOnly = true
                    }
                    metadataAlpha.animateTo(1f, motion.effects(FadeMillis))
                }
            }
        } finally {
            controller.finish(this)
        }
    }

    private fun isDestinationVisible(root: LayoutCoordinates?): Boolean =
        root.boundsOf(destination.coordinates, clip = true) != null
}

@Composable
internal fun BoxScope.MessageSendOverlay(
    controller: MessageSendMotion,
    motion: MotionConfig,
    scrolling: () -> Boolean
) {
    val flight = controller.active ?: return
    val density = LocalDensity.current
    LaunchedEffect(flight, motion, density) {
        flight.play(
            controller,
            motion,
            longGlideDistance = with(density) { 480.dp.toPx() },
            maxGatherDistance = with(density) { MaxGatherDistance.toPx() },
            scrolling = scrolling
        )
    }
    val source = flight.source ?: return

    Canvas(Modifier.matchParentSize().zIndex(11f)) {
        if (flight.landed || flight.fadeOnly) return@Canvas
        val destination = flight.destination.capture(controller.root)
        val elapsed = flight.elapsed.value
        if (destination != null && flight.useHandoff) {
            drawSendHandoff(source, destination, elapsed, flight.glideMillis)
        } else {
            drawSendMorph(source, destination ?: source, elapsed, flight.glideMillis)
        }
    }
}

private fun LayoutCoordinates?.boundsOf(child: LayoutCoordinates?, clip: Boolean = false): Rect? {
    if (this == null || !isAttached || child == null || !child.isAttached) return null
    return localBoundingBoxOf(child, clipBounds = clip).takeUnless { it.isEmpty }
}

private fun DrawScope.drawSendMorph(
    source: SendTextSnapshot,
    destination: SendTextSnapshot,
    elapsed: Float,
    glideMillis: Int
) {
    val lift = motionProgress(elapsed, 0, LiftMillis)
    val gather = motionProgress(elapsed, 46, AlignMillis)
    val glide = glideProgress(elapsed, AlignMillis - 14, AlignMillis + glideMillis)
    val colors = motionProgress(elapsed, 38, AlignMillis)
    val size = Size(
        lerp(source.bounds.width, destination.bounds.width, gather),
        lerp(source.bounds.height, destination.bounds.height, gather)
    )
    // The outgoing edge and bubble size are set during the lift, so the glide is vertical.
    val left = if (layoutDirection == LayoutDirection.Ltr) {
        lerp(source.bounds.right, destination.bounds.right, gather) - size.width
    } else {
        lerp(source.bounds.left, destination.bounds.left, gather)
    }
    val clearTop = source.composerTop - maxOf(source.bounds.height, destination.bounds.height) - 2.dp.toPx()
    val liftTop = clearTop.coerceIn(minOf(destination.bounds.top, source.bounds.top), source.bounds.top)
    val top = lerp(lerp(source.bounds.top, liftTop, lift), destination.bounds.top, glide)

    translate(left, top) {
        if (lift > 0f) {
            val startSize = source.bounds.size
            val startOutline = source.surface.shape.createOutline(startSize, layoutDirection, this).asRoundRect(startSize)
            val endShape = destination.surface.shape
            val outline = endShape.sendMorphOutline(startOutline, gather, size, layoutDirection, this)
            val surfaceAlpha = motionProgress(elapsed, 12, 83)
            val background = lerp(source.surface.color, destination.surface.color, colors)
            // Keep the plate behind the composer controls until it has cleared their top edge.
            val clipBottom = maxOf(source.composerTop, destination.bounds.bottom)
            clipRect(bottom = (clipBottom - top).coerceAtLeast(0f)) {
                drawOutline(outline, background.copy(alpha = background.alpha * surfaceAlpha))
                val stroke = lerp(source.surface.borderWidth.toPx(), destination.surface.borderWidth.toPx(), colors)
                if (stroke > 0f) {
                    val border = lerp(source.surface.borderColor, destination.surface.borderColor, colors)
                        .let { it.copy(alpha = it.alpha * surfaceAlpha) }
                    drawOutline(outline, border, style = Stroke(stroke))
                }
            }
        }

        val startText = source.text
        val endText = destination.text
        val startFont = startText.layoutInput.style.fontSize.value
        val endFont = endText.layoutInput.style.fontSize.value
        val font = lerp(startFont, endFont, gather)
        val startAnchor = source.textOrigin - source.bounds.topLeft + Offset(0f, startText.firstBaseline)
        val endAnchor = destination.textOrigin - destination.bounds.topLeft + Offset(0f, endText.firstBaseline)
        val anchor = Offset(lerp(startAnchor.x, endAnchor.x, gather), lerp(startAnchor.y, endAnchor.y, gather))
        val textColors = motionProgress(elapsed, 56, AlignMillis)
        val textColor = lerp(startText.layoutInput.style.color, endText.layoutInput.style.color, textColors)
        val sameSingleLine = startText.lineCount == 1 && endText.lineCount == 1 &&
            startText.layoutInput.text == endText.layoutInput.text
        val layoutBlend = motionProgress(elapsed, 55, AlignMillis)
        // Draw one sharp paragraph when no reflow is needed. Both layouts share a baseline otherwise.
        val textBlend = if (sameSingleLine) (if (layoutBlend < 0.5f) 0f else 1f) else layoutBlend
        clipRect(0f, 0f, size.width, size.height) {
            if (textBlend < 1f) scale(font / startFont, pivot = anchor) {
                drawText(startText, textColor, anchor - Offset(0f, startText.firstBaseline), alpha = 1f - textBlend)
            }
            if (textBlend > 0f) scale(font / endFont, pivot = anchor) {
                drawText(endText, textColor, anchor - Offset(0f, endText.firstBaseline), alpha = textBlend)
            }
        }
    }
}

private fun DrawScope.drawSendHandoff(
    source: SendTextSnapshot,
    destination: SendTextSnapshot,
    elapsed: Float,
    glideMillis: Int
) {
    val handoff = glideProgress(elapsed, 0, HandoffMillis)
    if (handoff < 1f) {
        drawText(
            source.text,
            source.text.layoutInput.style.color,
            topLeft = source.textOrigin - Offset(0f, 3.dp.toPx() * handoff),
            alpha = 1f - handoff
        )
    }
    if (handoff == 0f) return

    // Start near the outgoing column when the draft is too far across the composer for a short slide.
    val glide = glideProgress(elapsed, 40, AlignMillis + glideMillis)
    val startTop = (source.composerTop - destination.bounds.height - 3.dp.toPx())
        .coerceIn(minOf(destination.bounds.top, source.bounds.top), source.bounds.top)
    val maxTravel = MaxHandoffTravel.toPx()
    val startOffsetX = (source.textOrigin.x - destination.textOrigin.x).coerceIn(-maxTravel, maxTravel)
    val offset = Offset(
        startOffsetX * (1f - glide),
        lerp(startTop, destination.bounds.top, glide) - destination.bounds.top
    )
    val surface = destination.surface
    val outline = surface.shape.createOutline(destination.bounds.size, layoutDirection, this)
    translate(destination.bounds.left + offset.x, destination.bounds.top + offset.y) {
        drawOutline(outline, surface.color.copy(alpha = surface.color.alpha * handoff))
        if (surface.borderWidth > 0.dp) {
            val border = surface.borderColor.copy(alpha = surface.borderColor.alpha * handoff)
            drawOutline(outline, border, style = Stroke(surface.borderWidth.toPx()))
        }
    }
    drawText(
        destination.text,
        destination.text.layoutInput.style.color,
        topLeft = destination.textOrigin + offset,
        alpha = handoff
    )
}

private fun motionProgress(elapsed: Float, start: Int, end: Int): Float =
    FastOutSlowInEasing.transform(((elapsed - start) / (end - start)).coerceIn(0f, 1f))

private fun glideProgress(elapsed: Float, start: Int, end: Int): Float =
    EaseInOutSine.transform(((elapsed - start) / (end - start)).coerceIn(0f, 1f))
