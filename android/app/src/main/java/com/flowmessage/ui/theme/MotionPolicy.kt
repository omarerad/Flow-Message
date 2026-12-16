package com.flowmessage.ui.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

enum class MotionMode { NORMAL, REDUCED, NONE }

@Immutable
data class MotionConfig(val mode: MotionMode = MotionMode.NORMAL) {
    val allowsMovement: Boolean get() = mode == MotionMode.NORMAL
    val allowsEffects: Boolean get() = mode != MotionMode.NONE

    fun <T> fastEffects(): FiniteAnimationSpec<T> = effects(130)
    fun <T> defaultEffects(): FiniteAnimationSpec<T> = effects(190)
    fun effectDuration(durationMillis: Int): Int =
        when (mode) {
            MotionMode.NORMAL -> durationMillis
            MotionMode.REDUCED -> minOf(durationMillis, 100)
            MotionMode.NONE -> 0
        }

    fun <T> effects(durationMillis: Int): FiniteAnimationSpec<T> =
        when (mode) {
            MotionMode.NORMAL -> tween(durationMillis, easing = MotionEasings.SmoothOut)
            MotionMode.REDUCED -> tween(effectDuration(durationMillis), easing = MotionEasings.EaseOut)
            MotionMode.NONE -> snap()
        }

    fun <T> spatial(normal: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
        if (allowsMovement) normal else snap()

    fun pressScale(scale: Float): Float = if (allowsMovement) scale else 1f
}

val LocalMotionConfig = compositionLocalOf { MotionConfig() }

private fun ContentResolver.systemAllowsMotion(): Boolean =
    Settings.Global.getFloat(this, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

private fun resolveMotionConfig(
    animationsEnabled: Boolean,
    reduceMotion: Boolean,
    systemEnabled: Boolean
): MotionConfig = MotionConfig(
    when {
        !animationsEnabled || !systemEnabled -> MotionMode.NONE
        reduceMotion -> MotionMode.REDUCED
        else -> MotionMode.NORMAL
    }
)

@Composable
internal fun rememberMotionConfig(animationsEnabled: Boolean, reduceMotion: Boolean): MotionConfig {
    val resolver = LocalContext.current.contentResolver
    var systemEnabled by remember(resolver) { mutableStateOf(resolver.systemAllowsMotion()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemEnabled = resolver.systemAllowsMotion()
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer
        )
        systemEnabled = resolver.systemAllowsMotion()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        systemEnabled = resolver.systemAllowsMotion()
    }

    return remember(animationsEnabled, reduceMotion, systemEnabled) {
        resolveMotionConfig(animationsEnabled, reduceMotion, systemEnabled)
    }
}
