package com.flowmessage.ui.screens.notes

import androidx.compose.material3.TextButton
import com.flowmessage.data.model.Note
import com.flowmessage.ui.guide.GuideSkipButton
import com.flowmessage.ui.theme.accentForeground
import kotlinx.coroutines.CancellationException

import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.launch

@Composable
fun NoteEditorScreen(
    noteId: String,
    onBack: () -> Unit,
    onSendAsMessage: (prefillText: String) -> Unit,
    viewModel: NotesViewModel = hiltViewModel(),
    manualDraft: Note? = null,
    onSkipGuide: (() -> Unit)? = null
) {
    val theme = LocalFlowTheme.current
    val editorState by viewModel.editorState.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val toastState = rememberToastState()
    val coroutineScope = rememberCoroutineScope()
    val titleFocusRequester = remember { FocusRequester() }

    var showDeleteModal by remember { mutableStateOf(false) }
    var savingDraft by remember { mutableStateOf(false) }
    val emptyNote = stringResource(R.string.notes_empty_send)
    val saveFailed = stringResource(R.string.guide_note_save_failed)

    LaunchedEffect(noteId) {
        viewModel.loadNoteForEditor(noteId, manualDraft)
    }

    LaunchedEffect(noteId, editorState.isLoaded) {
        if (noteId == "new" && editorState.isLoaded) {
            runCatching { titleFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            toastState.show(msg, type = ToastType.NOTE)
            viewModel.clearToast()
        }
    }

    val handleBack: () -> Unit = {
        viewModel.triggerClickHaptic()
        if (manualDraft != null) {
            if (!savingDraft) onBack()
        } else {
            coroutineScope.launch {
                viewModel.flushEditorSave()
                onBack()
            }
        }
    }

    BackHandler(onBack = handleBack)

    val containerBg = if (manualDraft != null) {
        theme.surfaceSolid
    } else if (!theme.isWallpaperActive && theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        theme.bg
    } else {
        Color.Transparent
    }

    val headerIconColor = if (theme.style != SurfaceStyle.SOLID && theme.style != SurfaceStyle.RETRO && theme.isDark) {
        Color.White
    } else {
        theme.textPrimary
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header with Saved/Saving Status Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) theme.bg else Color.Transparent)
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = handleBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                        contentDescription = stringResource(R.string.back),
                        tint = headerIconColor
                    )
                }

                // Center Status Pill
                val pillBg = if (editorState.isSaving) {
                    theme.warningColor.copy(alpha = 0.16f)
                } else if (theme.isMonochrome) {
                    if (theme.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
                } else {
                    theme.accent.copy(alpha = 0.12f)
                }
                val pillContentColor = if (editorState.isSaving) {
                    if (theme.isMonochrome) theme.textSecondary else theme.warningColor
                } else {
                    theme.accent
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(pillBg)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (manualDraft == null) Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = pillContentColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = when {
                            manualDraft != null -> stringResource(R.string.guide_note_draft)
                            editorState.isSaving -> stringResource(R.string.notes_saving)
                            else -> stringResource(R.string.notes_saved)
                        },
                        color = pillContentColor,
                        fontSize = scaledSp(12f),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (manualDraft != null) {
                    TextButton(
                        enabled = editorState.isLoaded && !savingDraft &&
                            (editorState.title.isNotBlank() || editorState.content.isNotBlank()),
                        onClick = {
                            savingDraft = true
                            coroutineScope.launch {
                                try {
                                    viewModel.flushEditorSave()
                                    onBack()
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    toastState.show(saveFailed, type = ToastType.ERROR)
                                } finally {
                                    savingDraft = false
                                }
                            }
                        }
                    ) { Text(stringResource(R.string.save), color = theme.accentForeground) }
                } else Box(modifier = Modifier.width(48.dp), contentAlignment = Alignment.CenterEnd) {
                    if (editorState.noteId != null) {
                        IconButton(onClick = { showDeleteModal = true }) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.notes_delete),
                                tint = theme.dangerColor
                            )
                        }
                    }
                }
            }

            HorizontalDivider(
                color = if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
                thickness = 0.5.dp
            )

            // Editor Scroll Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .padding(bottom = 96.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (editorState.title.isEmpty()) {
                        Text(
                            text = stringResource(R.string.notes_editor_title),
                            color = theme.textMuted,
                            fontSize = scaledSp(24f),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    BasicTextField(
                        value = editorState.title,
                        onValueChange = viewModel::onEditorTitleChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = theme.textPrimary,
                            fontSize = scaledSp(24f),
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        ),
                        cursorBrush = SolidColor(theme.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(titleFocusRequester)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 320.dp)
                ) {
                    if (editorState.content.isEmpty()) {
                        Text(
                            text = stringResource(R.string.notes_editor_placeholder),
                            color = theme.textMuted,
                            fontSize = scaledSp(16.5f),
                            lineHeight = scaledSp(25f)
                        )
                    }
                    BasicTextField(
                        value = editorState.content,
                        onValueChange = viewModel::onEditorContentChange,
                        textStyle = TextStyle(
                            color = theme.textPrimary.copy(alpha = 0.92f),
                            fontSize = scaledSp(16.5f),
                            lineHeight = scaledSp(25f)
                        ),
                        cursorBrush = SolidColor(theme.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 320.dp)
                    )
                }
            }
        }

        // Send as Message FAB
        if (manualDraft == null) ExtendedFloatingActionButton(
            onClick = {
                viewModel.triggerClickHaptic()
                coroutineScope.launch {
                    viewModel.flushEditorSave()
                    val textToSend = viewModel.editorState.value.content.trim()
                    if (textToSend.isEmpty()) {
                        viewModel.showToast(emptyNote)
                    } else {
                        onSendAsMessage(textToSend)
                    }
                }
            },
            containerColor = theme.accent,
            contentColor = theme.accentText,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .imePadding()
                .padding(end = 20.dp, bottom = 22.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.Send,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.notes_send_as_message),
                fontSize = scaledSp(14.5f),
                fontWeight = FontWeight.SemiBold
            )
        }

        if (onSkipGuide != null) {
            GuideSkipButton(onSkipGuide, Modifier.align(Alignment.BottomStart).navigationBarsPadding().imePadding().padding(16.dp))
        }

        ActionConfirmDialog(
            visible = showDeleteModal,
            title = stringResource(R.string.notes_delete),
            description = stringResource(R.string.notes_delete_named_prompt, editorState.title.trim().ifEmpty { stringResource(R.string.notes_untitled) }),
            confirmLabel = stringResource(R.string.notes_delete),
            isDestructive = true,
            icon = ConfirmIconType.TRASH,
            onConfirm = {
                showDeleteModal = false
                viewModel.deleteCurrentEditorNote(onDeleted = onBack)
            },
            onDismiss = { showDeleteModal = false }
        )

        ToastHost(
            toastState = toastState,
            modifier = Modifier.navigationBarsPadding()
        )
    }
}
