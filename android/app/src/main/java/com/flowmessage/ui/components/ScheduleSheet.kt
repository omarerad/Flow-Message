package com.flowmessage.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import android.content.res.Resources
import com.flowmessage.R
import com.flowmessage.ui.theme.contentSwap
import com.flowmessage.ui.theme.LocalMotionConfig
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.OverlayScrim
import com.flowmessage.ui.theme.OverlaySheet
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.ui.theme.readableAccentText
import com.flowmessage.data.model.HapticAction
import com.flowmessage.util.DateFormatter
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.flow.drop

private data class SchedulePreset(
    val label: String,
    val timestampMs: Long,
    val isNight: Boolean
)

internal enum class ScheduleStep {
    PRESETS,
    DATE,
    TIME, COUNT, CUSTOM_COUNT, INTERVAL, CUSTOM_INTERVAL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onSchedule: (Long) -> Unit,
    use24HourTime: Boolean = false,
    initialTimestamp: Long? = null,
    reminder: ReminderPickerState? = null,
    onHidden: (() -> Unit)? = null
) {
    val theme = LocalFlowTheme.current
    val accentContent = if (reminder != null) theme.readableAccentText else theme.accentText
    val haptic = LocalHapticFeedback.current
    val feedback = LocalInteractionFeedback.current
    fun selectValue() {
        if (reminder == null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        else feedback?.feedback(HapticAction.DATE_FILTER_TICK)
    }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var step by remember { mutableStateOf(ScheduleStep.PRESETS) }
    var choosingYear by remember { mutableStateOf(false) }
    var lastTimestamp by remember { mutableStateOf(initialTimestamp) }
    if (visible) SideEffect { lastTimestamp = initialTimestamp }
    val displayedTimestamp = if (visible) initialTimestamp else lastTimestamp
    var selectedDateMillis by remember(displayedTimestamp) {
        val initial = displayedTimestamp?.takeIf { it > System.currentTimeMillis() }
            ?: (System.currentTimeMillis() + 60 * 60 * 1000L)
        mutableStateOf(initial)
    }
    var pastTimeError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(visible) {
        if (visible) {
            step = ScheduleStep.PRESETS
            choosingYear = false
            pastTimeError = null
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    val timezoneLabel = remember { DateFormatter.getTimezoneOffsetString() }
    val resources = LocalResources.current
    val presets = remember(use24HourTime, visible, resources) { buildSchedulePresets(resources, use24HourTime) }

    BackHandler(enabled = visible) {
        when (step) {
            ScheduleStep.TIME -> {
                pastTimeError = null
                step = ScheduleStep.DATE
            }
            ScheduleStep.DATE -> {
                pastTimeError = null
                if (choosingYear) choosingYear = false else step = ScheduleStep.PRESETS
            }
            ScheduleStep.PRESETS -> onDismiss()
            ScheduleStep.CUSTOM_COUNT -> step = ScheduleStep.COUNT
            ScheduleStep.CUSTOM_INTERVAL -> step = ScheduleStep.INTERVAL
            ScheduleStep.COUNT, ScheduleStep.INTERVAL -> step = ScheduleStep.PRESETS
        }
    }

    ScheduleModal(visible, onDismiss, onHidden) {
        val motion = LocalMotionConfig.current
        AnimatedContent(
            targetState = step,
            transitionSpec = { motion.contentSwap(animateSize = false) },
            label = "scheduleStep"
        ) { currentStep ->
            when (currentStep) {
                ScheduleStep.PRESETS -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (reminder != null) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                            .padding(horizontal = 22.dp)
                    ) {
                        Text(
                            text = reminder?.title ?: stringResource(R.string.schedule_message_title),
                            color = theme.textPrimary,
                            fontSize = scaledSp(20f),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = timezoneLabel,
                            color = theme.textSecondary,
                            fontSize = scaledSp(13f),
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (reminder != null) ReminderSourceCard(reminder.source)
                        else Text(
                            text = stringResource(R.string.schedule_keep_phone_online),
                            color = theme.textSecondary,
                            fontSize = scaledSp(13f),
                            lineHeight = scaledSp(18f)
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        presets.forEach { preset ->
                            SchedulePresetRow(
                                icon = if (preset.isNight) Icons.Outlined.DarkMode else Icons.Outlined.WbSunny,
                                label = preset.label,
                                onClick = {
                                    if (reminder == null) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onSchedule(preset.timestampMs)
                                        onDismiss()
                                    } else {
                                        selectValue()
                                        reminder.firstAt = preset.timestampMs
                                        selectedDateMillis = preset.timestampMs
                                    }
                                }
                            )
                        }

                        SchedulePresetRow(
                            icon = Icons.Outlined.CalendarMonth,
                            label = stringResource(R.string.schedule_pick_datetime),
                            onClick = {
                                selectValue()
                                pastTimeError = null
                                step = ScheduleStep.DATE
                            }
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        if (reminder != null) ReminderPickerOptions(reminder) { step = it }
                        else Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onDismiss) {
                                Text(
                                    text = stringResource(R.string.cancel),
                                    color = if (theme.isMonochrome) theme.textSecondary else theme.accent,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = scaledSp(14f)
                                )
                            }
                        }
                    }
                }

                ScheduleStep.DATE -> {
                    val today = remember { LocalDate.now() }
                    var pickedDate by remember(selectedDateMillis) {
                        val localCal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
                        mutableStateOf(LocalDate.of(
                            localCal.get(Calendar.YEAR), localCal.get(Calendar.MONTH) + 1, localCal.get(Calendar.DAY_OF_MONTH)
                        ).coerceAtLeast(today))
                    }
                    val backToPresets: () -> Unit = {
                        choosingYear = false
                        step = ScheduleStep.PRESETS
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = backToPresets) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                                    contentDescription = stringResource(R.string.back),
                                    tint = theme.textPrimary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.schedule_pick_date),
                                    color = theme.textPrimary,
                                    fontSize = scaledSp(20f),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = timezoneLabel,
                                    color = theme.textSecondary,
                                    fontSize = scaledSp(12.5f)
                                )
                            }
                        }

                        ScheduleCalendar(
                            selectedDate = pickedDate,
                            earliestDate = today,
                            choosingYear = choosingYear,
                            onToggleYear = { choosingYear = !choosingYear },
                            onDateSelected = {
                                if (reminder != null && pickedDate != it) selectValue()
                                pickedDate = it
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = backToPresets) {
                                Text(stringResource(R.string.back), color = theme.textSecondary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val localCal = Calendar.getInstance().apply {
                                        timeInMillis = selectedDateMillis
                                        set(Calendar.YEAR, pickedDate.year)
                                        set(Calendar.MONTH, pickedDate.monthValue - 1)
                                        set(Calendar.DAY_OF_MONTH, pickedDate.dayOfMonth)
                                    }
                                    selectedDateMillis = localCal.timeInMillis
                                    choosingYear = false
                                    pastTimeError = null
                                    step = ScheduleStep.TIME
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.accent,
                                    contentColor = accentContent
                                )
                            ) {
                                Text(stringResource(R.string.onboarding_next), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                ScheduleStep.TIME -> {
                    val initCal = remember(selectedDateMillis) {
                        Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
                    }
                    val dateLabel = remember(selectedDateMillis) {
                        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(initCal.time)
                    }
                    val timePickerState = rememberTimePickerState(
                        initialHour = initCal.get(Calendar.HOUR_OF_DAY),
                        initialMinute = initCal.get(Calendar.MINUTE),
                        is24Hour = use24HourTime
                    )
                    if (reminder != null) LaunchedEffect(timePickerState, feedback) {
                        snapshotFlow { timePickerState.hour to timePickerState.minute }.drop(1).collect {
                            feedback?.feedback(HapticAction.DATE_FILTER_TICK)
                        }
                    }
                    val dialSurface = if (theme.isDark) {
                        Color.White.copy(alpha = 0.08f)
                    } else {
                        Color.Black.copy(alpha = 0.05f)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    pastTimeError = null
                                    step = ScheduleStep.DATE
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                                    contentDescription = stringResource(R.string.back),
                                    tint = theme.textPrimary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.schedule_pick_time),
                                    color = theme.textPrimary,
                                    fontSize = scaledSp(20f),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$dateLabel • $timezoneLabel",
                                    color = theme.textSecondary,
                                    fontSize = scaledSp(12.5f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        TimePicker(
                            state = timePickerState,
                            colors = TimePickerDefaults.colors(
                                clockDialColor = dialSurface,
                                selectorColor = theme.accent,
                                containerColor = Color.Transparent,
                                periodSelectorBorderColor = theme.textMuted.copy(alpha = 0.25f),
                                clockDialSelectedContentColor = accentContent,
                                clockDialUnselectedContentColor = theme.textPrimary,
                                periodSelectorSelectedContainerColor = theme.accent.copy(alpha = 0.18f),
                                periodSelectorUnselectedContainerColor = Color.Transparent,
                                periodSelectorSelectedContentColor = theme.accent,
                                periodSelectorUnselectedContentColor = theme.textSecondary,
                                timeSelectorSelectedContainerColor = theme.accent.copy(alpha = 0.18f),
                                timeSelectorUnselectedContainerColor = dialSurface,
                                timeSelectorSelectedContentColor = theme.accent,
                                timeSelectorUnselectedContentColor = theme.textPrimary
                            )
                        )

                        if (pastTimeError != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = pastTimeError.orEmpty(),
                                color = theme.dangerColor,
                                fontSize = scaledSp(12.5f),
                                fontWeight = FontWeight.Medium
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    pastTimeError = null
                                    step = ScheduleStep.DATE
                                }
                            ) {
                                Text(stringResource(R.string.back), color = theme.textSecondary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val candidateCal = Calendar.getInstance().apply {
                                        timeInMillis = selectedDateMillis
                                        set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                                        set(Calendar.MINUTE, timePickerState.minute)
                                        set(Calendar.SECOND, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }
                                    val candidateMillis = candidateCal.timeInMillis
                                    if (candidateMillis <= System.currentTimeMillis() + 15_000L) {
                                        pastTimeError = resources.getString(R.string.schedule_future_time)
                                    } else {
                                        pastTimeError = null
                                        if (reminder == null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSchedule(candidateMillis)
                                            onDismiss()
                                        } else {
                                            selectValue()
                                            reminder.firstAt = candidateMillis
                                            selectedDateMillis = candidateMillis
                                            step = ScheduleStep.PRESETS
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = theme.accent,
                                    contentColor = accentContent
                                )
                            ) {
                                Text(if (reminder == null) stringResource(R.string.schedule_action) else stringResource(R.string.schedule_use_time), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                else -> if (reminder != null) ReminderPickerPage(reminder, currentStep) { step = it }
            }
        }
    }
}

@Composable
internal fun ScheduleModal(
    visible: Boolean,
    onDismiss: () -> Unit,
    onHidden: (() -> Unit)? = null,
    sheetModifier: Modifier = Modifier,
    bottomPadding: androidx.compose.ui.unit.Dp = 20.dp,
    content: @Composable () -> Unit
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible
    val overlayTransition = rememberTransition(transitionState)
    val hidden = transitionState.isIdle && !transitionState.targetState
    if (onHidden != null) LaunchedEffect(hidden) { if (hidden) onHidden() }
    if (hidden) return

    val theme = LocalFlowTheme.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .zIndex(82f),
        contentAlignment = Alignment.BottomCenter
    ) {
        overlayTransition.OverlayScrim(Color.Black.copy(alpha = 0.45f), onDismiss, sheet = true)

        overlayTransition.OverlaySheet(modifier = sheetModifier) {
            ThemedMaterial(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                variant = MaterialVariant.SURFACE,
                allowLiquidGlass = true,
                glassSheet = true,
                glassModal = true,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 12.dp, bottom = bottomPadding)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(width = 36.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(theme.textMuted.copy(alpha = 0.40f))
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    content()
                }
            }
        }
    }
}

@Composable
internal fun SchedulePresetRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val iconBorder = if (theme.isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f)
    val iconTint = if (theme.isDark) Color(0xFFF1F5F9) else Color(0xFF334155)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .border(1.dp, iconBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            color = theme.textPrimary,
            fontSize = scaledSp(15f),
            fontWeight = FontWeight.Medium
        )
    }
}

private fun buildSchedulePresets(resources: Resources, use24HourTime: Boolean): List<SchedulePreset> {
    val now = Calendar.getInstance()
    val hour = now.get(Calendar.HOUR_OF_DAY)

    fun makeCal(dayOffset: Int, targetHour: Int): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_MONTH, dayOffset)
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun formatPreset(label: Int, millis: Long): String =
        resources.getString(label, DateFormatter.formatTime(millis, use24HourTime, resources.configuration.locales[0]))

    return when {
        hour < 8 -> {
            val t8 = makeCal(0, 8)
            val t13 = makeCal(0, 13)
            val t18 = makeCal(0, 18)
            listOf(
                SchedulePreset(formatPreset(R.string.schedule_later_today, t8), t8, isNight = false),
                SchedulePreset(formatPreset(R.string.schedule_later_today, t13), t13, isNight = false),
                SchedulePreset(formatPreset(R.string.schedule_later_today, t18), t18, isNight = true)
            )
        }
        hour < 13 -> {
            val t13 = makeCal(0, 13)
            val t18 = makeCal(0, 18)
            val tm8 = makeCal(1, 8)
            listOf(
                SchedulePreset(formatPreset(R.string.schedule_later_today, t13), t13, isNight = false),
                SchedulePreset(formatPreset(R.string.schedule_later_today, t18), t18, isNight = true),
                SchedulePreset(formatPreset(R.string.widget_reminders_tomorrow, tm8), tm8, isNight = false)
            )
        }
        hour < 18 -> {
            val t18 = makeCal(0, 18)
            val tm8 = makeCal(1, 8)
            val tm13 = makeCal(1, 13)
            listOf(
                SchedulePreset(formatPreset(R.string.schedule_later_today, t18), t18, isNight = true),
                SchedulePreset(formatPreset(R.string.widget_reminders_tomorrow, tm8), tm8, isNight = false),
                SchedulePreset(formatPreset(R.string.widget_reminders_tomorrow, tm13), tm13, isNight = false)
            )
        }
        else -> {
            val tm8 = makeCal(1, 8)
            val tm13 = makeCal(1, 13)
            val tm18 = makeCal(1, 18)
            listOf(
                SchedulePreset(formatPreset(R.string.widget_reminders_tomorrow, tm8), tm8, isNight = false),
                SchedulePreset(formatPreset(R.string.widget_reminders_tomorrow, tm13), tm13, isNight = false),
                SchedulePreset(formatPreset(R.string.widget_reminders_tomorrow, tm18), tm18, isNight = true)
            )
        }
    }
}
