package com.flowmessage.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

object MotionEasings {
    val SmoothOut: Easing = CubicBezierEasing(0f, 0f, 0f, 1f)
    val EaseOut: Easing = SmoothOut
    val EaseInOut: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** Linear progression for shimmers and spinners */
    val Linear: Easing = LinearEasing
}

object MotionSprings {
    // Material 3 standard spatial springs. Tiny scale changes need a finer
    // threshold than Compose's default 0.01f (a row press moves just 0.015f).
    fun interactive(): SpringSpec<Float> =
        spring(dampingRatio = 0.9f, stiffness = 700f, visibilityThreshold = 0.0005f)

    fun <T> switchToggle(): SpringSpec<T> =
        spring(dampingRatio = 0.9f, stiffness = 700f)

    fun <T> settle(): SpringSpec<T> =
        spring(dampingRatio = 0.9f, stiffness = 300f)

    fun navSlide(): SpringSpec<IntOffset> =
        spring(
            dampingRatio = 0.9f,
            stiffness = 300f,
            visibilityThreshold = IntOffset.VisibilityThreshold
        )

    fun modalScale(): SpringSpec<Float> =
        spring(dampingRatio = 0.9f, stiffness = 300f, visibilityThreshold = 0.001f)

}

object MotionScales {
    /** Button active scale: noticeable tactile compression */
    const val BUTTON_PRESS: Float = 0.95f
    /** Row active scale: subtle indentation for list items */
    const val ROW_PRESS: Float = 0.985f
    /** Card / Bubble active scale */
    const val CARD_PRESS: Float = 0.97f
}

object ModalMotion {
    private const val SheetOpenDuration = 400
    private const val SheetCloseDuration = 280
    private const val DialogOpenDuration = 320
    private const val DialogCloseDuration = 230
    private const val MenuOpenDuration = 220
    private const val MenuCloseDuration = 170
    private const val DialogScale = 0.94f
    internal const val MenuScale = 0.95f

    // Material 3 standard easing keeps the travel visible before the surface settles.
    private fun <T> transform(duration: Int): FiniteAnimationSpec<T> =
        tween(duration, easing = MotionEasings.EaseInOut)

    internal fun menuTransform(opening: Boolean): FiniteAnimationSpec<Float> =
        transform(if (opening) MenuOpenDuration else MenuCloseDuration)

    internal fun <T> opacity(
        motion: MotionConfig,
        opening: Boolean,
        menu: Boolean = false
    ): FiniteAnimationSpec<T> {
        val duration = if (menu) {
            if (opening) MenuOpenDuration else MenuCloseDuration
        } else {
            if (opening) DialogOpenDuration else DialogCloseDuration
        }
        return if (motion.allowsMovement) transform(duration) else motion.effects(duration)
    }

    internal fun <T> sheetOpacity(motion: MotionConfig, opening: Boolean): FiniteAnimationSpec<T> {
        val duration = if (opening) SheetOpenDuration else SheetCloseDuration
        return if (motion.allowsMovement) transform(duration) else motion.effects(duration)
    }

    @Composable
    fun dialogEnter(): EnterTransition {
        val motion = LocalMotionConfig.current
        if (!motion.allowsEffects) return EnterTransition.None
        val fade = fadeIn(opacity(motion, opening = true))
        return if (motion.allowsMovement) fade + scaleIn(transform(DialogOpenDuration), DialogScale) else fade
    }

    @Composable
    fun dialogExit(): ExitTransition {
        val motion = LocalMotionConfig.current
        if (!motion.allowsEffects) return ExitTransition.None
        val fade = fadeOut(opacity(motion, opening = false))
        return if (motion.allowsMovement) fade + scaleOut(transform(DialogCloseDuration), DialogScale) else fade
    }

    @Composable
    fun menuEnter(transformOrigin: TransformOrigin): EnterTransition {
        val motion = LocalMotionConfig.current
        if (!motion.allowsEffects) return EnterTransition.None
        val fade = fadeIn(opacity(motion, opening = true, menu = true))
        return if (motion.allowsMovement) fade + scaleIn(menuTransform(true), MenuScale, transformOrigin) else fade
    }

    @Composable
    fun menuExit(transformOrigin: TransformOrigin): ExitTransition {
        val motion = LocalMotionConfig.current
        if (!motion.allowsEffects) return ExitTransition.None
        val fade = fadeOut(opacity(motion, opening = false, menu = true))
        return if (motion.allowsMovement) fade + scaleOut(menuTransform(false), MenuScale, transformOrigin) else fade
    }

    @Composable
    fun sheetEnter(fullTravel: Boolean = true): EnterTransition {
        val motion = LocalMotionConfig.current
        if (!motion.allowsEffects) return EnterTransition.None
        val fade = fadeIn(opacity(motion, opening = true))
        if (!motion.allowsMovement) return fade
        val shortTravel = with(LocalDensity.current) { 32.dp.roundToPx() }
        val slide = slideInVertically(transform(if (fullTravel) SheetOpenDuration else DialogOpenDuration)) {
            if (fullTravel) it else minOf(it / 4, shortTravel)
        }
        return if (fullTravel) slide else slide + fade
    }

    @Composable
    fun sheetExit(fullTravel: Boolean = true): ExitTransition {
        val motion = LocalMotionConfig.current
        if (!motion.allowsEffects) return ExitTransition.None
        val fade = fadeOut(opacity(motion, opening = false))
        if (!motion.allowsMovement) return fade
        val shortTravel = with(LocalDensity.current) { 32.dp.roundToPx() }
        val slide = slideOutVertically(transform(if (fullTravel) SheetCloseDuration else DialogCloseDuration)) {
            if (fullTravel) it else minOf(it / 4, shortTravel)
        }
        return if (fullTravel) slide else slide + fade
    }
}

// Inbox and chat move and crossfade together, including on Back.
private const val NavigationDuration = 350
private const val ChatDuration = 380
private val chatEasing = CubicBezierEasing(0.28f, 0f, 0.22f, 1f)
private val chatFade = tween<Float>(ChatDuration, easing = chatEasing)
private val chatSlide = tween<IntOffset>(ChatDuration, easing = chatEasing)
private val navigationEasing = MotionEasings.EaseInOut
private val navigationFade = tween<Float>(NavigationDuration, easing = navigationEasing)
private val navigationSlide = tween<IntOffset>(NavigationDuration, easing = navigationEasing)

internal fun MotionConfig.navigationEnter(travel: Int, forward: Boolean = true, inboxChat: Boolean = false): EnterTransition {
    if (!allowsEffects) return EnterTransition.None
    if (!allowsMovement) return fadeIn(effects(100))
    val fade = if (inboxChat) chatFade else navigationFade
    return fadeIn(fade) + slideInHorizontally(if (inboxChat) chatSlide else navigationSlide) {
        val distance = if (inboxChat) travel * 5 / 8 else travel
        if (forward) distance else -distance / 2
    }
}

internal fun MotionConfig.navigationExit(travel: Int, forward: Boolean = true, inboxChat: Boolean = false): ExitTransition {
    if (!allowsEffects) return ExitTransition.None
    if (!allowsMovement) return fadeOut(effects(100))
    val fade = if (inboxChat) chatFade else navigationFade
    return fadeOut(fade) + slideOutHorizontally(if (inboxChat) chatSlide else navigationSlide) {
        val distance = if (inboxChat) travel * 5 / 8 else travel
        if (forward) -distance / 2 else distance
    }
}
internal fun MotionConfig.contentEnter(scale: Float = 1f): EnterTransition {
    if (!allowsEffects) return EnterTransition.None
    val fade = fadeIn(defaultEffects())
    return if (allowsMovement && scale != 1f) {
        fade + scaleIn(initialScale = scale, animationSpec = MotionSprings.modalScale())
    } else fade
}

internal fun MotionConfig.contentExit(scale: Float = 1f): ExitTransition {
    if (!allowsEffects) return ExitTransition.None
    val fade = fadeOut(fastEffects())
    return if (allowsMovement && scale != 1f) {
        fade + scaleOut(targetScale = scale, animationSpec = MotionSprings.modalScale())
    } else fade
}

internal fun MotionConfig.contentSwap(scale: Float = 1f, animateSize: Boolean = true) =
    ContentTransform(
        targetContentEnter = contentEnter(scale),
        initialContentExit = contentExit(),
        sizeTransform = if (allowsMovement && animateSize) SizeTransform { _, _ -> MotionSprings.settle() } else null
    )

internal fun MotionConfig.expandEnter() = contentEnter() +
    if (allowsMovement) expandVertically(MotionSprings.settle()) else EnterTransition.None

internal fun MotionConfig.expandExit() = contentExit() +
    if (allowsMovement) shrinkVertically(MotionSprings.settle()) else ExitTransition.None

internal fun MotionConfig.revealEnter() = contentEnter() +
    if (allowsMovement) expandHorizontally(MotionSprings.settle()) else EnterTransition.None

internal fun MotionConfig.revealExit() = contentExit() +
    if (allowsMovement) shrinkHorizontally(MotionSprings.settle()) else ExitTransition.None

@Composable
internal fun rememberLoadingPulse(loading: Boolean): State<Float>? {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    if (!loading || !LocalMotionConfig.current.allowsMovement ||
        !lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    ) return null

    return rememberInfiniteTransition(label = "loadingPulse").animateFloat(
        initialValue = 0.4f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750, easing = MotionEasings.EaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "loadingAlpha"
    )
}

internal fun LazyItemScope.motionItem(motion: MotionConfig): Modifier =
    if (!motion.allowsMovement) Modifier else Modifier.animateItem(
        fadeInSpec = null,
        fadeOutSpec = null,
        placementSpec = MotionSprings.navSlide()
    )

private const val ListItemExitDurationMillis = 180
private const val ListItemExitStaggerMillis = 5
private const val ListItemExitMaxStaggerIndex = 7
internal const val MaxListItemExitDurationMillis =
    ListItemExitDurationMillis + ListItemExitStaggerMillis * ListItemExitMaxStaggerIndex

internal fun LazyItemScope.removableListItem(
    motion: MotionConfig,
    viewportIndex: Int,
    stagger: Boolean,
    animatePlacement: Boolean = true
): Modifier = if (!motion.allowsMovement) Modifier else Modifier.animateItem(
    fadeInSpec = null,
    fadeOutSpec = tween(
        durationMillis = ListItemExitDurationMillis,
        easing = MotionEasings.EaseInOut,
        delayMillis = if (stagger) {
            viewportIndex.coerceIn(0, ListItemExitMaxStaggerIndex) * ListItemExitStaggerMillis
        } else 0
    ),
    placementSpec = if (animatePlacement) MotionSprings.navSlide() else null
)

/**
 * Standard Long-Press Activation Delay (450ms)
 */
const val LONG_PRESS_DELAY_MS: Long = 450L
