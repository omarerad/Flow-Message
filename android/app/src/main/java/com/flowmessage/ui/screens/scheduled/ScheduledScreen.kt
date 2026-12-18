package com.flowmessage.ui.screens.scheduled

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import com.flowmessage.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.flowmessage.ui.components.BatchDeleteActions
import com.flowmessage.ui.components.ItemSelectionHeader
import com.flowmessage.ui.components.ItemSelectionSurface
import com.flowmessage.ui.components.rememberItemSelectionBackdrop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.flowmessage.ui.navigation.AdaptivePanes
import com.flowmessage.ui.navigation.AdaptiveWindow
import com.flowmessage.ui.navigation.EmptyDetail
import com.flowmessage.ui.navigation.PaneUse
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.ui.components.ThemedModalOverlay
import com.flowmessage.data.model.ScheduledMessage
import com.flowmessage.data.model.ScheduledMessageStatus
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.MaterialVariant
import com.flowmessage.ui.components.ScheduleSheet
import com.flowmessage.ui.screens.settings.SettingsPageLayout
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.motionItem
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.hazeSourceContent
import com.flowmessage.ui.theme.scaledSp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class StatusBadgeSpec(
    val label: String,
    val bgColor: Color,
    val contentColor: Color,
    val icon: ImageVector
)

private sealed interface ScheduledConfirmAction {
    data class SendNow(val item: ScheduledMessage) : ScheduledConfirmAction
    data class Cancel(val item: ScheduledMessage) : ScheduledConfirmAction
    data class Delete(val item: ScheduledMessage) : ScheduledConfirmAction
}

@Composable
fun ScheduledScreen(
    onBack: () -> Unit,
    enableInlineEdit: Boolean = true,
    viewModel: ScheduledViewModel = hiltViewModel()
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val uiState by viewModel.uiState.collectAsState()
    val selectionIds by viewModel.selection.ids.collectAsState()
    val eligibleIds = remember(uiState.filteredMessages) {
        uiState.filteredMessages.filterNot { it.status == ScheduledMessageStatus.SENDING }.map { it.id }.toSet()
    }
    val selectedIds = selectionIds.intersect(eligibleIds)
    val selecting = selectedIds.isNotEmpty()
    val (selectionBackdropSource, selectionBackdrop) = rememberItemSelectionBackdrop()
    BackHandler(enabled = selecting) { viewModel.selection.clear() }
    val toastMessage by viewModel.toastMessage.collectAsState()
    val toastState = rememberToastState()

    var rescheduleId by rememberSaveable { mutableStateOf<String?>(null) }
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var editBodyText by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    val rescheduleTarget = uiState.allMessages.firstOrNull { it.id == rescheduleId }
    val editTarget = uiState.allMessages.firstOrNull { it.id == editId }
    val saveEdit = {
        editTarget?.let { viewModel.updateBody(it.id, editBodyText.text, it.scheduledTime) }
        editId = null
    }
    var confirmAction by remember { mutableStateOf<ScheduledConfirmAction?>(null) }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            toastState.show(msg, type = ToastType.CLOCK)
            viewModel.clearToast()
        }
    }

    val containerBg = if (!theme.isWallpaperActive && theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        theme.bg
    } else {
        Color.Transparent
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val paneDensity = androidx.compose.ui.platform.LocalDensity.current
        val size = IntSize(constraints.maxWidth, constraints.maxHeight)
        val window = AdaptiveWindow(
            size, IntRect(0, 0, size.width, size.height), paneDensity.density, paneDensity.fontScale,
            LocalLayoutDirection.current == LayoutDirection.Rtl, emptyList()
        )
        val placement = window.placement(if (enableInlineEdit) PaneUse.Notes else PaneUse.Single)
        val inline = placement.master != null
        BackHandler(enabled = inline && editTarget != null) { editId = null }
        val list = @Composable {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(containerBg)
                ) {
                    SettingsPageLayout(
                        title = stringResource(R.string.scheduled_messages),
                        onBack = onBack,
                        showHeader = !selecting,
                        rightAction = {
                            Box(
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (theme.isDark) Color.White.copy(alpha = 0.08f)
                                        else Color.Black.copy(alpha = 0.05f)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = uiState.scheduledCount.toString(),
                                    color = theme.accent,
                                    fontSize = scaledSp(13.5f),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    ) { headerPadding ->
                        Column(
                            modifier = Modifier.fillMaxSize()
                                .then(selectionBackdropSource)
                                .padding(top = headerPadding)
                        ) {
                            if (selecting) ItemSelectionHeader(
                                count = selectedIds.size,
                                allSelected = selectedIds.size == eligibleIds.size,
                                onClear = viewModel.selection::clear,
                                onSelectAll = { viewModel.selection.selectAll(eligibleIds) },
                                modifier = Modifier.statusBarsPadding()
                            )

                            // Filter Pills Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ScheduledFilter.entries.forEach { filter ->
                                    val count = when (filter) {
                                        ScheduledFilter.ALL -> uiState.allMessages.size
                                        ScheduledFilter.PENDING -> uiState.pendingCount
                                        ScheduledFilter.SENT -> uiState.sentCount
                                        ScheduledFilter.FAILED -> uiState.failedCount
                                    }
                                    val isSelected = uiState.activeFilter == filter
                                    FilterTabPill(
                                        label = stringResource(
                                            when (filter) {
                                                ScheduledFilter.ALL -> R.string.home_all
                                                ScheduledFilter.PENDING -> R.string.widget_reminder_pending
                                                ScheduledFilter.SENT -> R.string.chat_message_sent
                                                ScheduledFilter.FAILED -> R.string.schedule_failed_missed
                                            }
                                        ),
                                        count = count,
                                        selected = isSelected,
                                        onClick = { viewModel.setFilter(filter) }
                                    )
                                }
                            }

                            if (uiState.filteredMessages.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier.size(72.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Schedule,
                                                contentDescription = null,
                                                tint = if (theme.isMonochrome) theme.textPrimary else theme.accent,
                                                modifier = Modifier.size(34.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(18.dp))
                                        Text(
                                            text = stringResource(R.string.widget_no_scheduled_messages),
                                            color = theme.textPrimary,
                                            fontSize = scaledSp(18f),
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = stringResource(R.string.schedule_empty_description),
                                            color = theme.textSecondary,
                                            fontSize = scaledSp(14f),
                                            lineHeight = scaledSp(20f),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .hazeSourceContent(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 6.dp,
                                        bottom = if (selecting) 98.dp else 36.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(uiState.filteredMessages, key = { it.id }) { item ->
                                        Box(modifier = motionItem(motion)) {
                                            ScheduledMessageCard(
                                                item = item,
                                                selected = item.id in selectedIds,
                                                selecting = selecting,
                                                onSelect = { viewModel.selection.toggle(item.id) },
                                                onSendNow = { confirmAction = ScheduledConfirmAction.SendNow(item) },
                                                onReschedule = { rescheduleId = item.id },
                                                onEdit = {
                                                    if (editId != item.id) {
                                                        editId = item.id
                                                        editBodyText = TextFieldValue(item.messageBody)
                                                    }
                                                },
                                                onCancel = { confirmAction = ScheduledConfirmAction.Cancel(item) },
                                                onDelete = { confirmAction = ScheduledConfirmAction.Delete(item) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val resources = LocalResources.current
                    BatchDeleteActions(
                        ids = selectedIds,
                        title = stringResource(R.string.schedule_delete_multiple_title),
                        description = { count ->
                            resources.getString(R.string.schedule_delete_multiple_description, count)
                        },
                        backdrop = selectionBackdrop,
                        onDelete = viewModel::deleteSelectedItems
                    )

                    // Reschedule Sheet
                    ScheduleSheet(
                        visible = rescheduleTarget != null,
                        initialTimestamp = rescheduleTarget?.scheduledTime,
                        onDismiss = { rescheduleId = null },
                        onSchedule = { newTimeMs ->
                            rescheduleTarget?.let { target ->
                                viewModel.reschedule(target.id, newTimeMs)
                            }
                            rescheduleId = null
                        }
                    )

                    if (!inline) {
                        EditScheduledBodyDialog(
                            visible = editTarget != null,
                            bodyText = editBodyText,
                            onBodyChange = { editBodyText = it },
                            onSave = saveEdit,
                            onDismiss = { editId = null }
                        )
                    }

                    // Action Confirmations
                    var cachedConfirmAction by remember { mutableStateOf<ScheduledConfirmAction?>(null) }
                    if (confirmAction != null) cachedConfirmAction = confirmAction
                    when (val action = cachedConfirmAction) {
                        is ScheduledConfirmAction.SendNow -> {
                            val targetName = action.item.recipientName?.takeIf { it.isNotBlank() }
                                ?: action.item.recipientAddress
                            ActionConfirmDialog(
                                visible = confirmAction != null,
                                title = stringResource(R.string.schedule_send_now_title),
                                description = stringResource(R.string.schedule_send_now_description, targetName),
                                confirmLabel = stringResource(R.string.send_now),
                                isDestructive = false,
                                icon = ConfirmIconType.ALERT,
                                onConfirm = {
                                    confirmAction = null
                                    viewModel.sendNow(action.item.id)
                                },
                                onDismiss = { confirmAction = null }
                            )
                        }
                        is ScheduledConfirmAction.Cancel -> {
                            val targetName = action.item.recipientName?.takeIf { it.isNotBlank() }
                                ?: action.item.recipientAddress
                            ActionConfirmDialog(
                                visible = confirmAction != null,
                                title = stringResource(R.string.schedule_cancel_title),
                                description = stringResource(R.string.schedule_cancel_description, targetName),
                                confirmLabel = stringResource(R.string.cancel_schedule),
                                isDestructive = true,
                                icon = ConfirmIconType.CLEAR,
                                onConfirm = {
                                    confirmAction = null
                                    viewModel.cancel(action.item.id)
                                },
                                onDismiss = { confirmAction = null }
                            )
                        }
                        is ScheduledConfirmAction.Delete -> {
                            ActionConfirmDialog(
                                visible = confirmAction != null,
                                title = stringResource(R.string.schedule_delete_title),
                                description = stringResource(R.string.schedule_delete_description),
                                confirmLabel = stringResource(R.string.delete),
                                isDestructive = true,
                                icon = ConfirmIconType.TRASH,
                                onConfirm = {
                                    confirmAction = null
                                    viewModel.delete(action.item.id)
                                },
                                onDismiss = { confirmAction = null }
                            )
                        }
                        null -> Unit
                    }

                    ToastHost(
                        toastState = toastState,
                        modifier = Modifier.navigationBarsPadding()
                    )
                }
        }
        val listContent = androidx.compose.runtime.rememberUpdatedState(list)
        val movableList = remember { androidx.compose.runtime.movableContentOf { listContent.value() } }
        AdaptivePanes(window, placement, Modifier.fillMaxSize(), master = { movableList() }) {
            if (!inline) {
                movableList()
            } else if (editTarget == null) {
                EmptyDetail(stringResource(R.string.adaptive_select_scheduled))
            } else {
                Box(Modifier.fillMaxSize().padding(top = 64.dp).navigationBarsPadding(),
                    contentAlignment = Alignment.TopCenter) {
                    EditScheduledBody(
                        editBodyText, { editBodyText = it }, saveEdit, { editId = null },
                        Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }

}

@Composable
private fun FilterTabPill(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val bgColor = if (selected) theme.accent else theme.searchBg
    val textColor = if (selected) Color.White else theme.textSecondary

    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = scaledSp(13f),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
        if (count > 0) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) Color.White else theme.accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = count.toString(),
                    color = if (selected) theme.accent else Color.White,
                    style = TextStyle(
                        fontSize = scaledSp(11f),
                        fontWeight = FontWeight.ExtraBold,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
    }
}

@Composable
private fun ScheduledMessageCard(
    item: ScheduledMessage,
    selected: Boolean,
    selecting: Boolean,
    onSelect: () -> Unit,
    onSendNow: () -> Unit,
    onReschedule: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val haptic = LocalHapticFeedback.current
    val canSelect = item.status != ScheduledMessageStatus.SENDING
    val badge = resolveStatusBadge(item)
    val isActionable = item.status == ScheduledMessageStatus.SCHEDULED ||
        item.status == ScheduledMessageStatus.FAILED ||
        item.status == ScheduledMessageStatus.MISSED

    ThemedMaterial(
        modifier = Modifier.fillMaxWidth()
            .semantics { this.selected = selected }
            .combinedClickable(
                enabled = canSelect,
                hapticFeedbackEnabled = false,
                onClick = { if (selecting) onSelect() },
                onLongClickLabel = stringResource(R.string.notes_select_item),
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSelect()
                }
            ),
        variant = MaterialVariant.SURFACE,
        shape = RoundedCornerShape(18.dp)
    ) {
        Box(Modifier.fillMaxWidth()) {
            ItemSelectionSurface(selected, cornerRadius = 15.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: Recipient + Status Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(34.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = null,
                                tint = if (theme.isMonochrome) theme.textPrimary else theme.accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.recipientName?.takeIf { it.isNotBlank() } ?: item.recipientAddress,
                                color = theme.textPrimary,
                                fontSize = scaledSp(15f),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = buildString {
                                if (!item.recipientName.isNullOrBlank()) {
                                    append(item.recipientAddress)
                                    append(" • ")
                                }
                                append("SIM ${item.simSlot}")
                            }
                            Text(
                                text = sub,
                                color = theme.textSecondary,
                                fontSize = scaledSp(12f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Status Badge
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badge.bgColor)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = badge.icon,
                            contentDescription = null,
                            tint = badge.contentColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = badge.label,
                            color = badge.contentColor,
                            fontSize = scaledSp(11f),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Message Body
                Text(
                    text = item.messageBody,
                    color = theme.textPrimary,
                    fontSize = scaledSp(14f),
                    lineHeight = scaledSp(20f),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )

                // Scheduled Time Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        tint = theme.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.schedule_scheduled_at, formatScheduledTimestamp(item.scheduledTime)),
                        color = theme.textSecondary,
                        fontSize = scaledSp(12f),
                        fontWeight = FontWeight.Medium
                    )
                }

                // Last Error if any
                if (!item.lastError.isNullOrBlank()) {
                    val errorColor = when (item.status) {
                        ScheduledMessageStatus.FAILED, ScheduledMessageStatus.MISSED -> theme.dangerColor
                        ScheduledMessageStatus.SENT, ScheduledMessageStatus.DELIVERED -> theme.successColor
                        else -> theme.warningColor
                    }
                    Text(
                        text = item.lastError,
                        color = errorColor,
                        fontSize = scaledSp(12f),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Actions Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isActionable) {
                        SmallActionPill(
                            icon = Icons.AutoMirrored.Outlined.Send,
                            label = stringResource(R.string.send_now),
                            bgColor = if (theme.isMonochrome) theme.hoverBg else theme.accent.copy(alpha = 0.14f),
                            contentColor = if (theme.isMonochrome) theme.textPrimary else theme.accent,
                            enabled = !selecting,
                            onClick = onSendNow
                        )
                        SmallActionPill(
                            icon = Icons.Outlined.CalendarMonth,
                            label = stringResource(R.string.reschedule),
                            bgColor = theme.hoverBg,
                            contentColor = theme.textPrimary,
                            enabled = !selecting,
                            onClick = onReschedule
                        )
                        SmallActionPill(
                            icon = Icons.Outlined.Edit,
                            label = stringResource(R.string.schedule_edit),
                            bgColor = theme.hoverBg,
                            contentColor = theme.textPrimary,
                            enabled = !selecting,
                            onClick = onEdit
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (item.status == ScheduledMessageStatus.SCHEDULED) {
                            SmallIconAction(
                                icon = Icons.Outlined.Cancel,
                                contentDescription = stringResource(R.string.cancel_schedule),
                                tint = theme.dangerColor,
                                bgColor = theme.dangerColor.copy(alpha = 0.10f),
                                enabled = !selecting,
                                onClick = onCancel
                            )
                        }
                        SmallIconAction(
                            icon = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.schedule_delete_title),
                            tint = theme.dangerColor,
                            bgColor = theme.dangerColor.copy(alpha = 0.10f),
                            onClick = onDelete
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                        SmallActionPill(
                            icon = Icons.Outlined.DeleteOutline,
                            label = stringResource(R.string.delete),
                            bgColor = theme.dangerColor.copy(alpha = 0.10f),
                            contentColor = theme.dangerColor,
                            enabled = canSelect,
                            onClick = onDelete
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallActionPill(
    icon: ImageVector,
    label: String,
    bgColor: Color,
    contentColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
            fontSize = scaledSp(12f),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SmallIconAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    bgColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.45f),
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun EditScheduledBodyDialog(
    visible: Boolean,
    bodyText: TextFieldValue,
    onBodyChange: (TextFieldValue) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    ThemedModalOverlay(
        visible = visible,
        onDismiss = onDismiss,
        maxWidth = 350.dp
    ) {
        EditScheduledBody(bodyText, onBodyChange, onSave, onDismiss)
    }
}

@Composable
private fun EditScheduledBody(
    bodyText: TextFieldValue,
    onBodyChange: (TextFieldValue) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalFlowTheme.current
    Column(modifier = modifier.padding(24.dp)) {
        Text(
            text = stringResource(R.string.schedule_edit_message),
            color = theme.textPrimary,
            fontSize = scaledSp(19f),
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedTextField(
            value = bodyText,
            onValueChange = onBodyChange,
            placeholder = { Text(stringResource(R.string.quick_message_body)) },
            minLines = 3,
            maxLines = 6,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = theme.accent,
                unfocusedBorderColor = theme.border,
                focusedTextColor = theme.textPrimary,
                unfocusedTextColor = theme.textPrimary
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(999.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, theme.border)
            ) {
                Text(stringResource(R.string.cancel), color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onSave,
                enabled = bodyText.text.trim().isNotEmpty(),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.accent,
                    contentColor = theme.accentText
                )
            ) {
                Text(stringResource(R.string.save), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun resolveStatusBadge(item: ScheduledMessage): StatusBadgeSpec {
    val theme = LocalFlowTheme.current
    val isMono = theme.isMonochrome
    val monoBg = if (theme.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val monoText = if (theme.isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)

    return when (item.status) {
        ScheduledMessageStatus.SCHEDULED -> StatusBadgeSpec(
            label = if (item.attemptCount > 0) stringResource(R.string.schedule_attempt, item.attemptCount, item.maxAttempts) else stringResource(R.string.chat_message_scheduled),
            bgColor = if (isMono) monoBg else Color(0xFF38BDF8).copy(alpha = 0.16f),
            contentColor = if (isMono) monoText else Color(0xFF38BDF8),
            icon = Icons.Outlined.Schedule
        )
        ScheduledMessageStatus.SENDING -> StatusBadgeSpec(
            label = if (item.attemptCount > 0) stringResource(R.string.schedule_sending_attempt, item.attemptCount, item.maxAttempts) else stringResource(R.string.chat_message_sending),
            bgColor = if (isMono) monoBg else Color(0xFFFACC15).copy(alpha = 0.16f),
            contentColor = if (isMono) theme.textPrimary else Color(0xFFEAB308),
            icon = Icons.Outlined.Refresh
        )
        ScheduledMessageStatus.SENT -> StatusBadgeSpec(
            label = stringResource(R.string.chat_message_sent),
            bgColor = if (isMono) monoBg else Color(0xFF22C55E).copy(alpha = 0.16f),
            contentColor = if (isMono) monoText else Color(0xFF22C55E),
            icon = Icons.Outlined.CheckCircle
        )
        ScheduledMessageStatus.DELIVERED -> StatusBadgeSpec(
            label = stringResource(R.string.chat_message_delivered),
            bgColor = if (isMono) monoBg else Color(0xFF10B981).copy(alpha = 0.20f),
            contentColor = if (isMono) theme.textPrimary else Color(0xFF10B981),
            icon = Icons.Outlined.CheckCircle
        )
        ScheduledMessageStatus.FAILED -> StatusBadgeSpec(
            label = stringResource(R.string.schedule_failed_attempt, item.attemptCount.coerceAtLeast(item.maxAttempts), item.maxAttempts),
            bgColor = if (isMono) monoBg else Color(0xFFEF4444).copy(alpha = 0.16f),
            contentColor = if (isMono) monoText else Color(0xFFEF4444),
            icon = Icons.Outlined.ErrorOutline
        )
        ScheduledMessageStatus.MISSED -> StatusBadgeSpec(
            label = stringResource(R.string.chat_message_missed),
            bgColor = if (isMono) monoBg else Color(0xFFF97316).copy(alpha = 0.16f),
            contentColor = if (isMono) theme.textSecondary else Color(0xFFF97316),
            icon = Icons.Outlined.ErrorOutline
        )
        ScheduledMessageStatus.CANCELLED -> StatusBadgeSpec(
            label = stringResource(R.string.schedule_cancelled),
            bgColor = if (isMono) monoBg else Color(0xFF94A3B8).copy(alpha = 0.16f),
            contentColor = theme.textMuted,
            icon = Icons.Outlined.Cancel
        )
    }
}

private fun formatScheduledTimestamp(timeMs: Long): String {
    return SimpleDateFormat("EEE, MMM d, h:mm a", Locale.getDefault()).format(Date(timeMs))
}
