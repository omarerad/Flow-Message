package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.HapticCategory
import com.flowmessage.data.model.HapticConfig
import com.flowmessage.data.model.HapticStyle
import com.flowmessage.ui.components.LocalInteractionFeedback
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.scaledSp

@Composable
internal fun HapticStyleModal(
    visible: Boolean,
    selectedStyle: HapticStyle,
    onSelect: (HapticStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val cardHeight = SettingsDimensions.CompactBannerHeight *
        LocalDensity.current.fontScale.coerceAtLeast(1f)
    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.haptic_feedback_style),
        subtitle = stringResource(R.string.haptic_choose_style),
        onDismiss = {
            feedback?.feedback(HapticAction.MODAL_CLOSE)
            onDismiss()
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            items(HapticStyle.entries, key = { it.name }) { style ->
                val (description, tint) = when (style) {
                    HapticStyle.NATIVE -> "Uses native Android haptic feedback." to Color(0xFF5C91F2)
                    HapticStyle.PIXEL -> "Gentle, subtle and precise vibration patterns." to Color(0xFF39A997)
                    HapticStyle.NOTHING -> "Android clicks and ticks for taps, swipes, and other gestures." to Color(0xFF9B73E6)
                    HapticStyle.CUSTOM -> "User-configurable intensity, duration and patterns for individual interactions." to Color(0xFFE39453)
                }
                val ink = if (theme.isMonochrome) theme.accent else tint
                SettingsSelectionCard(
                    title = stringResource(style.labelRes),
                    description = description,
                    isSelected = style == selectedStyle,
                    showSelectedBorder = true,
                    minHeight = cardHeight,
                    descriptionMaxLines = 3,
                    bannerColor = lerp(theme.surfaceSolid, ink, if (theme.isDark) 0.11f else 0.08f),
                    hasPreview = true,
                    badge = if (style == HapticStyle.NATIVE) "Default style" else null,
                    onClick = { onSelect(style) }
                ) {
                    HapticStyleBannerArtwork(
                        style = style,
                        color = ink,
                        modifier = Modifier.width(104.dp).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
internal fun CustomHapticModal(
    visible: Boolean,
    settings: AppSettings,
    onSave: (Map<String, HapticConfig>) -> Unit,
    onDismiss: () -> Unit
) {
    val feedback = LocalInteractionFeedback.current
    val motion = LocalMotionConfig.current
    val categoryListState = rememberLazyListState()
    val actions = remember { HapticAction.entries.filter { it.hasInteraction }.groupBy { it.category } }
    var category by remember { mutableStateOf<HapticCategory?>(null) }
    var draft by remember { mutableStateOf(settings.customHaptics) }
    LaunchedEffect(visible) {
        if (visible) {
            category = null
            draft = settings.customHaptics
            categoryListState.scrollToItem(0)
        }
    }

    SettingsSelectionModal(
        visible = visible,
        title = stringResource(category?.labelRes ?: R.string.haptic_custom_title),
        subtitle = if (category == null) "Customize vibration for individual FlowMessage interactions." else "",
        fixedHeight = true,
        onNavigateBack = if (category != null) {
            {
                feedback?.feedback(HapticAction.BACK_NAVIGATION)
                category = null
            }
        } else null,
        onDismiss = {
            feedback?.feedback(HapticAction.MODAL_CLOSE)
            onDismiss()
        }
    ) {
        Crossfade(
            targetState = category,
            modifier = Modifier.weight(1f),
            animationSpec = motion.fastEffects(),
            label = "Haptic settings page"
        ) { page ->
            if (page == null) {
                LazyColumn(
                    state = categoryListState,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(HapticCategory.entries, key = { it.name }) { item ->
                        SettingsGroupCard(contentPadding = PaddingValues(0.dp)) {
                            SettingsRow(
                                title = stringResource(item.labelRes),
                                showDivider = false,
                                feedbackAction = HapticAction.OPEN_SUBMENU,
                                onClick = { category = item }
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(actions.getValue(page), key = { it.name }) { action ->
                        HapticActionCard(
                            action = action,
                            config = (draft[action.name] ?: action.customDefault).normalized(),
                            masterEnabled = settings.hapticEnabled,
                            onChange = { draft = draft + (action.name to it) }
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = LocalFlowTheme.current.border)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val currentCategory = category
            TextButton(onClick = {
                feedback?.feedback(HapticAction.BUTTON_TAP)
                draft = if (currentCategory == null) emptyMap()
                else draft - actions.getValue(currentCategory).map { it.name }.toSet()
            }) { Text(if (currentCategory == null) "Reset All" else "Reset Category") }
            TextButton(onClick = {
                feedback?.feedback(HapticAction.BUTTON_TAP)
                onSave(draft)
            }) { Text(stringResource(R.string.haptic_save_preferences)) }
        }
    }
}

@Composable
private fun HapticActionCard(
    action: HapticAction,
    config: HapticConfig,
    masterEnabled: Boolean,
    onChange: (HapticConfig) -> Unit
) {
    val feedback = LocalInteractionFeedback.current
    var advanced by rememberSaveable { mutableStateOf(false) }
    SettingsGroupCard(contentPadding = PaddingValues(vertical = 4.dp)) {
        SettingsRow(
            title = stringResource(action.labelRes),
            type = SettingsRowType.TOGGLE,
            isEnabled = config.enabled,
            onToggle = { onChange(config.copy(enabled = it)) }
        )
        HapticSlider(stringResource(R.string.haptic_intensity), "%", config.intensity, 0..100) { onChange(config.copy(intensity = it)) }
        HapticSlider(stringResource(R.string.haptic_duration), " ms", config.durationMs, 5..200) { onChange(config.copy(durationMs = it)) }
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(
                enabled = masterEnabled && config.enabled && config.intensity > 0,
                onClick = { feedback?.preview(action, config) }
            ) { Text(stringResource(R.string.haptic_test_vibration)) }
            TextButton(onClick = {
                feedback?.feedback(if (advanced) HapticAction.COLLAPSE_SECTION else HapticAction.EXPAND_SECTION)
                advanced = !advanced
            }) { Text(if (advanced) stringResource(R.string.haptic_hide_pattern) else stringResource(R.string.haptic_advanced_pattern)) }
        }
        if (advanced) {
            val label = when (config.pulseCount) {
                1 -> stringResource(R.string.haptic_single_pulse)
                2 -> stringResource(R.string.haptic_double_pulse)
                3 -> stringResource(R.string.haptic_multiple_pulses)
                else -> stringResource(R.string.haptic_action_default)
            }
            SettingsRow(
                title = stringResource(R.string.haptic_pulse_pattern), value = label, type = SettingsRowType.VALUE,
                feedbackAction = HapticAction.DROPDOWN_SELECTION,
                onClick = { onChange(config.copy(pulseCount = (config.pulseCount + 1) % 4)) }
            )
            if (config.pulseCount > 1 || (config.pulseCount == 0 && action.pattern.shares.size > 1)) {
                HapticSlider(stringResource(R.string.haptic_pulse_delay), " ms",
                    config.gapMs ?: action.pattern.gapMs.takeIf { it > 0 } ?: 45, 0..100) {
                    onChange(config.copy(gapMs = it))
                }
            }
        }
    }
}

@Composable
private fun HapticSlider(label: String, unit: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    Text(
        text = label,
        modifier = Modifier.padding(start = 20.dp, top = 4.dp),
        color = theme.textPrimary,
        fontSize = scaledSp(13f)
    )
    SettingsStepSlider(
        label = label,
        value = value,
        range = range,
        unit = unit,
        modifier = Modifier.padding(horizontal = 8.dp),
        thumbMinWidth = if (unit == "%") 52.dp else 64.dp,
        onValueChange = { next ->
            if (next != value) {
                feedback?.feedback(if (next == range.first || next == range.last) {
                    HapticAction.SLIDER_LIMIT
                } else HapticAction.SLIDER_MOVEMENT)
                onChange(next)
            }
        }
    )
}
