package com.flowmessage.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.repository.HapticController

internal val LocalInteractionFeedback = staticCompositionLocalOf<HapticController?> { null }

@Composable
fun ProvideInteractionFeedback(controller: HapticController, content: @Composable () -> Unit) {
    val bridge = remember(controller) {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                val action = when (hapticFeedbackType) {
                    HapticFeedbackType.LongPress -> HapticAction.LONG_PRESS
                    HapticFeedbackType.TextHandleMove -> HapticAction.TEXT_SELECTION
                    HapticFeedbackType.ToggleOn -> HapticAction.TOGGLE_ON
                    HapticFeedbackType.ToggleOff -> HapticAction.TOGGLE_OFF
                    HapticFeedbackType.Confirm -> HapticAction.SUCCESS
                    HapticFeedbackType.Reject -> HapticAction.GENERAL_ERROR
                    HapticFeedbackType.SegmentFrequentTick -> HapticAction.SLIDER_MOVEMENT
                    else -> HapticAction.RADIO_SELECTION
                }
                controller.feedback(action)
            }
        }
    }
    CompositionLocalProvider(
        LocalHapticFeedback provides bridge,
        LocalInteractionFeedback provides controller,
        content = content
    )
}
