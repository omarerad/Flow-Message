package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun WallpaperBackgroundModal(
    visible: Boolean,
    choosingPicture: Boolean,
    wallpaperEnabled: Boolean,
    customSelected: Boolean,
    hasCustomPicture: Boolean,
    onUseSystem: () -> Unit,
    onUseSaved: () -> Unit,
    onChoosePicture: () -> Unit,
    onResetPicture: () -> Unit,
    onShowCustom: () -> Unit,
    onShowSources: () -> Unit,
    onDismiss: () -> Unit
) {
    SettingsSelectionModal(
        visible = visible,
        title = if (choosingPicture) "Custom Picture" else "Wallpaper Background",
        subtitle = if (choosingPicture) "Choose an image for the app background." else "Choose your wallpaper source.",
        onDismiss = if (choosingPicture) onShowSources else onDismiss,
        onNavigateBack = if (choosingPicture) onShowSources else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsDimensions.ModalHorizontalPadding)
                .then(if (choosingPicture) Modifier else Modifier.selectableGroup()),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            if (choosingPicture) {
                SettingsModalActionCard(
                    title = if (hasCustomPicture) "Change Picture" else "Choose Picture",
                    onClick = onChoosePicture
                )
                if (hasCustomPicture) {
                    SettingsModalActionCard(
                        title = stringResource(R.string.wallpaper_reset),
                        onClick = onResetPicture
                    )
                }
            } else {
                SettingsSelectionCard(
                    title = stringResource(R.string.wallpaper_use_system),
                    description = stringResource(R.string.wallpaper_use_system_description),
                    isSelected = wallpaperEnabled && !customSelected,
                    onClick = {
                        onUseSystem()
                        onDismiss()
                    }
                ) {}
                SettingsSelectionCard(
                    title = stringResource(R.string.wallpaper_use_custom),
                    description = stringResource(R.string.wallpaper_use_custom_description),
                    isSelected = wallpaperEnabled && customSelected,
                    onClick = {
                        if (hasCustomPicture && (!wallpaperEnabled || !customSelected)) onUseSaved()
                        onShowCustom()
                    }
                ) {}
            }
        }
    }
}
