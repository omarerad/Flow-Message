package com.flowmessage.ui.components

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
    SchedulePresetRow(Icons.Outlined.Notifications, "Reminder count · ${countLabel(state.count)}") {
        feedback?.feedback(HapticAction.OPEN_SUBMENU)
        open(ScheduleStep.COUNT)
    }
    val repeated = state.count > 1
    val intervalLabel = if (repeated) "Repeat interval · ${reminderInterval(state.interval)}" else "Repeat interval"
    SchedulePresetRow(Icons.Outlined.Schedule, intervalLabel, enabled = repeated) {
        feedback?.feedback(HapticAction.OPEN_SUBMENU)
        open(ScheduleStep.INTERVAL)
    }
    Spacer(Modifier.height(10.dp))
    ReminderInfoCard {
        Text("Reminder summary", color = theme.textPrimary, fontSize = scaledSp(15f), fontWeight = FontWeight.SemiBold)
        Text(
            if (state.firstAt > 0) state.format(state.firstAt) else "Choose a date and time",
            color = theme.textSecondary, fontSize = scaledSp(14f)
        )
        Text(reminderRepeat(state.count, state.interval), color = theme.textSecondary, fontSize = scaledSp(14f))
        if (repeated && state.firstAt > 0) {
            Text("Final reminder: ${state.format(state.schedule.timeOf(state.count - 1))}",
                color = theme.textSecondary, fontSize = scaledSp(14f))
        }
    }
    if (state.approximate) {
        Text("Android may delay reminders when exact alarm access is unavailable.",
            color = theme.textSecondary, fontSize = scaledSp(13f), modifier = Modifier.padding(top = 8.dp))
    }
    state.error?.let {
        Text(it, color = theme.dangerColor, fontSize = scaledSp(13f), modifier = Modifier.padding(top = 8.dp))
    }
    if (state.showSettings) {
        TextButton(onClick = state.onOpenSettings) { Text("Open notification settings", color = theme.accent) }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
        ReminderPrimaryButton("Set reminder", enabled = state.firstAt > 0 && !state.saving, onClick = state.onConfirm)
    }
}

@Composable
internal fun ReminderPickerPage(state: ReminderPickerState, step: ScheduleStep, open: (ScheduleStep) -> Unit) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val count = step == ScheduleStep.COUNT || step == ScheduleStep.CUSTOM_COUNT
    val custom = step == ScheduleStep.CUSTOM_COUNT || step == ScheduleStep.CUSTOM_INTERVAL
    val title = if (count) "Reminder count" else "Repeat interval"
    val options = if (count) listOf(1, 2, 3, 4, 5, 10) else listOf(5, 10, 15, 30, 60, 120, 360, 720, 1440)
    val icon = if (count) Icons.Outlined.Notifications else Icons.Outlined.Schedule

    fun select(value: Int) {
        feedback?.feedback(HapticAction.RADIO_SELECTION)
        if (count) state.count = value else state.interval = value
        open(ScheduleStep.PRESETS)
    }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
        val parent = if (!custom) ScheduleStep.PRESETS else if (count) ScheduleStep.COUNT else ScheduleStep.INTERVAL
        ReminderModalHeader(if (custom) "Custom ${title.lowercase()}" else title) { open(parent) }
        Text(if (count) "Choose how many times you want to be reminded." else "Choose the time between each reminder.",
            color = theme.textSecondary, fontSize = scaledSp(14f))
        if (custom) {
            val units = listOf("Minutes" to 1, "Hours" to 60, "Days" to 1440)
            var unit by remember {
                mutableIntStateOf(if (count) 0 else units.indexOfLast { state.interval % it.second == 0 })
            }
            var number by remember { mutableStateOf((if (count) state.count else state.interval / units[unit].second).toString()) }
            val max = if (count) 100 else ReminderSchedule.MAX_INTERVAL_MINUTES / units[unit].second
            val value = number.toIntOrNull()?.takeIf { it in 1..max }
            OutlinedTextField(
                value = number,
                onValueChange = { number = it },
                label = { Text(if (count) "Occurrences" else "Duration") },
                supportingText = { Text("Enter a whole number from 1 to $max") },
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
                ReminderPrimaryButton("Apply", enabled = value != null) {
                    value?.let { select(if (count) it else it * units[unit].second) }
                }
            }
        } else {
            options.forEach { value ->
                SchedulePresetRow(icon, if (count) countLabel(value) else reminderInterval(value)) { select(value) }
            }
            SchedulePresetRow(icon, "Custom") {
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = {
            feedback?.feedback(HapticAction.BACK_NAVIGATION)
            onBack()
        }) {
            AppIcon(Icons.AutoMirrored.Outlined.NavigateBefore, "Back", tint = theme.textSecondary)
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

private fun countLabel(count: Int) = if (count == 1) "Once" else "$count times"

internal fun reminderRepeat(count: Int, interval: Int) =
    if (count == 1) "One-time reminder" else "$count reminders · Every ${reminderInterval(interval)}"

internal fun reminderInterval(minutes: Int): String {
    val (value, unit) = when {
        minutes % 1440 == 0 -> minutes / 1440 to "day"
        minutes % 60 == 0 -> minutes / 60 to "hour"
        else -> minutes to "minute"
    }
    return "$value $unit" + if (value == 1) "" else "s"
}
