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
    val ModalOpen: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val ModalClose: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
}

object MotionSprings {
    /** Snappy interactive release for buttons and rows */
    fun <T> interactive(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.65f, stiffness = 260f, visibilityThreshold = visibilityThreshold)

    /** Strict settle without overshoot */
    fun <T> settle(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.95f, stiffness = 300f, visibilityThreshold = visibilityThreshold)

    /** Responsive spring for switch thumbs */
    fun <T> switchToggle(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.68f, stiffness = 280f, visibilityThreshold = visibilityThreshold)

    /** Fluid critically-damped horizontal slide for screen navigation */
    fun navSlide(): SpringSpec<IntOffset> =
        spring(
            dampingRatio = 0.92f,
            stiffness = 380f,
            visibilityThreshold = IntOffset.VisibilityThreshold
        )

    /** Small, quickly damped scale for content changing state */
    fun modalScale(): SpringSpec<Float> =
        spring(dampingRatio = 0.82f, stiffness = 460f, visibilityThreshold = 0.001f)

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
    const val OPEN_DURATION = 260
    const val CLOSE_DURATION = 180
    const val MENU_OPEN_DURATION = 160
    const val MENU_CLOSE_DURATION = 120
    private const val DialogOpenDuration = 220
    private const val DialogCloseDuration = 150
    private const val DialogScale = 0.96f
    const val MENU_SCALE_FROM = 0.97f

    @Composable
    private fun surfaceFade(duration: Int): EnterTransition =
        fadeIn(tween(duration, easing = MotionEasings.EaseOut))

    @Composable
    fun dialogEnter(): EnterTransition = when (LocalMotionConfig.current.mode) {
        MotionMode.NONE -> EnterTransition.None
        MotionMode.REDUCED -> fadeIn(tween(130, easing = MotionEasings.EaseOut))
        MotionMode.NORMAL -> surfaceFade(150) +
            scaleIn(
                initialScale = DialogScale,
                animationSpec = tween(DialogOpenDuration, easing = MotionEasings.ModalOpen)
            )
    }

    @Composable
    fun dialogExit(): ExitTransition = when (LocalMotionConfig.current.mode) {
        MotionMode.NONE -> ExitTransition.None
        MotionMode.REDUCED -> fadeOut(tween(110, easing = MotionEasings.EaseOut))
        MotionMode.NORMAL -> fadeOut(tween(DialogCloseDuration, easing = MotionEasings.ModalClose)) +
            scaleOut(
                targetScale = DialogScale,
                animationSpec = tween(DialogCloseDuration, easing = MotionEasings.ModalClose)
            )
    }

    @Composable
    fun menuEnter(transformOrigin: TransformOrigin): EnterTransition = when (LocalMotionConfig.current.mode) {
        MotionMode.NONE -> EnterTransition.None
        MotionMode.REDUCED -> fadeIn(tween(120, easing = MotionEasings.EaseOut))
        MotionMode.NORMAL -> surfaceFade(MENU_OPEN_DURATION) +
            scaleIn(
                initialScale = MENU_SCALE_FROM,
                transformOrigin = transformOrigin,
                animationSpec = tween(MENU_OPEN_DURATION, easing = MotionEasings.ModalOpen)
            )
    }

    @Composable
    fun menuExit(transformOrigin: TransformOrigin): ExitTransition = when (LocalMotionConfig.current.mode) {
        MotionMode.NONE -> ExitTransition.None
        MotionMode.REDUCED -> fadeOut(tween(100, easing = MotionEasings.EaseOut))
        MotionMode.NORMAL -> fadeOut(tween(MENU_CLOSE_DURATION, easing = MotionEasings.ModalClose)) +
            scaleOut(
                targetScale = MENU_SCALE_FROM,
                transformOrigin = transformOrigin,
                animationSpec = tween(MENU_CLOSE_DURATION, easing = MotionEasings.ModalClose)
            )
    }

    @Composable
    fun sheetEnter(fullTravel: Boolean = true): EnterTransition {
        val shortTravel = with(LocalDensity.current) { 24.dp.roundToPx() }
        return when (LocalMotionConfig.current.mode) {
            MotionMode.NONE -> EnterTransition.None
            MotionMode.REDUCED -> fadeIn(tween(100, easing = MotionEasings.EaseOut))
            MotionMode.NORMAL -> slideInVertically(
                initialOffsetY = { if (fullTravel) it else minOf(it / 5, shortTravel) },
                animationSpec = tween(if (fullTravel) OPEN_DURATION else 200, easing = MotionEasings.ModalOpen)
            ) + if (fullTravel) EnterTransition.None else surfaceFade(150)
        }
    }

    @Composable
    fun sheetExit(fullTravel: Boolean = true): ExitTransition {
        val shortTravel = with(LocalDensity.current) { 24.dp.roundToPx() }
        return when (LocalMotionConfig.current.mode) {
            MotionMode.NONE -> ExitTransition.None
            MotionMode.REDUCED -> fadeOut(tween(90, easing = MotionEasings.EaseOut))
            MotionMode.NORMAL -> slideOutVertically(
                targetOffsetY = { if (fullTravel) it else minOf(it / 5, shortTravel) },
                animationSpec = tween(CLOSE_DURATION, easing = MotionEasings.ModalClose)
            ) + if (fullTravel) ExitTransition.None else fadeOut(tween(120, easing = MotionEasings.ModalClose))
        }
    }
}

private const val NavigationEnterDelay = 55

internal fun MotionConfig.navigationEnter(travel: Int, forward: Boolean = true): EnterTransition {
    if (!allowsEffects) return EnterTransition.None
    if (!allowsMovement) return fadeIn(fastEffects())
    // Keep the time spent blending two full destinations short.
    val fade = fadeIn(tween(125, delayMillis = NavigationEnterDelay, easing = MotionEasings.EaseOut))
    return if (forward) {
        fade + slideInHorizontally(
            tween(170, delayMillis = NavigationEnterDelay, easing = MotionEasings.EaseInOut)
        ) { travel }
    } else fade
}

internal fun MotionConfig.navigationExit(travel: Int, forward: Boolean = true): ExitTransition {
    if (!allowsEffects) return ExitTransition.None
    if (!allowsMovement) return fadeOut(fastEffects())
    val fade = fadeOut(tween(100, easing = MotionEasings.EaseInOut))
    return if (forward) fade else {
        fade + slideOutHorizontally(tween(135, easing = MotionEasings.EaseInOut)) { travel }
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
        fade + scaleOut(targetScale = scale, animationSpec = fastEffects())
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
    if (allowsMovement) shrinkVertically(fastEffects()) else ExitTransition.None

internal fun MotionConfig.revealEnter() = contentEnter() +
    if (allowsMovement) expandHorizontally(MotionSprings.settle()) else EnterTransition.None

internal fun MotionConfig.revealExit() = contentExit() +
    if (allowsMovement) shrinkHorizontally(fastEffects()) else ExitTransition.None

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

internal fun LazyItemScope.removableListItem(
    motion: MotionConfig,
    viewportIndex: Int,
    stagger: Boolean,
    animatePlacement: Boolean = true
): Modifier = if (!motion.allowsMovement) Modifier else Modifier.animateItem(
    fadeInSpec = null,
    fadeOutSpec = tween(
        durationMillis = 110,
        delayMillis = if (stagger) viewportIndex.coerceIn(0, 7) * 15 else 0
    ),
    placementSpec = if (animatePlacement) MotionSprings.navSlide() else null
)

/**
 * Standard Long-Press Activation Delay (450ms)
 */
const val LONG_PRESS_DELAY_MS: Long = 450L
