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
import androidx.compose.ui.platform.LocalContext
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
            .onFailure { onToast("Couldn’t open notification settings.", ToastType.ERROR) }
    }

    when (page) {
        is ReminderPage.Add, is ReminderPage.Edit -> key(page) {
            val item = (page as? ReminderPage.Edit)?.item
            val source = item?.source ?: (page as ReminderPage.Add).source
            val back = { onPage(item?.let { ReminderPage.Details(it.id) }) }
            val state = remember {
                lateinit var picker: ReminderPickerState
                picker = ReminderPickerState(
                    source = source,
                    title = when {
                        item == null -> "Add Reminder"
                        item.active -> "Reschedule reminder"
                        else -> "Create new reminder"
                    },
                    initial = item?.schedule,
                    format = { reminderDate(it, settings) },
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
                                        if (exact) "Reminder set for $date." else "Reminder set for $date. Android may delay it.",
                                        ToastType.CLOCK
                                    )
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: ReminderNotificationsDisabled) {
                                    picker.error = failure.message
                                    picker.showSettings = true
                                } catch (failure: IllegalArgumentException) {
                                    picker.error = "Choose a future time and valid reminder settings."
                                } catch (_: Exception) {
                                    picker.error = "Couldn’t save the reminder. Check whether it is already active."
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
                    ReminderModalHeader("Reminder details", dismiss)
                    item?.let { reminder ->
                        ReminderSourceCard(reminder.source, full = true,
                            date = reminder.messageTime.takeIf { it > 0 }?.let { reminderDate(it, settings) })
                        ReminderInfoCard {
                            fun date(at: Long) = reminderDate(at, settings)
                            ReminderDetailLine("Status · ${reminder.statusLabel()}")
                            ReminderDetailLine("First reminder · ${date(reminder.firstAt)}")
                            reminder.nextAt?.let { ReminderDetailLine("Next reminder · ${date(it)}") }
                            if (reminder.count > 1) {
                                ReminderDetailLine(reminderRepeat(reminder.count, reminder.intervalMinutes))
                                ReminderDetailLine("${reminder.delivered} delivered · ${if (reminder.markedDone) 0 else reminder.count - reminder.nextIndex} remaining")
                                val skipped = reminder.nextIndex - reminder.delivered
                                if (skipped > 0) ReminderDetailLine("$skipped missed")
                            }
                            reminder.snoozeAt?.let { ReminderDetailLine("Snoozed until ${date(it)}") }
                            reminder.completedAt?.let { ReminderDetailLine("Completed · ${date(it)}") }
                            reminder.schedulingError?.let { Text(it, color = theme.dangerColor, fontSize = scaledSp(14f)) }
                        }
                        if (reminder.schedulingError == "Notifications are disabled.") {
                            TextButton(onClick = ::openSettings) { Text("Open notification settings", color = theme.accent) }
                        }
                        if (originalUnavailable) {
                            Text("The original conversation is unavailable. The saved message is shown above.",
                                color = theme.textSecondary, fontSize = scaledSp(14f))
                        }
                        SchedulePresetRow(Icons.Outlined.Schedule, if (reminder.active) "Reschedule" else "Create new reminder", !busy) {
                            feedback?.feedback(HapticAction.MODAL_OPEN)
                            onPage(ReminderPage.Edit(reminder))
                        }
                        if (reminder.active) {
                            SchedulePresetRow(Icons.Outlined.Done, "Mark as done", !busy) {
                                feedback?.feedback(HapticAction.BUTTON_TAP)
                                action("Couldn’t mark the reminder as done.") { manager.markDone(reminder.id) }
                            }
                        }
                        SchedulePresetRow(Icons.Outlined.ChatBubbleOutline, "View original message", !busy) {
                            feedback?.feedback(HapticAction.OPEN_CONVERSATION)
                            action("Couldn’t open the original conversation.") {
                                val route = manager.originalRoute(reminder)
                                if (route == null) originalUnavailable = true
                                else {
                                    onPage(null)
                                    onOpenChat(route)
                                }
                            }
                        }
                        SchedulePresetRow(Icons.Outlined.DeleteOutline, "Delete reminder", !busy) {
                            feedback?.feedback(HapticAction.MODAL_OPEN)
                            onPage(ReminderPage.Delete(reminder.id, returnToDetails = true))
                        }
                    } ?: Text("Reminder unavailable", color = theme.textSecondary, fontSize = scaledSp(14f))
                }
            }
        }
        is ReminderPage.Delete -> ActionConfirmDialog(
            visible = visible,
            title = "Delete reminder",
            description = "Delete this reminder? All remaining reminder notifications will be cancelled. The original message will not be affected.",
            confirmLabel = "Delete",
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
                action("Couldn’t delete the reminder.") {
                    manager.delete(page.id)
                    onPage(null)
                    onToast("Reminder deleted", ToastType.DELETE)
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

internal fun MessageReminder.statusLabel() = when {
    schedulingError != null -> "Needs attention"
    markedDone -> "Marked done"
    !active -> "Completed"
    nextIndex == 0 -> "Upcoming"
    else -> "Active"
}

internal fun reminderDate(at: Long, settings: AppSettings): String {
    val now = Calendar.getInstance()
    val date = Calendar.getInstance().apply { timeInMillis = at }
    fun sameDay() = now.get(Calendar.YEAR) == date.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == date.get(Calendar.DAY_OF_YEAR)
    val time = DateFormatter.formatTime(at, settings.use24HourTime)
    if (sameDay()) return "Today, $time"
    now.add(Calendar.DAY_OF_YEAR, 1)
    if (sameDay()) return "Tomorrow, $time"
    now.add(Calendar.DAY_OF_YEAR, -2)
    if (sameDay()) return "Yesterday, $time"
    return DateFormatter.formatDateTime(at, settings.dateFormat, settings.use24HourTime)
}
