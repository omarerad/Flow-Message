package com.flowmessage.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberMotionPullToRefreshState(): PullToRefreshState {
    val policy = rememberUpdatedState(LocalMotionConfig.current)
    return remember {
        object : PullToRefreshState {
            private val distance = Animatable(0f)

            override val distanceFraction: Float get() = distance.value
            override val isAnimating: Boolean get() = distance.isRunning

            override suspend fun snapTo(targetValue: Float) {
                distance.snapTo(targetValue)
            }

            override suspend fun animateToThreshold() {
                distance.animateTo(1f, policy.value.spatial(MotionSprings.settle()))
            }

            override suspend fun animateToHidden() {
                distance.animateTo(0f, policy.value.spatial(MotionSprings.settle()))
            }
        }
    }
}
