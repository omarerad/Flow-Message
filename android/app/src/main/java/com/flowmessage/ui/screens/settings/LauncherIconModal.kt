package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import com.flowmessage.data.model.LauncherIconStyle
import com.flowmessage.system.LauncherIcon
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
internal fun LauncherIconModal(
    visible: Boolean,
    selectedIcon: LauncherIconStyle,
    onSelect: (LauncherIconStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val resources = LocalResources.current
    val theme = LocalFlowTheme.current

    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.appearance_launcher_icon),
        subtitle = stringResource(R.string.appearance_launcher_icon_description),
        onDismiss = onDismiss
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            items(LauncherIconStyle.entries, key = { it.name }) { icon ->
                val option = LauncherIcon.options.getValue(icon)
                val preview = remember(option.preview, resources) {
                    ResourcesCompat.getDrawable(resources, option.preview, null)
                        ?.toBitmap(192, 192)?.asImageBitmap()
                }
                val banner = launcherBanner(icon)
                SettingsSelectionCard(
                    title = option.label,
                    description = banner.description,
                    isSelected = icon == selectedIcon,
                    bannerColor = lerp(theme.surfaceSolid, banner.color, 0.08f),
                    hasPreview = true,
                    minHeight = SettingsDimensions.ThemeStyleBannerMinHeight,
                    showSelectedBorder = true,
                    onClick = { onSelect(icon) }
                ) {
                    ScenicWaveArtwork(
                        baseColor = lerp(theme.surfaceSolid, banner.color, 0.42f),
                        waveBackColor = lerp(theme.surfaceSolid, banner.color, 0.72f),
                        waveFrontColor = lerp(theme.surfaceSolid, banner.color, 0.22f),
                        glowColor = theme.surfaceSolid,
                        modifier = Modifier.matchParentSize()
                    )
                    if (preview != null) {
                        Image(
                            bitmap = preview,
                            contentDescription = null,
                            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 20.dp)
                                .size(68.dp).clip(RoundedCornerShape(16.dp))
                        )
                    }
                }
            }
        }
    }
}

private data class LauncherBanner(val description: String, val color: Color)

private fun launcherBanner(icon: LauncherIconStyle): LauncherBanner = when (icon) {
    LauncherIconStyle.DEFAULT -> LauncherBanner("Classic blue chat bubble", Color(0xFF578FE0))
    LauncherIconStyle.RETRO -> LauncherBanner("Pixel-art chat bubble in blue and cyan", Color(0xFF5654C9))
    LauncherIconStyle.CORAL_WAVE -> LauncherBanner("Coral and red with a charcoal bubble", Color(0xFFEF655B))
    LauncherIconStyle.LIME_WAVE -> LauncherBanner("Bright lime with deep green waves", Color(0xFF90C944))
    LauncherIconStyle.OCEAN_WAVE -> LauncherBanner("Sky blue with teal and blue waves", Color(0xFF3E9ACD))
    LauncherIconStyle.CREAM_WAVE -> LauncherBanner("Warm cream with coral and navy waves", Color(0xFFEF7866))
    LauncherIconStyle.TANGERINE -> LauncherBanner("Orange and red on warm cream", Color(0xFFF69538))
    LauncherIconStyle.EMBER -> LauncherBanner("Red and cream on charcoal", Color(0xFFB94C4B))
    LauncherIconStyle.MINT -> LauncherBanner("Lime and forest green on mint", Color(0xFF65B878))
    LauncherIconStyle.SUNSET -> LauncherBanner("Coral and peach on plum", Color(0xFFBB5A7D))
    LauncherIconStyle.LAGOON -> LauncherBanner("Indigo and turquoise on pale aqua", Color(0xFF40B4AF))
}
