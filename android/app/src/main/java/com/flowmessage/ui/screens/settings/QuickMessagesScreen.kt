package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.R
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.QuickMessage
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.BottomActionBar
import com.flowmessage.ui.components.BottomBarAction
import com.flowmessage.ui.components.LocalInteractionFeedback
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.rememberItemSelectionBackdrop
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
internal fun QuickMessagesScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val (actionBackdropSource, actionBackdrop) = rememberItemSelectionBackdrop()
    var draft by remember { mutableStateOf<QuickMessage?>(null) }
    var editing by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<QuickMessage?>(null) }
    var editorSession by remember { mutableIntStateOf(0) }
    fun openEditor(item: QuickMessage) {
        draft = item
        editorSession++
        editing = true
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPageLayout(title = stringResource(R.string.quick_messages), onBack = onBack) { headerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(actionBackdropSource)
                    .verticalScroll(rememberScrollState()).padding(top = headerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .padding(top = 16.dp, bottom = 86.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ThemedMaterial(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    allowLiquidGlass = true,
                    glassBackdropWallpaperOnly = true
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Say more. Type less.",
                            color = theme.textPrimary,
                            fontSize = scaledSp(17f),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.quick_message_overview),
                            color = theme.textSecondary,
                            fontSize = scaledSp(12.5f)
                        )
                    }
                }
                SettingsSectionCard(title = stringResource(R.string.quick_preferences), contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingsRow(
                        title = stringResource(R.string.text_shortcuts),
                        subtitle = stringResource(R.string.text_shortcuts_description),
                        icon = Icons.Outlined.ShortText,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_text,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.textShortcutsEnabled,
                        onToggle = { enabled ->
                            viewModel.updateSettings { it.copy(textShortcutsEnabled = enabled) }
                        }
                    )
                    SettingsRow(
                        title = stringResource(R.string.quick_message_bar),
                        subtitle = stringResource(R.string.quick_message_bar_description),
                        icon = Icons.Outlined.ShortText,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_message01,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.quickMessageBarEnabled,
                        showDivider = false,
                        onToggle = { enabled ->
                            viewModel.updateSettings { it.copy(quickMessageBarEnabled = enabled) }
                        }
                    )
                }
                SettingsSectionTitle(title = stringResource(R.string.saved_quick_messages))
                settings.quickMessages.forEachIndexed { index, item ->
                    SettingsGroupCard(contentPadding = PaddingValues(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                Modifier.weight(1f).clickable { openEditor(item) }.padding(vertical = 12.dp)
                            ) {
                                Text(
                                    item.shortcut,
                                    color = theme.textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = scaledSp(15f)
                                )
                                if (item.label.isNotBlank()) {
                                    Text(item.label, color = theme.accent, fontSize = scaledSp(12f))
                                }
                                Text(
                                    item.message,
                                    color = theme.textSecondary,
                                    fontSize = scaledSp(13f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (settings.quickMessages.size > 1) {
                                IconButton(enabled = index > 0, onClick = { viewModel.moveQuickMessage(item.id, -1) }) {
                                    AppIcon(Icons.Outlined.KeyboardArrowUp, "Move ${item.shortcut} up")
                                }
                                IconButton(
                                    enabled = index < settings.quickMessages.lastIndex,
                                    onClick = { viewModel.moveQuickMessage(item.id, 1) }
                                ) {
                                    AppIcon(Icons.Outlined.KeyboardArrowDown, "Move ${item.shortcut} down")
                                }
                            }
                            IconButton(onClick = { pendingDelete = item }) {
                                AppIcon(
                                    Icons.Outlined.DeleteOutline,
                                    "Delete ${item.shortcut}",
                                    tint = theme.dangerColor,
                                    hugeIcon = R.drawable.hi_delete02,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        if (!editing) {
            BottomActionBar(
                backdrop = actionBackdrop,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) { foreground ->
                BottomBarAction(stringResource(R.string.add_quick_message), Icons.Outlined.Add, foreground, enabled = true,
                    onClick = { openEditor(QuickMessage(UUID.randomUUID().toString(), "", "")) },
                    modifier = Modifier.weight(1f))
            }
        }
        draft?.let { item ->
            key(editorSession) {
                QuickMessageEditor(
                    visible = editing,
                    draft = item,
                    isNew = item.shortcut.isEmpty(),
                    onSave = viewModel::saveQuickMessage,
                    onDismiss = { editing = false }
                )
            }
        }
        ActionConfirmDialog(
            visible = pendingDelete != null,
            title = stringResource(R.string.delete_quick_message),
            description = stringResource(R.string.quick_message_delete_prompt, pendingDelete?.shortcut.orEmpty()),
            confirmLabel = stringResource(R.string.delete),
            onConfirm = {
                pendingDelete?.let { viewModel.deleteQuickMessage(it.id) }
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
private fun QuickMessageEditor(
    visible: Boolean,
    draft: QuickMessage,
    isNew: Boolean,
    onSave: suspend (QuickMessage) -> String?,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var shortcut by remember(draft) { mutableStateOf(draft.shortcut) }
    var message by remember(draft) { mutableStateOf(draft.message) }
    var label by remember(draft) { mutableStateOf(draft.label) }
    var showInBar by remember(draft) { mutableStateOf(draft.showInBar) }
    var saving by remember(draft) { mutableStateOf(false) }
    var error by remember(draft) { mutableStateOf<String?>(null) }

    SettingsSelectionModal(
        visible = visible,
        title = if (isNew) stringResource(R.string.add_quick_message) else stringResource(R.string.edit_quick_message),
        subtitle = "",
        avoidKeyboard = true,
        onDismiss = { if (!saving) onDismiss() }
    ) {
        Column(Modifier.padding(horizontal = SettingsDimensions.ModalHorizontalPadding)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsTextField(
                    value = shortcut,
                    onValueChange = { if (it.length <= 64) { shortcut = it; error = null } },
                    label = stringResource(R.string.quick_message_shortcut),
                    placeholder = "idcam",
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving
                )
                SettingsTextField(
                    value = message,
                    onValueChange = { if (it.length <= 4_000) { message = it; error = null } },
                    label = stringResource(R.string.quick_message_body),
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 5,
                    enabled = !saving
                )
                SettingsTextField(
                    value = label,
                    onValueChange = { if (it.length <= 80) label = it },
                    label = stringResource(R.string.quick_message_label),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !saving
                )
                SettingsRow(
                    title = stringResource(R.string.quick_message_show_in_bar),
                    subtitle = stringResource(R.string.quick_message_show_in_bar_description),
                    icon = Icons.Outlined.Notifications,
                    iconColor = theme.accent,
                    hugeIcon = R.drawable.hi_message01,
                    type = SettingsRowType.TOGGLE,
                    isEnabled = showInBar,
                    showDivider = false,
                    onToggle = { if (!saving) showInBar = it }
                )
                error?.let { Text(it, color = theme.dangerColor, fontSize = scaledSp(12f)) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(enabled = !saving, onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Button(enabled = !saving, onClick = {
                    if (!saving) {
                        saving = true
                        focus.clearFocus()
                        scope.launch {
                            try {
                                error = onSave(draft.copy(shortcut = shortcut, message = message, label = label, showInBar = showInBar))
                                if (error == null) {
                                    feedback?.feedback(HapticAction.SUCCESS)
                                    onDismiss()
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                feedback?.error()
                                error = "Couldn’t save the quick message. Try again."
                            } finally {
                                saving = false
                            }
                        }
                    }
                }) { Text(stringResource(R.string.save)) }
            }
        }
    }
}
