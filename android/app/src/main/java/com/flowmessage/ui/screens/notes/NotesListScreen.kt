package com.flowmessage.ui.screens.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.flowmessage.ui.components.BatchDeleteActions
import com.flowmessage.ui.components.ItemSelectionHeader
import com.flowmessage.ui.components.ItemSelectionSurface
import com.flowmessage.ui.components.rememberItemSelectionBackdrop

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import android.content.res.Resources
import com.flowmessage.R
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.data.local.MessageReminder
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.Note
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.system.PrivacyCredential
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.ChatPrivacyGate
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.FlowSearchBar
import com.flowmessage.ui.components.MaterialVariant
import com.flowmessage.ui.components.LocalInteractionFeedback
import com.flowmessage.ui.components.LocalPrivacyState
import com.flowmessage.ui.components.ReminderFlow
import com.flowmessage.ui.components.ReminderPage
import com.flowmessage.ui.components.SettingsHeader
import com.flowmessage.ui.components.reminderDate
import com.flowmessage.ui.components.reminderRepeat
import com.flowmessage.ui.components.statusLabel
import com.flowmessage.ui.navigation.Route
import com.flowmessage.ui.screens.settings.SegmentedTabPill
import com.flowmessage.ui.screens.settings.SegmentedTabRow
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.motionItem
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.hazeSourceContent
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.ui.theme.clearLiquidGlassFaceTint
import com.kyant.backdrop.catalog.components.LiquidButton
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun NotesListScreen(
    onBack: () -> Unit,
    onOpenNote: (noteId: String) -> Unit,
    onSendAsMessage: (prefillText: String) -> Unit,
    onOpenChat: (Route.Chat) -> Unit,
    showReminders: Boolean = false,
    detailsId: String? = null,
    active: Boolean = true,
    notesGrant: Long = -1L,
    onNotesVerified: (Long) -> Unit = {},
    remindersGrant: Long = -1L,
    onRemindersVerified: (Long) -> Unit = {},
    onOpenReminder: ((String) -> Unit)? = null,
    viewModel: NotesViewModel = hiltViewModel()
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val resources = LocalResources.current
    val focusManager = LocalFocusManager.current
    val allNotes by viewModel.notes.collectAsState()
    val filteredNotes by viewModel.filteredNotes.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val toastState = rememberToastState()

    val reminderManager = viewModel.reminders
    val reminderItems by reminderManager.reminders.collectAsState(emptyList())
    val reminderSettings by reminderManager.appSettings.collectAsState(AppSettings())
    val feedback = LocalInteractionFeedback.current
    val initialPage = if (showReminders) 1 else 0
    val pagerState = rememberPagerState(initialPage = initialPage) { 2 }
    val notesScroll = rememberLazyListState()
    val remindersScroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val remindersTab = pagerState.settledPage == 1
    var reminderPage by remember(detailsId) { mutableStateOf<ReminderPage?>(detailsId?.let { ReminderPage.Details(it) }) }
    var deleteTarget by remember { mutableStateOf<Note?>(null) }
    val privacy = LocalPrivacyState.current
    var localRemindersGrant by remember { mutableLongStateOf(-1L) }
    val notesAllowed = !privacy.options.privatePagesLocked || notesGrant == privacy.epoch
    val remindersAllowed = !privacy.hasLockedChats || remindersGrant == privacy.epoch || localRemindersGrant == privacy.epoch
    val tabAllowed = if (remindersTab) remindersAllowed else notesAllowed
    val selection = if (remindersTab) viewModel.reminderSelection else viewModel.noteSelection
    val selectionIds by selection.ids.collectAsState()
    val eligibleIds = remember(remindersTab, reminderItems, filteredNotes) {
        if (remindersTab) reminderItems.map { it.id } else filteredNotes.map { it.id }
    }
    val selectedIds = selectionIds.intersect(eligibleIds.toSet())
    val selecting = tabAllowed && selectedIds.isNotEmpty()
    val (selectionBackdropSource, selectionBackdrop) = rememberItemSelectionBackdrop()
    BackHandler(enabled = selecting) { selection.clear() }

    fun openTab(page: Int) {
        focusManager.clearFocus()
        scope.launch {
            if (motion.allowsMovement) pagerState.animateScrollToPage(page)
            else pagerState.scrollToPage(page)
        }
    }

    fun openNewNote() {
        focusManager.clearFocus()
        viewModel.triggerClickHaptic()
        onOpenNote("new")
    }

    var previousPage by remember { mutableIntStateOf(pagerState.settledPage) }
    LaunchedEffect(pagerState.settledPage) {
        if (previousPage != pagerState.settledPage) {
            if (previousPage == 0) {
                viewModel.noteSelection.clear()
                deleteTarget = null
            } else {
                viewModel.reminderSelection.clear()
                reminderPage = null
            }
            previousPage = pagerState.settledPage
            focusManager.clearFocus()
            feedback?.feedback(HapticAction.TAB_CHANGE)
        }
    }
    LaunchedEffect(active) {
        if (!active) localRemindersGrant = -1L
    }

    LaunchedEffect(selecting) {
        if (selecting) focusManager.clearFocus()
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            toastState.show(msg, type = ToastType.NOTE)
            viewModel.clearToast()
        }
    }

    val containerBg = when {
        theme.style == SurfaceStyle.RETRO -> theme.bg
        theme.isWallpaperActive -> {
            // The title, tabs and section labels sit directly on the wallpaper.
            theme.bg.copy(alpha = if (theme.isDark) 0.65f else 0.73f)
        }
        theme.style == SurfaceStyle.SOLID -> theme.bg
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        Column(modifier = Modifier.fillMaxSize().then(selectionBackdropSource)) {
            if (selecting) ItemSelectionHeader(
                count = selectedIds.size,
                allSelected = selectedIds.size == eligibleIds.size,
                onClear = selection::clear,
                onSelectAll = { selection.selectAll(eligibleIds) },
                modifier = Modifier.statusBarsPadding(),
                verticalPadding = 4.dp
            ) else SettingsHeader(
                title = resources.getString(R.string.notes_reminders),
                onBack = onBack,
                rightAction = if (!remindersTab && notesAllowed && allNotes.isNotEmpty()) {
                    {
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (theme.isDark) Color.White.copy(alpha = 0.08f)
                                    else Color.Black.copy(alpha = 0.05f)
                                )
                                .padding(horizontal = 10.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = allNotes.size.toString(),
                                color = theme.accent,
                                fontSize = scaledSp(13f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    null
                }
            )

            SegmentedTabRow(Modifier.selectableGroup().padding(horizontal = 20.dp, vertical = 8.dp)) {
                listOf(stringResource(R.string.notes_title), stringResource(R.string.reminders)).forEachIndexed { index, label ->
                    val selectedTab = pagerState.currentPage == index
                    SegmentedTabPill(label, selectedTab, {
                        if (!selectedTab) openTab(index)
                    }, Modifier.weight(1f).semantics {
                        selected = selectedTab
                        role = Role.Tab
                    })
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                beyondViewportPageCount = 1,
                userScrollEnabled = tabAllowed
            ) { page ->
                if (page == 1 && remindersAllowed) {
                    val reminderSelection = if (remindersTab) selectedIds else emptySet()
                    ReminderList(reminderItems, reminderSettings, reminderSelection, remindersScroll, onSelect = viewModel.reminderSelection::toggle, onOpen = {
                        feedback?.feedback(HapticAction.OPEN_MESSAGE_DETAILS)
                        if (onOpenReminder != null) onOpenReminder(it) else reminderPage = ReminderPage.Details(it)
                    }, onDelete = {
                        feedback?.feedback(HapticAction.MODAL_OPEN)
                        reminderPage = ReminderPage.Delete(it)
                    })
                } else if (page == 0 && notesAllowed) {
                    Column(Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .padding(top = 8.dp, bottom = 12.dp)
                        ) {
                            FlowSearchBar(
                                value = searchQuery,
                                onValueChange = viewModel::setSearchQuery,
                                placeholder = stringResource(R.string.notes_search),
                                showFocusBorder = false
                            )
                        }

                        if (filteredNotes.isEmpty()) {
                            val isSearching = searchQuery.trim().isNotEmpty()
                            NotesEmptyState(
                                icon = if (isSearching) Icons.Outlined.Search else Icons.Outlined.Description,
                                title = if (isSearching) stringResource(R.string.notes_no_matches) else stringResource(R.string.notes_empty),
                                description = if (isSearching) {
                                    stringResource(R.string.notes_no_matching_query, searchQuery)
                                } else {
                                    stringResource(R.string.notes_empty_description)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                if (!isSearching) {
                                    Spacer(modifier = Modifier.height(24.dp))
                                    Button(
                                        onClick = ::openNewNote,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = theme.accent,
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.notes_create),
                                            fontSize = scaledSp(14.5f),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                state = notesScroll,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .hazeSourceContent(),
                                contentPadding = PaddingValues(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 4.dp,
                                    bottom = 100.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(filteredNotes, key = { it.id }) { note ->
                                    Box(modifier = motionItem(motion)) {
                                        NoteCardItem(
                                            note = note,
                                            selected = !remindersTab && note.id in selectedIds,
                                            selecting = !remindersTab && selecting,
                                            onSelect = { viewModel.noteSelection.toggle(note.id) },
                                            onClick = {
                                                if (selecting) {
                                                    viewModel.noteSelection.toggle(note.id)
                                                } else {
                                                    viewModel.triggerClickHaptic()
                                                    onOpenNote(note.id)
                                                }
                                            },
                                            onSendAsMessage = {
                                                viewModel.triggerClickHaptic()
                                                val text = note.content.trim()
                                                if (text.isEmpty()) {
                                                    viewModel.showToast(resources.getString(R.string.notes_empty_send))
                                                } else {
                                                    onSendAsMessage(text)
                                                }
                                            },
                                            onDeleteClick = { deleteTarget = note }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!remindersTab && notesAllowed && !selecting && !pagerState.isScrollInProgress &&
            (allNotes.isNotEmpty() || searchQuery.isNotBlank())
        ) {
            val actionModifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
                .padding(end = 20.dp, bottom = 22.dp)
            val actionContent: @Composable (Color) -> Unit = { foreground ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = foreground, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.notes_new), color = foreground, fontSize = scaledSp(14.5f), fontWeight = FontWeight.SemiBold)
                }
            }
            if (selectionBackdrop != null) {
                LiquidButton(
                    onClick = ::openNewNote,
                    backdrop = selectionBackdrop,
                    modifier = actionModifier,
                    isInteractive = motion.allowsMovement,
                    surfaceColor = theme.clearLiquidGlassFaceTint,
                    height = 56.dp
                ) {
                    actionContent(theme.textPrimary)
                }
            } else {
                ExtendedFloatingActionButton(
                    onClick = ::openNewNote,
                    containerColor = theme.accent,
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = actionModifier
                ) { actionContent(Color.White) }
            }
        }

        BatchDeleteActions(
            ids = if (tabAllowed) selectedIds else emptySet(),
            title = if (remindersTab) resources.getString(R.string.notes_delete_selected_reminders) else resources.getString(R.string.notes_delete_selected_notes),
            description = { count ->
                if (remindersTab) {
                    resources.getString(R.string.notes_delete_reminders_prompt, count)
                } else {
                    resources.getString(R.string.notes_delete_notes_prompt, count)
                }
            },
            backdrop = selectionBackdrop,
            onDelete = { viewModel.deleteSelectedItems(it, remindersTab) }
        )

        ActionConfirmDialog(
            visible = !remindersTab && notesAllowed && deleteTarget != null,
            title = stringResource(R.string.notes_delete),
            description = resources.getString(R.string.notes_delete_named_prompt, deleteTarget?.title?.trim()?.takeIf { it.isNotEmpty() } ?: resources.getString(R.string.notes_untitled)),
            confirmLabel = stringResource(R.string.notes_delete),
            isDestructive = true,
            icon = ConfirmIconType.TRASH,
            onConfirm = {
                deleteTarget?.let { viewModel.deleteNote(it.id) }
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )

        ReminderFlow(reminderPage.takeIf { remindersTab && remindersAllowed }, reminderManager, { reminderPage = it }, onOpenChat) { message, type ->
            toastState.show(message, type = type)
        }

        ToastHost(
            toastState = toastState,
            modifier = Modifier.navigationBarsPadding()
        )

        if (active && !tabAllowed) key(remindersTab) {
            ChatPrivacyGate(
                credential = if (remindersTab) PrivacyCredential.CHAT else PrivacyCredential.APP,
                required = true,
                title = if (remindersTab) resources.getString(R.string.notes_protected_reminders) else resources.getString(R.string.notes_protected_notes),
                onVerified = if (remindersTab) ({
                    localRemindersGrant = it
                    onRemindersVerified(it)
                }) else onNotesVerified,
                onCancel = {
                    if (pagerState.settledPage == initialPage) onBack() else openTab(initialPage)
                }
            ) {}
        }
    }
}

@Composable
private fun NoteCardItem(
    note: Note,
    selected: Boolean,
    selecting: Boolean,
    onSelect: () -> Unit,
    onClick: () -> Unit,
    onSendAsMessage: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val untitled = stringResource(R.string.notes_untitled)
    val title = note.title.trim().ifEmpty { untitled }
    val snippet = note.content.trim().ifEmpty { stringResource(R.string.notes_no_content) }
    val resources = LocalResources.current
    val dateLabel = remember(note.updatedAt, resources.configuration.locales) { formatNoteRelativeDate(resources, note.updatedAt) }
    NotesCard(title, snippet, listOf(dateLabel), stringResource(R.string.notes_delete), onClick, onDeleteClick, onSendAsMessage,
        selected = selected, selecting = selecting, onSelect = onSelect)
}

@Composable
private fun NotesCard(
    title: String,
    snippet: String,
    lines: List<String>,
    deleteLabel: String,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onSendAsMessage: (() -> Unit)? = null,
    reminder: Boolean = false,
    selected: Boolean = false,
    selecting: Boolean = false,
    onSelect: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    ThemedMaterial(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.selected = selected }
            .combinedClickable(
                onClick = onClick,
                hapticFeedbackEnabled = false,
                onLongClickLabel = stringResource(R.string.notes_select_item),
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSelect()
                }
            ),
        variant = MaterialVariant.SURFACE,
        shape = RoundedCornerShape(20.dp),
        allowLiquidGlass = reminder,
        // The list is captured for modal backdrops. Its glass cards must not sample that capture.
        glassBackdropWallpaperOnly = reminder
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            ItemSelectionSurface(selected, cornerRadius = 16.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = if (onSendAsMessage == null) 55.dp else 88.dp)
            ) {
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontSize = scaledSp(16.5f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = snippet,
                    color = theme.textSecondary,
                    fontSize = scaledSp(14f),
                    lineHeight = scaledSp(20f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                lines.forEach { line ->
                    Text(line, color = theme.textMuted, fontSize = scaledSp(12f), fontWeight = FontWeight.Medium)
                }
            }

            if (!selecting) Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onSendAsMessage != null) IconButton(onClick = onSendAsMessage) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Send,
                        contentDescription = stringResource(R.string.notes_send_as_message),
                        tint = theme.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = deleteLabel,
                        tint = theme.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NotesEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {}
) {
    val theme = LocalFlowTheme.current
    val resources = LocalResources.current
    Box(modifier.fillMaxWidth().padding(horizontal = 36.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(
                    if (theme.isMonochrome) {
                        if (theme.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
                    } else theme.accent.copy(alpha = 0.12f)
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = if (theme.isMonochrome) theme.textPrimary else theme.accent,
                    modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(title, color = theme.textPrimary, fontSize = scaledSp(20f), fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(description, color = theme.textSecondary, fontSize = scaledSp(14.5f), lineHeight = scaledSp(21f),
                textAlign = TextAlign.Center)
            action()
        }
    }
}

@Composable
private fun ReminderList(
    reminders: List<MessageReminder>,
    settings: AppSettings,
    selectedIds: Set<String>,
    listState: LazyListState,
    onSelect: (String) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val theme = LocalFlowTheme.current
    val resources = LocalResources.current
    val motion = LocalMotionConfig.current
    if (reminders.isEmpty()) {
        NotesEmptyState(Icons.Outlined.Notifications, stringResource(R.string.widget_reminders_empty),
            stringResource(R.string.reminders_empty_description), Modifier.fillMaxSize())
        return
    }

    val sections = remember(reminders) {
        val (attention, healthy) = reminders.partition { it.schedulingError != null }
        val (pending, completed) = healthy.partition { it.active }
        val (upcoming, active) = pending.sortedBy { it.nextAt }.partition { it.nextIndex == 0 }
        listOf(
            R.string.widget_reminder_upcoming to upcoming,
            R.string.reminders_active to active,
            R.string.reminders_attention to attention.sortedBy { it.nextAt },
            R.string.reminders_completed to completed.sortedByDescending { it.completedAt }
        ).filter { it.second.isNotEmpty() }
    }
    LazyColumn(
        Modifier.fillMaxSize().hazeSourceContent(),
        state = listState,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        sections.forEach { (title, entries) ->
            item(key = title) {
                Text(stringResource(title), color = theme.textSecondary, fontSize = scaledSp(14f), fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp))
            }
            items(entries, key = { it.id }) { entry ->
                val lines = buildList {
                    val time = entry.nextAt?.let { resources.getString(R.string.reminder_next_line, reminderDate(resources, it, settings)) }
                        ?: entry.completedAt?.let { reminderDate(resources, it, settings) }
                    if (time != null) add(time)
                    add(reminderRepeat(resources, entry.count, entry.intervalMinutes))
                    val status = entry.statusLabel(resources)
                    add(if (entry.active && entry.delivered > 0) resources.getString(R.string.reminder_delivery_progress, status, entry.delivered, entry.count) else status)
                    entry.schedulingError?.let { add(it) }
                }
                Box(motionItem(motion)) {
                    NotesCard(entry.sender, entry.body, lines, stringResource(R.string.reminders_delete),
                        onClick = { if (selectedIds.isEmpty()) onOpen(entry.id) else onSelect(entry.id) },
                        onDeleteClick = { onDelete(entry.id) },
                        reminder = true,
                        selected = entry.id in selectedIds,
                        selecting = selectedIds.isNotEmpty(),
                        onSelect = { onSelect(entry.id) }
                    )
                }
            }
        }
    }
}

private fun formatNoteRelativeDate(resources: Resources, timestampMs: Long): String {
    val nowMs = System.currentTimeMillis()
    val diffMs = nowMs - timestampMs
    if (diffMs < 60_000L) return resources.getString(R.string.notes_just_now)
    if (diffMs < 3_600_000L) return resources.getString(R.string.notes_minutes_ago, (diffMs / 60_000L).coerceAtLeast(1))

    val dateCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val nowCal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val sameYear = dateCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
    val sameDay = sameYear && dateCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)

    val timeStr = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampMs))
    if (sameDay) return resources.getString(R.string.widget_reminders_today, timeStr)

    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        add(Calendar.DAY_OF_YEAR, -1)
    }
    val isYesterday = dateCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
        dateCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR)
    if (isYesterday) return resources.getString(R.string.relative_yesterday_time, timeStr)

    val pattern = if (sameYear) "MMM d" else "MMM d, yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestampMs))
}
