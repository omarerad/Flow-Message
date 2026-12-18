package com.flowmessage.ui.screens.archived

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import com.flowmessage.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Unarchive
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.SwipeAction
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.ContextMenuPopup
import com.flowmessage.ui.components.ConversationRow
import com.flowmessage.ui.components.FlowSearchBar
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.screens.home.HomeToastKind
import com.flowmessage.ui.screens.home.HomeUiEvent
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.hazeSourceContent
import com.flowmessage.ui.theme.scaledSp

private data class ArchivedConfirmDialogState(
    val title: String,
    val description: String,
    val confirmLabel: String,
    val icon: ConfirmIconType = ConfirmIconType.TRASH,
    val isDestructive: Boolean = true,
    val onConfirm: () -> Unit
)

@Composable
fun ArchivedScreen(
    onBack: () -> Unit,
    onOpenChat: (threadId: String) -> Unit,
    onShowToast: (String, ToastType) -> Unit,
    viewModel: ArchivedViewModel = hiltViewModel()
) {
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val theme = LocalFlowTheme.current
    var contextConv by remember { mutableStateOf<Conversation?>(null) }
    var contextAnchor by remember { mutableStateOf<Rect?>(null) }
    var confirmState by remember { mutableStateOf<ArchivedConfirmDialogState?>(null) }

    BackHandler(enabled = uiState.isSelectionMode) {
        viewModel.clearSelection()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HomeUiEvent.ShowToast -> {
                    val toastType = when (event.kind) {
                        HomeToastKind.DELETE -> ToastType.DELETE
                        HomeToastKind.ERROR -> ToastType.ERROR
                        HomeToastKind.SUCCESS -> ToastType.SUCCESS
                        HomeToastKind.INFO -> ToastType.INFO
                    }
                    onShowToast(event.message, toastType)
                }
            }
        }
    }

    val containerBg = if (!theme.isWallpaperActive &&
        (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO)
    ) {
        theme.bg
    } else {
        Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (uiState.isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = viewModel::clearSelection) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.cancel_selection),
                            tint = theme.textPrimary
                        )
                    }
                    Text(
                        text = resources.getString(R.string.blocking_selected, uiState.selectedIds.size),
                        color = theme.textPrimary,
                        fontSize = scaledSp(16f),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 6.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = viewModel::selectAll) {
                        Icon(
                            imageVector = Icons.Outlined.CheckBox,
                            contentDescription = stringResource(R.string.select_all),
                            tint = theme.textPrimary
                        )
                    }
                    IconButton(onClick = viewModel::unarchiveSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Unarchive,
                            contentDescription = resources.getString(R.string.archive_unarchive_selected),
                            tint = theme.accent
                        )
                    }
                    IconButton(
                        onClick = {
                            val count = uiState.selectedIds.size
                            confirmState = ArchivedConfirmDialogState(
                                title = resources.getString(R.string.home_delete_selected_title),
                                description = resources.getString(R.string.home_delete_selected_threads, count),
                                confirmLabel = resources.getString(R.string.delete),
                                icon = ConfirmIconType.TRASH,
                                isDestructive = true,
                                onConfirm = {
                                    confirmState = null
                                    viewModel.deleteSelected()
                                }
                            )
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = resources.getString(R.string.delete_selected),
                            tint = theme.dangerColor
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                            contentDescription = stringResource(R.string.back),
                            tint = theme.textPrimary
                        )
                    }
                    Text(
                        text = stringResource(R.string.archived),
                        color = theme.textPrimary,
                        fontSize = scaledSp(20f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 6.dp)
                    )
                    if (uiState.totalArchivedCount > 0) {
                        Text(
                            text = "${uiState.totalArchivedCount}",
                            color = theme.textSecondary,
                            fontSize = scaledSp(13f),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                    }
                }
            }

            if (uiState.totalArchivedCount > 0 || uiState.searchQuery.isNotBlank()) {
                FlowSearchBar(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = resources.getString(R.string.archive_search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }

            if (uiState.conversations.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .hazeSourceContent()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(theme.hoverBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Archive,
                                contentDescription = null,
                                tint = theme.textSecondary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = if (uiState.searchQuery.isNotBlank()) {
                                "No matching archived conversations"
                            } else {
                                "Nothing archived yet"
                            },
                            color = theme.textPrimary,
                            fontSize = scaledSp(17f),
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (uiState.searchQuery.isNotBlank()) {
                                "Try a different name, number, or message keyword."
                            } else {
                                "Conversations you archive will appear here."
                            },
                            color = theme.textSecondary,
                            fontSize = scaledSp(13.5f),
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
                    contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                ) {
                    items(
                        items = uiState.conversations,
                        key = { it.id },
                        contentType = { "archived_conversation_row" }
                    ) { conv ->
                        ConversationRow(
                            conversation = conv,
                            showProfilePhotos = uiState.settings.showProfilePhotos,
                            useUnreadDot = uiState.settings.useUnreadDot,
                            smartMessaging = uiState.settings.smartMessaging,
                            use24HourTime = uiState.settings.use24HourTime,
                            leftSwipeAction = SwipeAction.ARCHIVE,
                            rightSwipeAction = SwipeAction.DELETE,
                            isSelected = conv.id in uiState.selectedIds,
                            isSelectionMode = uiState.isSelectionMode,
                            isContextMenuOpen = contextConv?.id == conv.id,
                            onClick = { onOpenChat(conv.id) },
                            onLongPress = { rect ->
                                contextAnchor = rect
                                contextConv = conv
                            },
                            onToggleSelect = { viewModel.toggleSelect(conv.id) },
                            onExecuteSwipeAction = { action, target ->
                                when (action) {
                                    SwipeAction.ARCHIVE -> viewModel.unarchiveConversation(target, fromSwipe = true)
                                    SwipeAction.DELETE -> {
                                        confirmState = ArchivedConfirmDialogState(
                                            title = resources.getString(R.string.chat_delete_conversation),
                                            description = resources.getString(R.string.home_delete_named_thread, target.title),
                                            confirmLabel = resources.getString(R.string.chat_delete_conversation),
                                            icon = ConfirmIconType.TRASH,
                                            isDestructive = true,
                                            onConfirm = {
                                                confirmState = null
                                                viewModel.deleteConversation(target.id)
                                            }
                                        )
                                    }
                                    else -> Unit
                                }
                            }
                        )
                    }
                }
            }
        }

        ContextMenuPopup(
            visible = contextConv != null,
            conversation = contextConv,
            anchorRect = contextAnchor,
            onDismiss = { contextConv = null },
            onTogglePin = { id ->
                uiState.conversations.firstOrNull { it.id == id }?.let(viewModel::togglePin)
            },
            onSetRead = viewModel::setConversationRead,
            onSelect = { id ->
                viewModel.startSelection(id)
            },
            onToggleArchive = { id ->
                uiState.conversations.firstOrNull { it.id == id }?.let(viewModel::unarchiveConversation)
            },
            onDelete = { id ->
                val target = uiState.conversations.firstOrNull { it.id == id }
                val name = target?.title ?: "this contact"
                confirmState = ArchivedConfirmDialogState(
                    title = resources.getString(R.string.chat_delete_conversation),
                    description = resources.getString(R.string.home_delete_named_thread, name),
                    confirmLabel = resources.getString(R.string.chat_delete_conversation),
                    icon = ConfirmIconType.TRASH,
                    isDestructive = true,
                    onConfirm = {
                        confirmState = null
                        viewModel.deleteConversation(id)
                    }
                )
            },
            onToast = { msg -> onShowToast(msg, ToastType.ERROR) }
        )

        val activeConfirm = confirmState
        ActionConfirmDialog(
            visible = activeConfirm != null,
            title = activeConfirm?.title.orEmpty(),
            description = activeConfirm?.description.orEmpty(),
            confirmLabel = activeConfirm?.confirmLabel ?: "Confirm",
            isDestructive = activeConfirm?.isDestructive ?: true,
            icon = activeConfirm?.icon ?: ConfirmIconType.TRASH,
            onConfirm = { activeConfirm?.onConfirm?.invoke() },
            onDismiss = { confirmState = null }
        )
    }
}
