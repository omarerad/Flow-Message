package com.flowmessage.ui.screens.trash

import com.flowmessage.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Unarchive
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.TrashedItem
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.components.rememberItemSelectionBackdrop
import com.flowmessage.ui.components.MaterialVariant
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.ItemSelectionBar
import com.flowmessage.ui.components.ItemSelectionHeader
import com.flowmessage.ui.components.SelectionRow
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.ModalMotion
import com.flowmessage.ui.theme.hazeSourceContent
import com.flowmessage.ui.theme.removableListItem
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.DateFormatter
import kotlin.math.abs
import kotlin.math.ceil

private val TrashAvatarPalette = listOf(
    Color(0xFF00A884),
    Color(0xFF3B82F6),
    Color(0xFF8B5CF6),
    Color(0xFFEC4899),
    Color(0xFFF59E0B),
    Color(0xFF06B6D4),
    Color(0xFF10B981),
    Color(0xFF6366F1)
)

private val TrashActionBarMinHeight = 58.dp
private val TrashActionBarSpacing = 12.dp

@Composable
fun TrashScreen(
    onBack: () -> Unit,
    onShowToast: (String, ToastType) -> Unit,
    viewModel: TrashViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val theme = LocalFlowTheme.current
    val motion = LocalMotionConfig.current
    val listState = rememberLazyListState()
    val actionBarVisibility = remember { MutableTransitionState(false) }
    actionBarVisibility.targetState = uiState.isSelectionMode
    val reserveActionBar = actionBarVisibility.targetState || !actionBarVisibility.isIdle
    var actionBarHeightPx by remember { mutableIntStateOf(0) }
    val actionBarHeight = with(LocalDensity.current) {
        actionBarHeightPx.toDp().coerceAtLeast(TrashActionBarMinHeight)
    }
    val (selectionBackdropSource, buttonBackdrop) = rememberItemSelectionBackdrop()
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var showDeleteSelectedConfirm by remember { mutableStateOf(false) }
    var openedItem by remember { mutableStateOf<TrashedItem?>(null) }
    val restorableSelection = uiState.items.filter { it.canRestore && it.id in uiState.selectedIds }
    fun showResult(count: Int, expected: Int, verb: String) {
        val result = when {
            count == 0 -> "No items $verb"
            count < expected -> "$count of $expected items $verb"
            count == 1 -> "1 item $verb"
            else -> "$count items $verb"
        }
        val type = when {
            count == 0 -> ToastType.ERROR
            count < expected -> ToastType.WARNING
            else -> ToastType.SUCCESS
        }
        onShowToast(result, type)
    }

    BackHandler(enabled = uiState.isSelectionMode) {
        viewModel.clearSelection()
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(selectionBackdropSource)
                .hazeSourceContent()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (uiState.isSelectionMode) {
                ItemSelectionHeader(
                    count = uiState.selectedIds.size,
                    allSelected = uiState.selectedIds.size == uiState.items.size,
                    onClear = viewModel::clearSelection,
                    onSelectAll = viewModel::selectAll
                )
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.NavigateBefore, stringResource(R.string.back), tint = theme.textPrimary)
                    }
                    Text(
                        stringResource(R.string.trash),
                        color = theme.textPrimary,
                        fontSize = scaledSp(21f),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.items.isNotEmpty()) {
                        TextButton(onClick = { showEmptyConfirm = true }) {
                            Text(
                                stringResource(R.string.empty_trash),
                                color = theme.dangerColor,
                                fontSize = scaledSp(14f),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            ThemedMaterial(
                variant = MaterialVariant.SURFACE,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = if (theme.isMonochrome) theme.textSecondary else theme.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.trash_retention),
                        color = theme.textSecondary,
                        fontSize = scaledSp(12.5f),
                        lineHeight = scaledSp(17f)
                    )
                }
            }

            Box(Modifier.fillMaxSize()) {
                if (uiState.items.isEmpty()) {
                    TrashEmptyState()
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            bottom = if (reserveActionBar) {
                                actionBarHeight + TrashActionBarSpacing * 2
                            } else {
                                0.dp
                            }
                        )
                        .clipToBounds(),
                    contentPadding = PaddingValues(
                        top = 6.dp,
                        bottom = if (reserveActionBar) TrashActionBarSpacing else 24.dp
                    )
                ) {
                    itemsIndexed(
                        items = uiState.items,
                        key = { _, item -> item.id }
                    ) { index, item ->
                        TrashItemRow(
                            item = item,
                            isSelected = item.id in uiState.selectedIds,
                            settings = uiState.settings,
                            modifier = removableListItem(
                                motion = motion,
                                viewportIndex = index - listState.firstVisibleItemIndex,
                                stagger = uiState.items.size >= 6
                            ),
                            onClick = {
                                if (uiState.isSelectionMode) viewModel.toggleSelection(item.id)
                                else openedItem = item
                            },
                            onLongClick = { viewModel.toggleSelection(item.id) }
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visibleState = actionBarVisibility,
            enter = ModalMotion.sheetEnter(fullTravel = false),
            exit = ModalMotion.sheetExit(fullTravel = false),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = TrashActionBarSpacing)
        ) {
            ItemSelectionBar(
                backdrop = buttonBackdrop,
                modifier = Modifier.onSizeChanged { actionBarHeightPx = it.height },
                enabled = uiState.isSelectionMode,
                restoreEnabled = uiState.isSelectionMode && restorableSelection.isNotEmpty(),
                onRestore = {
                    val selectedCount = uiState.selectedIds.size
                    viewModel.restore(restorableSelection.map { it.id }) { restored ->
                        showResult(restored, selectedCount, "restored")
                    }
                },
                onDelete = { showDeleteSelectedConfirm = true }
            )
        }
    }

    val currentItem = openedItem
    ActionConfirmDialog(
        visible = currentItem != null,
        title = currentItem?.title.orEmpty(),
        description = if (currentItem?.canRestore == false) {
            stringResource(R.string.trash_item_cannot_restore)
        } else {
            stringResource(R.string.trash_item_choose_action)
        },
        confirmLabel = stringResource(R.string.delete_permanently),
        cancelLabel = stringResource(R.string.back),
        alternateLabel = stringResource(R.string.restore_from_trash),
        stackActions = true,
        alternateEnabled = currentItem?.canRestore == true,
        onAlternate = {
            currentItem?.let { item ->
                openedItem = null
                viewModel.restore(listOf(item.id)) { showResult(it, 1, "restored") }
            }
        },
        onConfirm = {
            currentItem?.let { item ->
                openedItem = null
                viewModel.deletePermanently(listOf(item.id)) { showResult(it, 1, "deleted permanently") }
            }
        },
        onDismiss = { openedItem = null }
    )

    ActionConfirmDialog(
        visible = showDeleteSelectedConfirm,
        title = stringResource(R.string.delete_permanently_prompt),
        description = stringResource(R.string.trash_permanent_selected),
        confirmLabel = stringResource(R.string.delete_permanently),
        icon = ConfirmIconType.TRASH,
        isDestructive = true,
        onConfirm = {
            val ids = uiState.selectedIds.toList()
            showDeleteSelectedConfirm = false
            viewModel.deletePermanently(ids) { showResult(it, ids.size, "deleted permanently") }
        },
        onDismiss = { showDeleteSelectedConfirm = false }
    )

    ActionConfirmDialog(
        visible = showEmptyConfirm,
        title = stringResource(R.string.empty_trash_prompt),
        description = stringResource(R.string.trash_permanent_all),
        confirmLabel = stringResource(R.string.empty_trash),
        icon = ConfirmIconType.TRASH,
        isDestructive = true,
        onConfirm = {
            showEmptyConfirm = false
            val count = uiState.items.size
            viewModel.emptyTrash { deleted -> showResult(deleted, count, "deleted permanently") }
        },
        onDismiss = { showEmptyConfirm = false }
    )
}

@Composable
private fun TrashEmptyState() {
    val theme = LocalFlowTheme.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = theme.textMuted.copy(alpha = 0.6f),
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.trash_empty),
                color = theme.textPrimary,
                fontSize = scaledSp(18f),
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.trash_retention),
                color = theme.textSecondary,
                fontSize = scaledSp(13.5f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrashItemRow(
    item: TrashedItem,
    isSelected: Boolean,
    settings: AppSettings,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val haptic = LocalHapticFeedback.current
    val avatarSize = 48.dp
    val showAvatarBg = theme.style != SurfaceStyle.SOLID && theme.style != SurfaceStyle.RETRO

    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val initials = remember(item.title, locale) {
        val parts = item.title.trim().split(Regex("\\s+"))
        when {
            parts.size >= 2 && parts[0].firstOrNull()?.isLetter() == true && parts[1].firstOrNull()?.isLetter() == true ->
                "${parts[0].first()}${parts[1].first()}".uppercase(locale)
            parts.firstOrNull()?.firstOrNull()?.isLetter() == true ->
                parts[0].take(2).uppercase(locale)
            else -> ""
        }
    }
    val avatarColor = remember(item.threadId, theme.isMonochrome) {
        if (theme.isMonochrome) Color(0xFF52525B)
        else TrashAvatarPalette[abs(item.threadId.hashCode()) % TrashAvatarPalette.size]
    }
    val daysRemaining = remember(item.expiresAt) {
        val remainingMs = (item.expiresAt - System.currentTimeMillis()).coerceAtLeast(0L)
        ceil(remainingMs / (24.0 * 60.0 * 60.0 * 1000.0)).toInt().coerceIn(1, 30)
    }
    val timeText = remember(item.deletedAt, settings.dateFormat) {
        DateFormatter.formatDate(
            timestampMs = item.deletedAt,
            format = settings.dateFormat
        )
    }

    SelectionRow(
        selected = isSelected,
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(theme.accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = stringResource(R.string.privacy_lock_selected),
                    tint = theme.accentText,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            ContactAvatar(
                name = item.title,
                address = item.subtitle ?: item.threadId,
                size = avatarSize
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    color = theme.textPrimary,
                    fontSize = scaledSp(16f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = timeText,
                    color = theme.textMuted,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.previewText,
                    color = theme.textSecondary,
                    fontSize = scaledSp(14f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(theme.hoverBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${daysRemaining}d left",
                        color = theme.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
