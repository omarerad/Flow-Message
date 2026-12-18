package com.flowmessage.ui.components

import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowmessage.data.local.ReminderSchedule
import com.flowmessage.data.local.ReminderSource
import com.flowmessage.data.model.HapticAction
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.screens.settings.SegmentedTabPill
import com.flowmessage.ui.screens.settings.SegmentedTabRow
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.readableAccentText
import com.flowmessage.ui.theme.scaledSp

internal class ReminderPickerState(
    val source: ReminderSource,
    val title: String,
    initial: ReminderSchedule?,
    val format: (Long) -> String,
    val approximate: Boolean,
    val onConfirm: () -> Unit,
    val onOpenSettings: () -> Unit
) {
    var firstAt by mutableLongStateOf(initial?.firstAt ?: 0L)
    var count by mutableIntStateOf(initial?.count ?: 1)
    var interval by mutableIntStateOf(initial?.intervalMinutes ?: 15)
    var saving by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var showSettings by mutableStateOf(false)
    val schedule get() = ReminderSchedule(firstAt, count, interval)
}

@Composable
internal fun ReminderSourceCard(source: ReminderSource, full: Boolean = false, date: String? = null) {
    val theme = LocalFlowTheme.current
    ReminderInfoCard {
        Text(source.sender, color = theme.textPrimary, fontSize = scaledSp(15f), fontWeight = FontWeight.SemiBold)
        Text(source.body, color = theme.textSecondary, fontSize = scaledSp(14f),
            maxLines = if (full) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
        if (date != null) Text(date, color = theme.textMuted, fontSize = scaledSp(12f))
    }
}

@Composable
internal fun ReminderInfoCard(content: @Composable () -> Unit) {
    ThemedMaterial(
        modifier = Modifier.fillMaxWidth(),
        variant = MaterialVariant.SURFACE,
        shape = RoundedCornerShape(20.dp),
        allowLiquidGlass = true
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { content() }
    }
}

@Composable
internal fun ReminderPickerOptions(state: ReminderPickerState, open: (ScheduleStep) -> Unit) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val resources = LocalResources.current
    SchedulePresetRow(Icons.Outlined.Notifications, stringResource(R.string.reminder_times, state.count)) {
        feedback?.feedback(HapticAction.OPEN_SUBMENU)
        open(ScheduleStep.COUNT)
    }
    val repeated = state.count > 1
    val intervalLabel = if (repeated) "${stringResource(R.string.reminder_repeat_interval)} · ${reminderInterval(resources, state.interval)}" else stringResource(R.string.reminder_repeat_interval)
    SchedulePresetRow(Icons.Outlined.Schedule, intervalLabel, enabled = repeated) {
        feedback?.feedback(HapticAction.OPEN_SUBMENU)
        open(ScheduleStep.INTERVAL)
    }
    Spacer(Modifier.height(10.dp))
    ReminderInfoCard {
        Text(stringResource(R.string.reminder_summary), color = theme.textPrimary, fontSize = scaledSp(15f), fontWeight = FontWeight.SemiBold)
        Text(
            if (state.firstAt > 0) state.format(state.firstAt) else stringResource(R.string.schedule_pick_datetime),
            color = theme.textSecondary, fontSize = scaledSp(14f)
        )
        Text(reminderRepeat(resources, state.count, state.interval), color = theme.textSecondary, fontSize = scaledSp(14f))
        if (repeated && state.firstAt > 0) {
            Text(stringResource(R.string.reminder_final_at, state.format(state.schedule.timeOf(state.count - 1))),
                color = theme.textSecondary, fontSize = scaledSp(14f))
        }
    }
    if (state.approximate) {
        Text(stringResource(R.string.reminder_alarm_delay),
            color = theme.textSecondary, fontSize = scaledSp(13f), modifier = Modifier.padding(top = 8.dp))
    }
    state.error?.let {
        Text(it, color = theme.dangerColor, fontSize = scaledSp(13f), modifier = Modifier.padding(top = 8.dp))
    }
    if (state.showSettings) {
        TextButton(onClick = state.onOpenSettings) { Text(stringResource(R.string.reminder_open_notification_settings), color = theme.accent) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
        ReminderPrimaryButton(stringResource(R.string.reminder_set), enabled = state.firstAt > 0 && !state.saving, onClick = state.onConfirm)
    }
}

@Composable
internal fun ReminderPickerPage(state: ReminderPickerState, step: ScheduleStep, open: (ScheduleStep) -> Unit) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val resources = LocalResources.current
    val count = step == ScheduleStep.COUNT || step == ScheduleStep.CUSTOM_COUNT
    val custom = step == ScheduleStep.CUSTOM_COUNT || step == ScheduleStep.CUSTOM_INTERVAL
    val title = if (count) stringResource(R.string.reminder_count_label) else stringResource(R.string.reminder_repeat_interval)
    val options = if (count) listOf(1, 2, 3, 4, 5, 10) else listOf(5, 10, 15, 30, 60, 120, 360, 720, 1440)
    val icon = if (count) Icons.Outlined.Notifications else Icons.Outlined.Schedule

    fun select(value: Int) {
        feedback?.feedback(HapticAction.RADIO_SELECTION)
        if (count) state.count = value else state.interval = value
        open(ScheduleStep.PRESETS)
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
        val parent = if (!custom) ScheduleStep.PRESETS else if (count) ScheduleStep.COUNT else ScheduleStep.INTERVAL
        ReminderModalHeader(if (custom) stringResource(if (count) R.string.reminder_custom_count else R.string.reminder_custom_interval) else title) { open(parent) }
        Text(if (count) stringResource(R.string.reminder_pick_count) else stringResource(R.string.reminder_pick_interval),
            color = theme.textSecondary, fontSize = scaledSp(14f))
        if (custom) {
            val units = listOf(stringResource(R.string.time_minutes) to 1, stringResource(R.string.time_hours) to 60, stringResource(R.string.time_days) to 1440)
            var unit by remember {
                mutableIntStateOf(if (count) 0 else units.indexOfLast { state.interval % it.second == 0 })
            }
            var number by remember { mutableStateOf((if (count) state.count else state.interval / units[unit].second).toString()) }
            val max = if (count) 100 else ReminderSchedule.MAX_INTERVAL_MINUTES / units[unit].second
            val value = number.toIntOrNull()?.takeIf { it in 1..max }
            OutlinedTextField(
                value = number,
                onValueChange = { number = it },
                label = { Text(if (count) stringResource(R.string.reminder_occurrences) else stringResource(R.string.reminder_duration)) },
                supportingText = { Text(stringResource(R.string.reminder_enter_range, max)) },
                isError = number.isNotEmpty() && value == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = theme.accent, focusedLabelColor = theme.textPrimary),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            )
            if (!count) {
                SegmentedTabRow(Modifier.selectableGroup().padding(top = 8.dp)) {
                    units.forEachIndexed { index, option ->
                        SegmentedTabPill(option.first, unit == index, {
                            feedback?.feedback(HapticAction.RADIO_SELECTION)
                            unit = index
                        }, Modifier.weight(1f).semantics {
                            selected = unit == index
                            role = Role.RadioButton
                        })
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                ReminderPrimaryButton(stringResource(R.string.appearance_apply), enabled = value != null) {
                    value?.let { select(if (count) it else it * units[unit].second) }
                }
            }
        } else {
            options.forEach { value ->
                SchedulePresetRow(icon, if (count) countLabel(resources, value) else reminderInterval(resources, value)) { select(value) }
            }
            SchedulePresetRow(icon, stringResource(R.string.reminder_custom)) {
                feedback?.feedback(HapticAction.OPEN_SUBMENU)
                open(if (count) ScheduleStep.CUSTOM_COUNT else ScheduleStep.CUSTOM_INTERVAL)
            }
        }
    }
}

@Composable
internal fun ReminderModalHeader(title: String, onBack: () -> Unit) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val resources = LocalResources.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            feedback?.feedback(HapticAction.BACK_NAVIGATION)
            onBack()
        }) {
            AppIcon(Icons.AutoMirrored.Outlined.NavigateBefore, stringResource(R.string.back), tint = theme.textSecondary)
        }
        Text(title, color = theme.textPrimary, fontSize = scaledSp(20f), fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun ReminderPrimaryButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val theme = LocalFlowTheme.current
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = theme.accent,
            contentColor = theme.readableAccentText,
            disabledContainerColor = theme.hoverBg,
            disabledContentColor = theme.textMuted
        )
    ) { Text(label, fontWeight = FontWeight.Bold) }
}

private fun countLabel(resources: Resources, count: Int): String =
    if (count == 1) resources.getString(R.string.reminder_once) else resources.getString(R.string.reminder_times, count)

internal fun reminderRepeat(resources: Resources, count: Int, interval: Int): String =
    if (count == 1) resources.getString(R.string.reminder_one_time)
    else resources.getString(R.string.reminder_repeated_summary, count, reminderInterval(resources, interval))

internal fun reminderInterval(resources: Resources, minutes: Int): String = when {
    minutes % 1440 == 0 -> resources.getString(R.string.widget_relative_days, minutes / 1440)
    minutes % 60 == 0 -> resources.getString(R.string.widget_relative_hours, minutes / 60)
    else -> resources.getString(R.string.widget_relative_minutes, minutes)
}
