package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.LocalHazeState
import com.flowmessage.ui.theme.LocalLiquidGlassStyle
import com.flowmessage.ui.theme.hazeSourceContent
import com.flowmessage.ui.theme.liquidGlass
import com.flowmessage.ui.theme.rememberGlassTier
import dev.chrisbanes.haze.HazeState

@Composable
internal fun LiquidGlassStyleModal(
    visible: Boolean,
    settings: AppSettings,
    onSelect: (LiquidGlassStyle) -> Unit,
    onDismiss: () -> Unit
) {
    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.appearance_glass_style),
        subtitle = stringResource(R.string.appearance_glass_style_summary),
        onDismiss = onDismiss
    ) {
        val previewSettings = remember(settings.style) {
            AppSettings(
                style = if (settings.style == SurfaceStyle.RETRO) SurfaceStyle.SOLID else settings.style,
                liquidGlassEnabled = true
            )
        }
        val previewTier = rememberGlassTier(previewSettings)
        val theme = LocalFlowTheme.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .selectableGroup()
                .padding(PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding)),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            for (style in LiquidGlassStyle.entries) {
                val (title, description) = when (style) {
                    LiquidGlassStyle.ACCENTED -> "Accented Glass" to "Matte translucent glass tinted with your accent color."
                    LiquidGlassStyle.CLEAR -> "Clear Liquid Glass" to "A transparent surface with a defined reflective edge."
                    LiquidGlassStyle.FROSTED -> "Frosted Glass" to "Softens background detail while preserving its colors."
                }
                SettingsSelectionCard(
                    title = title,
                    description = description,
                    isSelected = settings.liquidGlassStyle == style,
                    onClick = { onSelect(style) },
                    minHeight = SettingsDimensions.ThemeStyleBannerMinHeight,
                    bannerColor = theme.surfaceSolid,
                    hasPreview = true,
                    showSelectedBorder = true
                ) {
                    GlassStylePreview(style, previewTier, Modifier.matchParentSize())
                }
            }
        }
    }
}

@Composable
private fun GlassStylePreview(style: LiquidGlassStyle, tier: GlassTier, modifier: Modifier) {
    val theme = LocalFlowTheme.current
    val backdrop = remember { HazeState() }
    CompositionLocalProvider(
        LocalHazeState provides backdrop,
        LocalGlassTier provides tier,
        LocalLiquidGlassStyle provides style
    ) {
        val artworkColor = Color(0xFF789AC2)
        Box(modifier, contentAlignment = Alignment.CenterEnd) {
            ScenicWaveArtwork(
                baseColor = lerp(theme.surfaceSolid, artworkColor, 0.46f),
                waveBackColor = lerp(theme.surfaceSolid, artworkColor, 0.83f),
                waveFrontColor = lerp(theme.surfaceSolid, artworkColor, 0.24f),
                glowColor = theme.surfaceSolid,
                modifier = Modifier.matchParentSize().hazeSourceContent()
            )
            Box(
                modifier = Modifier.padding(end = 16.dp).size(76.dp, 44.dp).liquidGlass(
                    tint = theme.surfaceSolid,
                    shape = RoundedCornerShape(50),
                    clearForeground = theme.textPrimary
                )
            )
        }
    }
}
