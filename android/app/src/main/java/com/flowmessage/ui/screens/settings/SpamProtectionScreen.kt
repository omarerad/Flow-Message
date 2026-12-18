package com.flowmessage.ui.screens.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.R
import com.flowmessage.data.model.SpamSensitivity
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType

@Composable
internal fun SpamProtectionScreen(
    onBack: () -> Unit,
    onOpenReports: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    var showSensitivity by rememberSaveable { mutableStateOf(false) }

    SenderPageBackground {
        SettingsPageLayout(title = stringResource(R.string.spam_protection_heading), onBack = onBack) { headerPadding ->
            Column(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(top = headerPadding + SettingsDimensions.ModalListItemSpacing, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
            ) {
                SettingsGroupCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingsRow(
                        title = stringResource(R.string.spam_protection_switch),
                        subtitle = stringResource(R.string.spam_protection_description),
                        icon = Icons.Outlined.VerifiedUser,
                        hugeIcon = R.drawable.hi_shield_check,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.spamProtection,
                        onToggle = { enabled -> viewModel.updateSettings { it.copy(spamProtection = enabled) } }
                    )
                    SettingsRow(
                        title = stringResource(R.string.spam_sensitivity),
                        subtitle = stringResource(settings.spamSensitivity.label()),
                        icon = Icons.Outlined.Tune,
                        hugeIcon = R.drawable.hi_sliders_horizontal,
                        onClick = { showSensitivity = true },
                        showDivider = false
                    )
                }
                SettingsGroupCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingsRow(
                        title = stringResource(R.string.spam_folder),
                        icon = Icons.Outlined.FolderOpen,
                        hugeIcon = R.drawable.hi_folder_open,
                        onClick = onOpenReports,
                        showDivider = false
                    )
                }
            }
        }

        SettingsSelectionModal(
            visible = showSensitivity,
            title = stringResource(R.string.spam_sensitivity),
            subtitle = "",
            onDismiss = { showSensitivity = false }
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = SettingsDimensions.ModalHorizontalPadding)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
            ) {
                SpamSensitivity.entries.forEach { level ->
                    SettingsSelectionCard(
                        title = stringResource(level.label()),
                        description = stringResource(when (level) {
                            SpamSensitivity.CONSERVATIVE -> R.string.spam_conservative_description
                            SpamSensitivity.BALANCED -> R.string.spam_balanced_description
                            SpamSensitivity.AGGRESSIVE -> R.string.spam_aggressive_description
                        }),
                        isSelected = settings.spamSensitivity == level,
                        showSelectedBorder = true,
                        titleMaxLines = 2,
                        descriptionMaxLines = 4,
                        onClick = {
                            viewModel.updateSettings { it.copy(spamSensitivity = level) }
                            showSensitivity = false
                        }
                    )
                }
            }
        }
    }
}

private fun SpamSensitivity.label(): Int = when (this) {
    SpamSensitivity.CONSERVATIVE -> R.string.spam_conservative
    SpamSensitivity.BALANCED -> R.string.spam_balanced
    SpamSensitivity.AGGRESSIVE -> R.string.spam_aggressive
}
