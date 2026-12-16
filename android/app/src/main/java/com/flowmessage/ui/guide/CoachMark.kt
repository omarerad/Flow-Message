@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.flowmessage.ui.guide

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.flowmessage.R
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.MotionEasings
import com.flowmessage.ui.theme.RetroThemes
import com.flowmessage.ui.theme.rememberFlowFontFamily
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal data class CoachCopy(
    @StringRes val title: Int,
    @StringRes val description: Int,
    @StringRes val instruction: Int = 0,
    val step: Int = 0,
    val total: Int = GuideStep.numberedStepCount
)

internal fun GuideStep.copyForCoach(@StringRes instruction: Int = 0) =
    CoachCopy(title, description, instruction, number)

private data class CoachFrame(val copy: CoachCopy, val target: Rect?, val safe: Rect, val hold: Boolean)

@Composable
internal fun CoachMark(
    copy: CoachCopy?,
    targets: CoachTargets,
    role: Any? = null,
    demonstrateHold: Boolean = false,
    allowUnanchored: Boolean = false,
    targetTopInsetPx: Int = 0,
    targetBottomInsetPx: Int = 0,
    onBack: (() -> Unit)? = null,
    onNext: () -> Unit,
    onSkip: () -> Unit
) {
    val motion = LocalMotionConfig.current
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val window = LocalWindowInfo.current.containerSize
    val insets = WindowInsets.safeDrawing.union(WindowInsets.ime)
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val safeInWindow = bounds.intersect(Rect(
        insets.getLeft(density, direction).toFloat(), insets.getTop(density).toFloat(),
        (window.width - insets.getRight(density, direction)).toFloat(),
        (window.height - insets.getBottom(density)).toFloat()
    ))
    val targetViewport = safeInWindow.intersect(Rect(
        bounds.left, bounds.top + targetTopInsetPx, bounds.right, bounds.bottom - targetBottomInsetPx
    ))
    val target = role?.let { targets.bounds(it, targetViewport) }
    var showWithoutTarget by remember(copy?.title, role) { mutableStateOf(false) }
    LaunchedEffect(copy?.title, role, target != null) {
        showWithoutTarget = false
        if (copy != null && role != null && target == null) {
            delay(420)
            showWithoutTarget = true
        }
    }
    val frame = if (copy != null && safeInWindow.height > 0 && safeInWindow.width > 0 &&
        (role == null || target != null || allowUnanchored || showWithoutTarget)
    ) CoachFrame(copy, target?.translate(-bounds.topLeft), safeInWindow.translate(-bounds.topLeft), demonstrateHold)
    else null
    var lastFrame by remember { mutableStateOf<CoachFrame?>(null) }
    SideEffect { if (frame != null) lastFrame = frame }

    Box(Modifier.fillMaxSize().zIndex(100f).onGloballyPositioned { bounds = it.boundsInWindow() }) {
        AnimatedVisibility(
            visible = frame != null,
            enter = fadeIn(motion.effects(200)),
            exit = fadeOut(motion.effects(200))
        ) {
            val shown = frame ?: lastFrame ?: return@AnimatedVisibility
            CoachLayout(shown) { modifier ->
                key(shown.copy.title) {
                    val entrance = remember { Animatable(if (motion.allowsEffects) 0f else 1f) }
                    LaunchedEffect(motion) { entrance.animateTo(1f, motion.effects(250)) }
                    val cardMotion = modifier.graphicsLayer {
                        alpha = entrance.value
                        if (motion.allowsMovement) translationY = 5.dp.toPx() * (1f - entrance.value)
                    }
                    CoachCard(shown.copy, frame != null, onBack, onNext, onSkip, cardMotion)
                }
            }
        }
    }
}

private val RectConverter = TwoWayConverter<Rect, AnimationVector4D>(
    { AnimationVector4D(it.left, it.top, it.right, it.bottom) },
    { Rect(it.v1, it.v2, it.v3, it.v4) }
)

@Composable
private fun CoachLayout(frame: CoachFrame, card: @Composable (Modifier) -> Unit) {
    val layoutDirection = LocalLayoutDirection.current
    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val margin = 12.dp.toPx()
        val gap = 35.dp.toPx()
        val safe = frame.safe.deflate(margin).takeIf { it.width > 0f && it.height > 0f } ?: frame.safe
        val target = frame.target
        val cardArea = target?.let { availableCardArea(safe, it, gap, 186.dp.toPx(), layoutDirection) } ?: safe
        val width = minOf(308.dp.roundToPx(), cardArea.width.toInt().coerceAtLeast(1))
        val height = cardArea.height.toInt().coerceAtLeast(1)
        val placeable = subcompose("card") { card(Modifier) }.single().measure(
            Constraints(minWidth = width, maxWidth = width, maxHeight = height)
        )
        val anchor = target?.center ?: safe.center
        val nearestX = (anchor.x - placeable.width / 2f).coerceIn(cardArea.left, (cardArea.right - placeable.width).coerceAtLeast(cardArea.left))
        val nearestY = (anchor.y - placeable.height / 2f).coerceIn(cardArea.top, (cardArea.bottom - placeable.height).coerceAtLeast(cardArea.top))
        val cardBounds = Rect(nearestX, nearestY, nearestX + placeable.width, nearestY + placeable.height)
        val artwork = subcompose("artwork") { CoachArtwork(frame, cardBounds) }.single().measure(constraints)
        layout(constraints.maxWidth, constraints.maxHeight) {
            artwork.place(0, 0)
            placeable.place(nearestX.roundToInt(), nearestY.roundToInt())
        }
    }
}

private fun availableCardArea(safe: Rect, target: Rect, gap: Float, preferredHeight: Float, direction: LayoutDirection): Rect {
    val above = Rect(safe.left, safe.top, safe.right, minOf(target.top - gap, safe.bottom))
    val below = Rect(safe.left, maxOf(target.bottom + gap, safe.top), safe.right, safe.bottom)
    val left = Rect(safe.left, safe.top, minOf(target.left - gap, safe.right), safe.bottom)
    val right = Rect(maxOf(target.right + gap, safe.left), safe.top, safe.right, safe.bottom)
    val sides = if (direction == LayoutDirection.Ltr) listOf(right, left) else listOf(left, right)
    val vertical = listOf(above, below).sortedByDescending { it.height }
    return vertical.firstOrNull { it.height >= preferredHeight }
        ?: sides.firstOrNull { it.width >= preferredHeight && it.height >= preferredHeight }
        ?: (vertical + sides).filter { it.width > 0 && it.height > 0 }.maxByOrNull { it.width * it.height }
        ?: Rect(safe.left, safe.top, safe.right, safe.top)
}

@Composable
private fun CoachArtwork(frame: CoachFrame, card: Rect) {
    val theme = LocalFlowTheme.current
    val motion = LocalMotionConfig.current
    val target = frame.target
    val outline by animateValueAsState(
        target ?: Rect.Zero, RectConverter,
        animationSpec = motion.spatial(tween(220, easing = MotionEasings.SmoothOut)), label = "Coach spotlight"
    )
    val demo = remember { Animatable(1f) }
    LaunchedEffect(frame.copy, frame.hold, target != null, motion) {
        if (target != null && motion.allowsMovement) {
            repeat(if (frame.hold) 2 else 1) {
                demo.snapTo(0f)
                demo.animateTo(1f, tween(930, easing = MotionEasings.SmoothOut))
            }
        } else demo.snapTo(1f)
    }
    Canvas(Modifier.fillMaxSize()) {
        val scrim = Color.Black.copy(alpha = 0.37f)
        if (target == null) {
            drawRect(scrim)
            return@Canvas
        }
        val hole = target.inflate(4.dp.toPx())
        val movingHole = outline.inflate(4.dp.toPx())
        val radius = CornerRadius(13.dp.toPx())
        val cutout = Path().apply { addRoundRect(RoundRect(hole, radius)) }
        clipPath(cutout, ClipOp.Difference) {
            val movingCutout = Path().apply { addRoundRect(RoundRect(movingHole, radius)) }
            clipPath(movingCutout, ClipOp.Difference) { drawRect(scrim) }
        }
        val phase = demo.value
        val edge = if (theme.isDark) Color.White else Color.Black
        val outlineWidth = 1.dp.toPx()
        val accent = theme.accent
        drawRoundRect(edge.copy(alpha = 0.55f), movingHole.topLeft, movingHole.size, radius, style = Stroke(outlineWidth * 2.5f))
        drawRoundRect(accent, movingHole.topLeft, movingHole.size, radius, style = Stroke(outlineWidth))
        if (frame.hold && motion.allowsMovement && phase < 1f) {
            val pulse = movingHole.inflate(2.dp.toPx() + phase * 4.dp.toPx())
            drawRoundRect(accent.copy(alpha = 0.58f * (1f - phase)), pulse.topLeft, pulse.size, radius, style = Stroke(outlineWidth))
            val touchRadius = (4f + phase * 13f).dp.toPx()
            drawCircle(accent.copy(alpha = 0.48f * (1f - phase)), touchRadius, target.center, style = Stroke(1.5.dp.toPx()))
            drawCircle(accent.copy(alpha = 0.66f * (1f - phase)), 3.dp.toPx(), target.center)
        }
        drawCoachArrow(card, hole, edge, accent, phase)
    }
}

private fun DrawScope.drawCoachArrow(card: Rect, target: Rect, edge: Color, accent: Color, phase: Float) {
    if (card.width < 1f || card.height < 1f) return
    val inset = 7.dp.toPx()
    val edgePadding = 20.dp.toPx()
    val cardX = target.center.x.coerceIn(card.left + minOf(edgePadding, card.width / 2), card.right - minOf(edgePadding, card.width / 2))
    val cardY = target.center.y.coerceIn(card.top + minOf(edgePadding, card.height / 2), card.bottom - minOf(edgePadding, card.height / 2))
    val (start, tip, direction) = when {
        card.bottom <= target.top -> Triple(Offset(cardX, card.bottom), Offset(target.center.x, target.top - inset), Offset(0f, 1f))
        card.top >= target.bottom -> Triple(Offset(cardX, card.top), Offset(target.center.x, target.bottom + inset), Offset(0f, -1f))
        card.right <= target.left -> Triple(Offset(card.right, cardY), Offset(target.left - inset, target.center.y), Offset(1f, 0f))
        card.left >= target.right -> Triple(Offset(card.left, cardY), Offset(target.right + inset, target.center.y), Offset(-1f, 0f))
        else -> return
    }
    val lateral = Offset(-direction.y, direction.x)
    val startPoint = start + direction * 3.dp.toPx()
    val endPoint = tip - direction * ((1f - phase) * 5.dp.toPx())
    if ((endPoint - startPoint).getDistance() < 12.dp.toPx()) return
    val curve = Path().apply {
        moveTo(startPoint.x, startPoint.y)
        val first = startPoint + direction * 11.dp.toPx() + lateral * 9.dp.toPx()
        val second = endPoint - direction * 13.dp.toPx()
        cubicTo(first.x, first.y, second.x, second.y, endPoint.x, endPoint.y)
        val stem = endPoint - direction * 6.dp.toPx()
        val head = lateral * 4.dp.toPx()
        moveTo((stem + head).x, (stem + head).y)
        lineTo(endPoint.x, endPoint.y)
        lineTo((stem - head).x, (stem - head).y)
    }
    drawPath(curve, edge.copy(alpha = 0.58f), style = Stroke(2.7.dp.toPx(), cap = StrokeCap.Round))
    drawPath(curve, accent, style = Stroke(1.55.dp.toPx(), cap = StrokeCap.Round))
}

@Composable
private fun CoachCard(copy: CoachCopy, interactive: Boolean, onBack: (() -> Unit)?, onNext: () -> Unit, onSkip: () -> Unit, modifier: Modifier) {
    val theme = LocalFlowTheme.current
    val background = theme.surfaceSolid.copy(alpha = 1f)
    val primary = readableOn(theme.textPrimary, background)
    val secondary = readableOn(theme.textSecondary, background)
    val accent = readableOn(theme.accent, background)
    val title = stringResource(copy.title)
    val font = rememberFlowFontFamily("Lexend")
    Surface(
        modifier = modifier.semantics {
            if (interactive) {
                isTraversalGroup = true
                traversalIndex = -1f
                paneTitle = title
            } else hideFromAccessibility()
        }.then(if (interactive) Modifier.pointerInput(Unit) {
            // Only the card participates in hit testing. The Canvas leaves the original targets reachable.
            awaitPointerEventScope { while (true) awaitPointerEvent() }
        } else Modifier),
        shape = RoundedCornerShape(20.dp),
        color = background,
        shadowElevation = 5.dp
    ) {
        Column(Modifier.verticalScroll(rememberScrollState(), enabled = interactive).padding(horizontal = 14.dp, vertical = 5.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                if (copy.step > 0) {
                    Text(stringResource(R.string.guide_step_indicator, copy.step, copy.total), color = secondary, fontSize = scaledSp(11f), fontFamily = font)
                }
                CoachButton(R.string.guide_skip, secondary, interactive, onSkip)
            }
            Text(title, Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            }, color = primary, fontSize = scaledSp(16f), fontWeight = FontWeight.SemiBold, fontFamily = font)
            Text(stringResource(copy.description), Modifier.padding(top = 5.dp), color = secondary, fontSize = scaledSp(13f), fontFamily = font)
            if (copy.instruction != 0) {
                Text(stringResource(copy.instruction), Modifier.padding(top = 6.dp), color = secondary, fontSize = scaledSp(13f), fontFamily = font)
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) CoachButton(R.string.back, secondary, interactive, onBack)
                CoachButton(if (copy.step == 0) R.string.done else R.string.guide_next, accent, interactive, onNext)
            }
        }
    }
}

@Composable
internal fun GuideSkipButton(onSkip: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalFlowTheme.current
    val background = theme.surfaceSolid.copy(alpha = 1f)
    Surface(modifier, shape = RoundedCornerShape(20.dp), color = background, shadowElevation = 3.dp) {
        CoachButton(R.string.guide_skip, readableOn(theme.textSecondary, background), true, onSkip)
    }
}

@Composable
private fun CoachButton(@StringRes label: Int, color: Color, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
        Text(stringResource(label), color = color, fontSize = scaledSp(12f), fontWeight = FontWeight.Medium, fontFamily = rememberFlowFontFamily("Lexend"))
    }
}

private fun readableOn(foreground: Color, background: Color): Color =
    foreground.takeIf { RetroThemes.contrastRatio(it, background) >= 4.5f } ?: RetroThemes.bestOnColor(background)
