package com.flowmessage.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.content.res.Resources
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import androidx.compose.ui.unit.dp
import com.flowmessage.data.local.MessageReminder
import com.flowmessage.data.local.ReminderSource
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.HapticAction
import com.flowmessage.system.MessageReminderManager
import com.flowmessage.system.ReminderNotificationsDisabled
import com.flowmessage.ui.navigation.Route
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.RetroThemes
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.DateFormatter
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal sealed interface ReminderPage {
    data class Add(val source: ReminderSource) : ReminderPage
    data class Details(val id: String) : ReminderPage
    data class Edit(val item: MessageReminder) : ReminderPage
    data class Delete(val id: String, val returnToDetails: Boolean = false) : ReminderPage
}

@Composable
internal fun ReminderFlow(
    selectedPage: ReminderPage?,
    manager: MessageReminderManager,
    onPage: (ReminderPage?) -> Unit,
    onOpenChat: (Route.Chat) -> Unit,
    onFlowHidden: () -> Unit = {},
    onToast: (String, ToastType) -> Unit
) {
    var lastPage by remember { mutableStateOf<ReminderPage?>(null) }
    if (selectedPage != null) SideEffect { lastPage = selectedPage }
    val page = selectedPage ?: lastPage ?: return
    val visible = selectedPage != null
    val theme = LocalFlowTheme.current
    val onHidden = {
        lastPage = null
        onFlowHidden()
    }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    val feedback = LocalInteractionFeedback.current
    val settings by manager.appSettings.collectAsState(AppSettings())
    var busy by remember(page) { mutableStateOf(false) }

    fun action(error: String, run: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                run()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onToast(error, ToastType.ERROR)
            } finally {
                busy = false
            }
        }
    }

    fun openSettings() {
        runCatching { context.startActivity(manager.notificationSettingsIntent()) }
            .onFailure { onToast(resources.getString(R.string.reminder_settings_failed), ToastType.ERROR) }
    }

    when (page) {
        is ReminderPage.Add, is ReminderPage.Edit -> key(page) {
            val item = (page as? ReminderPage.Edit)?.item
            val source = item?.source ?: (page as ReminderPage.Add).source
            val back = { onPage(item?.let { ReminderPage.Details(it.id) }) }
            val title = stringResource(
                when {
                    item == null -> R.string.chat_add_reminder
                    item.active -> R.string.reminder_reschedule
                    else -> R.string.reminder_create_new
                }
            )
            val state = remember(title) {
                lateinit var picker: ReminderPickerState
                picker = ReminderPickerState(
                    source = source,
                    title = title,
                    initial = item?.schedule,
                    format = { reminderDate(resources, it, settings) },
                    approximate = !manager.canScheduleExactly(),
                    onOpenSettings = ::openSettings,
                    onConfirm = {
                        if (!picker.saving) {
                            feedback?.feedback(HapticAction.BUTTON_TAP)
                            picker.saving = true
                            picker.error = null
                            picker.showSettings = false
                            scope.launch {
                                try {
                                    val exact = manager.save(source, picker.schedule, item?.id)
                                    onPage(null)
                                    val date = picker.format(picker.firstAt)
                                    onToast(
                                        if (exact) resources.getString(R.string.reminder_set_for, date) else resources.getString(R.string.reminder_set_for_delayed, date),
                                        ToastType.CLOCK
                                    )
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: ReminderNotificationsDisabled) {
                                    picker.error = failure.message
                                    picker.showSettings = true
                                } catch (failure: IllegalArgumentException) {
                                    picker.error = resources.getString(R.string.reminder_invalid_settings)
                                } catch (_: Exception) {
                                    picker.error = resources.getString(R.string.reminder_save_failed)
                                } finally {
                                    picker.saving = false
                                }
                            }
                        }
                    }
                )
                picker
            }
            ScheduleSheet(
                visible = visible, onDismiss = { if (!state.saving) back() }, onSchedule = {},
                use24HourTime = settings.use24HourTime, initialTimestamp = item?.firstAt, reminder = state,
                onHidden = onHidden
            )
        }
        is ReminderPage.Details -> {
            val stream = remember(manager, page.id) { manager.observe(page.id) }
            val item by stream.collectAsState(null)
            var originalUnavailable by remember(page.id) { mutableStateOf(false) }
            val dismiss = { if (!busy) onPage(null) }
            BackHandler(enabled = visible, onBack = dismiss)
            ScheduleModal(visible = visible, onDismiss = dismiss, onHidden = onHidden) {
                val theme = LocalFlowTheme.current
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReminderModalHeader(stringResource(R.string.reminder_details), dismiss)
                    item?.let { reminder ->
                        ReminderSourceCard(reminder.source, full = true,
                            date = reminder.messageTime.takeIf { it > 0 }?.let { reminderDate(resources, it, settings) })
                        ReminderInfoCard {
                            fun date(at: Long) = reminderDate(resources, at, settings)
                            ReminderDetailLine(stringResource(R.string.reminder_status_line, reminder.statusLabel(resources)))
                            ReminderDetailLine(stringResource(R.string.reminder_first_line, date(reminder.firstAt)))
                            reminder.nextAt?.let { ReminderDetailLine(stringResource(R.string.reminder_next_line, date(it))) }
                            if (reminder.count > 1) {
                                ReminderDetailLine(reminderRepeat(resources, reminder.count, reminder.intervalMinutes))
                                ReminderDetailLine("${reminder.delivered} delivered · ${if (reminder.markedDone) 0 else reminder.count - reminder.nextIndex} remaining")
                                val skipped = reminder.nextIndex - reminder.delivered
                                if (skipped > 0) ReminderDetailLine("$skipped missed")
                            }
                            reminder.snoozeAt?.let { ReminderDetailLine(stringResource(R.string.reminder_snoozed_line, date(it))) }
                            reminder.completedAt?.let { ReminderDetailLine(stringResource(R.string.reminder_completed_line, date(it))) }
                            reminder.schedulingError?.let { Text(it, color = theme.dangerColor, fontSize = scaledSp(14f)) }
                        }
                        if (reminder.schedulingError == "Notifications are disabled.") {
                            TextButton(onClick = ::openSettings) { Text(stringResource(R.string.reminder_open_notification_settings), color = theme.accent) }
                        }
                        if (originalUnavailable) {
                            Text(stringResource(R.string.reminder_original_missing),
                                color = theme.textSecondary, fontSize = scaledSp(14f))
                        }
                        SchedulePresetRow(Icons.Outlined.Schedule, if (reminder.active) stringResource(R.string.reschedule) else stringResource(R.string.reminder_create_new), !busy) {
                            feedback?.feedback(HapticAction.MODAL_OPEN)
                            onPage(ReminderPage.Edit(reminder))
                        }
                        if (reminder.active) {
                            SchedulePresetRow(Icons.Outlined.Done, stringResource(R.string.notification_reminder_done), !busy) {
                                feedback?.feedback(HapticAction.BUTTON_TAP)
                                action(resources.getString(R.string.reminder_complete_failed)) { manager.markDone(reminder.id) }
                            }
                        }
                        SchedulePresetRow(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.reminder_view_original), !busy) {
                            feedback?.feedback(HapticAction.OPEN_CONVERSATION)
                            action(resources.getString(R.string.reminder_open_conversation_failed)) {
                                val route = manager.originalRoute(reminder)
                                if (route == null) originalUnavailable = true
                                else {
                                    onPage(null)
                                    onOpenChat(route)
                                }
                            }
                        }
                        SchedulePresetRow(Icons.Outlined.DeleteOutline, stringResource(R.string.reminders_delete), !busy) {
                            feedback?.feedback(HapticAction.MODAL_OPEN)
                            onPage(ReminderPage.Delete(reminder.id, returnToDetails = true))
                        }
                    } ?: Text(stringResource(R.string.reminder_unavailable), color = theme.textSecondary, fontSize = scaledSp(14f))
                }
            }
        }
        is ReminderPage.Delete -> ActionConfirmDialog(
            visible = visible,
            title = stringResource(R.string.reminders_delete),
            description = stringResource(R.string.reminder_delete_prompt),
            confirmLabel = stringResource(R.string.delete),
            confirmColor = if (theme.isMonochrome) null else RetroThemes.ensureReadableText(
                candidate = theme.dangerColor,
                background = Color.White,
                isDarkSurface = false
            ),
            icon = ConfirmIconType.TRASH,
            isDestructive = true,
            isLoading = busy,
            onHidden = onHidden,
            onConfirm = {
                feedback?.feedback(HapticAction.BUTTON_TAP)
                action(resources.getString(R.string.reminder_delete_failed)) {
                    manager.delete(page.id)
                    onPage(null)
                    onToast(resources.getString(R.string.reminder_deleted), ToastType.DELETE)
                }
            },
            onDismiss = { if (!busy) onPage(if (page.returnToDetails) ReminderPage.Details(page.id) else null) }
        )
    }
}

@Composable
private fun ReminderDetailLine(text: String) {
    Text(text, color = LocalFlowTheme.current.textSecondary, fontSize = scaledSp(14f))
}

internal fun MessageReminder.statusLabel(resources: Resources): String = resources.getString(
    when {
        schedulingError != null -> R.string.reminders_attention
        markedDone -> R.string.reminder_marked_done
        !active -> R.string.reminders_completed
        nextIndex == 0 -> R.string.widget_reminder_upcoming
        else -> R.string.reminders_active
    }
)

internal fun reminderDate(resources: Resources, at: Long, settings: AppSettings): String {
    val locale = resources.configuration.locales[0]
    val now = Calendar.getInstance()
    val date = Calendar.getInstance().apply { timeInMillis = at }
    fun sameDay() = now.get(Calendar.YEAR) == date.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == date.get(Calendar.DAY_OF_YEAR)
    val time = DateFormatter.formatTime(at, settings.use24HourTime, locale)
    if (sameDay()) return resources.getString(R.string.widget_reminders_today, time)
    now.add(Calendar.DAY_OF_YEAR, 1)
    if (sameDay()) return resources.getString(R.string.widget_reminders_tomorrow, time)
    now.add(Calendar.DAY_OF_YEAR, -2)
    if (sameDay()) return resources.getString(R.string.relative_yesterday_time, time)
    return DateFormatter.formatDateTime(at, settings.dateFormat, settings.use24HourTime, locale)
}
