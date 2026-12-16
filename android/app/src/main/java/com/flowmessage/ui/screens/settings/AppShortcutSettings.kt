package com.flowmessage.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.flowmessage.R
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.ShortcutSelection
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
internal fun AppShortcutSettings(settings: AppSettings, viewModel: SettingsViewModel, onShowSelection: () -> Unit) {
    val accent = LocalFlowTheme.current.accent
    val enabled = settings.recentConversationShortcuts
    SettingsSectionCard(
        title = stringResource(R.string.app_shortcuts),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        SettingsRow(
            title = stringResource(R.string.recent_conversation_shortcuts),
            subtitle = stringResource(R.string.recent_conversation_shortcuts_summary),
            icon = Icons.Outlined.Edit,
            iconColor = accent,
            hugeIcon = R.drawable.hi_pencil_edit02,
            type = SettingsRowType.TOGGLE,
            isEnabled = enabled,
            onToggle = { checked -> viewModel.updateSettings { it.copy(recentConversationShortcuts = checked) } }
        )
        SettingsRow(
            title = stringResource(R.string.shortcut_conversation_selection),
            subtitle = stringResource(settings.shortcutSelection.titleRes),
            icon = Icons.Outlined.Schedule,
            iconColor = accent,
            enabled = enabled,
            onClick = onShowSelection
        )
        SettingsRow(
            title = stringResource(R.string.shortcut_contact_photos),
            subtitle = stringResource(R.string.shortcut_contact_photos_summary),
            icon = Icons.Outlined.PhotoLibrary,
            iconColor = accent,
            enabled = enabled,
            type = SettingsRowType.TOGGLE,
            isEnabled = settings.shortcutContactPhotos,
            showDivider = false,
            onToggle = { checked -> viewModel.updateSettings { it.copy(shortcutContactPhotos = checked) } }
        )
    }
}

@Composable
internal fun AppShortcutSelectionModal(
    settings: AppSettings,
    visible: Boolean,
    onDismiss: () -> Unit,
    onSelect: (ShortcutSelection) -> Unit
) {
    SettingsSelectionModal(
        visible = visible && settings.recentConversationShortcuts,
        title = stringResource(R.string.shortcut_conversation_selection),
        subtitle = stringResource(R.string.shortcut_conversation_selection_summary),
        onDismiss = onDismiss
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            items(ShortcutSelection.entries, key = { it.name }) { selection ->
                SettingsSelectionCard(
                    title = stringResource(selection.titleRes),
                    description = stringResource(if (selection == ShortcutSelection.RECENT)
                        R.string.shortcut_recently_messaged_summary else R.string.shortcut_frequently_messaged_summary),
                    isSelected = selection == settings.shortcutSelection,
                        onClick = { onSelect(selection) }
                )
            }
        }
    }
}

private val ShortcutSelection.titleRes: Int
    get() = when (this) {
        ShortcutSelection.RECENT -> R.string.shortcut_recently_messaged
        ShortcutSelection.FREQUENT -> R.string.shortcut_frequently_messaged
    }
