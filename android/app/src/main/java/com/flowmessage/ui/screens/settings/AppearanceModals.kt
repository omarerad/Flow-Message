package com.flowmessage.ui.screens.settings

import com.flowmessage.ui.theme.localizedDescription
import com.flowmessage.ui.theme.localizedName
import androidx.annotation.StringRes
import com.flowmessage.R

import com.flowmessage.data.model.CollectionTheme
import com.flowmessage.data.model.CustomAppTheme
import com.flowmessage.ui.theme.CollectionColors

import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.MotionSprings
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import com.flowmessage.ui.theme.scaledSp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.ButtonDefaults
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowmessage.ui.components.verticalFadingEdges
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.BubbleTextSize
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import com.flowmessage.ui.components.MessageBubble
import com.flowmessage.data.model.DesignPresets
import com.flowmessage.data.model.FontSizeOption
import com.flowmessage.data.model.HomeHeaderLayout
import com.flowmessage.data.model.ImportedFont
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.ThemeMode
import com.flowmessage.data.model.ThemePalette
import com.flowmessage.ui.theme.FontRegistry
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.MaxDisplayFontScalePercent
import com.flowmessage.ui.theme.liquidGlass
import com.flowmessage.ui.theme.RetroThemes
import com.flowmessage.ui.theme.parseColorHex
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class StyleOptionMeta(
    val style: SurfaceStyle,
    @get:StringRes val label: Int,
    @get:StringRes val description: Int
)

internal val STYLE_OPTIONS = listOf(
    StyleOptionMeta(SurfaceStyle.SOLID, R.string.style_solid, R.string.style_solid_desc),
    StyleOptionMeta(SurfaceStyle.MICA, R.string.style_blur, R.string.style_blur_desc),
    StyleOptionMeta(SurfaceStyle.FROSTED_BLUR, R.string.style_frosted, R.string.style_frosted_desc),
    StyleOptionMeta(SurfaceStyle.MONOCHROME, R.string.style_mono, R.string.style_mono_desc),
    StyleOptionMeta(SurfaceStyle.RETRO, R.string.style_retro, R.string.style_retro_desc)
)

@Composable
fun ChooseStyleModal(
    visible: Boolean,
    currentStyle: SurfaceStyle,
    settings: AppSettings,
    onSelectStyle: (SurfaceStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val normalized = if (currentStyle == SurfaceStyle.BLUR) SurfaceStyle.MICA else currentStyle
    val theme = LocalFlowTheme.current
    val accentColor = if (theme.isMonochrome || theme.isRetro || theme.isMaterialYou) {
        theme.accent
    } else {
        parseColorHex(settings.accentColor)
    }

    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.style_select),
        subtitle = stringResource(R.string.style_selector_desc),
        icon = Icons.Outlined.Layers,
        onDismiss = onDismiss
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            items(STYLE_OPTIONS, key = { it.style.name }) { option ->
                val (bannerBg, bannerText, bannerSubText) = styleBannerColorsFor(
                    style = option.style,
                    isDark = theme.isDark,
                    retroThemeId = settings.retroThemeId,
                    fallbackBg = theme.surfaceSolid,
                    fallbackText = theme.textPrimary,
                    fallbackSubText = theme.textSecondary
                )
                SettingsSelectionCard(
                    title = stringResource(option.label),
                    description = stringResource(option.description),
                    isSelected = normalized == option.style,
                    bannerColor = bannerBg,
                    bannerTextColor = bannerText,
                    bannerSecondaryTextColor = bannerSubText,
                    hasPreview = true,
                    minHeight = SettingsDimensions.ThemeStyleBannerMinHeight,
                    onClick = {
                        onSelectStyle(option.style)
                        onDismiss()
                    }
                ) {
                    StyleMiniAppPreview(
                        style = option.style,
                        isDark = theme.isDark,
                        accentColor = accentColor,
                        retroThemeId = settings.retroThemeId,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SettingsDimensions.ThemeStyleBannerMinHeight)
                    )
                }
            }
        }
    }
}

private fun styleBannerColorsFor(
    style: SurfaceStyle,
    isDark: Boolean,
    retroThemeId: String,
    fallbackBg: Color,
    fallbackText: Color,
    fallbackSubText: Color
): Triple<Color, Color, Color> = when (style) {
    SurfaceStyle.RETRO -> {
        val p = RetroThemes.paletteFor(retroThemeId)
        Triple(p.background, p.mainText, p.secondaryText)
    }
    SurfaceStyle.MONOCHROME -> if (isDark) {
        Triple(Color(0xFF141414), Color(0xFFF5F5F5), Color(0xFFA3A3A3))
    } else {
        Triple(Color(0xFFF5F5F5), Color(0xFF141414), Color(0xFF525252))
    }
    else -> Triple(fallbackBg, fallbackText, fallbackSubText)
}

@Composable
fun ChooseThemeModal(
    visible: Boolean,
    currentMode: ThemeMode,
    accentHex: String,
    isRetroActive: Boolean = false,
    currentRetroThemeId: String = "0x96f",
    currentCollectionThemeId: String? = null,
    currentCustomThemeId: String? = null,
    customThemes: List<CustomAppTheme> = emptyList(),
    onSelectMode: (ThemeMode) -> Unit,
    onSelectRetroTheme: (String) -> Unit = {},
    onSelectCollection: (CollectionTheme) -> Unit = {},
    onOpenThemeMaker: (String?) -> Unit = {},
    restorePosition: Boolean = false,
    startingPalette: ThemePalette? = null,
    onSelectActivePalette: (() -> Unit)? = null,
    onSelectCustomPalette: ((CustomAppTheme) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val motion = LocalMotionConfig.current
    val accent = parseColorHex(accentHex)
    val labels = listOf(
        stringResource(R.string.theme_light), stringResource(R.string.theme_dark),
        stringResource(R.string.style_retro), stringResource(R.string.theme_collections)
    )
    val choosingPalette = onSelectActivePalette != null
    val initialTab = when {
        currentCollectionThemeId != null || currentCustomThemeId != null -> 3
        isRetroActive -> 2
        currentMode.isDark -> 1
        else -> 0
    }
    val pager = rememberPagerState(initialPage = initialTab) { labels.size }
    val scope = rememberCoroutineScope()
    val lightListState = rememberLazyListState()
    val darkListState = rememberLazyListState()
    val retroListState = rememberLazyListState()
    val collectionListState = rememberLazyListState()
    val expansion = remember { Animatable(0f) }
    val initialPalettePageHeight = SettingsDimensions.ThemeStyleBannerMinHeight * 3 +
        SettingsDimensions.ModalListItemSpacing * 3
    val windowHeightPx = LocalWindowInfo.current.containerSize.height
    val themeSheetHeight = with(LocalDensity.current) { windowHeightPx.toDp() * 0.81f }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        if (!restorePosition) {
            pager.scrollToPage(initialTab)
            lightListState.requestScrollToItem(0)
            darkListState.requestScrollToItem(0)
            retroListState.requestScrollToItem(0)
            collectionListState.requestScrollToItem(0)
        }
        if (!choosingPalette) return@LaunchedEffect

        expansion.snapTo(0f)
        snapshotFlow {
            val list = when (pager.settledPage) {
                2 -> retroListState
                3 -> collectionListState
                else -> null
            }
            list != null && (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0)
        }.first { it }
        // Expand once per opening so switching tabs never moves the sheet.
        expansion.animateTo(1f, motion.spatial(MotionSprings.settle()))
    }

    SettingsSelectionModal(
        visible = visible,
        title = if (choosingPalette) stringResource(R.string.theme_starting_palette) else stringResource(R.string.theme_select),
        subtitle = if (choosingPalette) stringResource(R.string.theme_starting_palette_desc) else stringResource(R.string.theme_select_desc),
        maxSheetHeight = if (choosingPalette) 680.dp else themeSheetHeight,
        fixedHeight = !choosingPalette,
        onDismiss = onDismiss,
        bottomContent = if (choosingPalette) null else {
            {
                SettingsModalActionCard(
                    title = stringResource(R.string.theme_create),
                    description = stringResource(R.string.theme_create_desc),
                    modifier = Modifier.padding(
                        start = SettingsDimensions.ModalHorizontalPadding,
                        end = SettingsDimensions.ModalHorizontalPadding,
                        top = SettingsDimensions.ModalListItemSpacing
                    ),
                    onClick = { onOpenThemeMaker(null) }
                )
            }
        }
    ) {
        if (onSelectActivePalette != null) {
            val colors = remember(startingPalette) { CollectionColors(requireNotNull(startingPalette)) }
            Box(Modifier.padding(horizontal = SettingsDimensions.ModalHorizontalPadding).padding(bottom = 8.dp)) {
                CollectionThemeCard(stringResource(R.string.theme_active), stringResource(R.string.theme_active_desc), colors, false) {
                    onSelectActivePalette()
                    onDismiss()
                }
            }
        }
        SegmentedTabRow(
            Modifier.selectableGroup().padding(horizontal = SettingsDimensions.ModalHorizontalPadding).height(48.dp)
        ) {
            labels.forEachIndexed { index, label ->
                val selectedTab = pager.currentPage == index
                SegmentedTabPill(
                    label = label,
                    selected = selectedTab,
                    onClick = {
                        scope.launch {
                            if (motion.allowsMovement) pager.animateScrollToPage(index)
                            else pager.scrollToPage(index)
                        }
                    },
                    modifier = Modifier.weight(if (index == 3) 1.55f else 1f).semantics {
                        selected = selectedTab
                        role = Role.Tab
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().then(
                if (choosingPalette) Modifier.height(initialPalettePageHeight + 120.dp * expansion.value)
                else Modifier.weight(1f)
            )
        ) { tab ->
            val listState = when (tab) {
                0 -> lightListState
                1 -> darkListState
                2 -> retroListState
                else -> collectionListState
            }
            val listModifier = Modifier.fillMaxSize().then(
                if (choosingPalette) Modifier else Modifier.verticalFadingEdges(listState)
            )
            if (tab == 3) {
                LazyColumn(
                    state = listState,
                    modifier = listModifier,
                    contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
                ) {
                    if (customThemes.isNotEmpty()) {
                        item { SettingsSectionTitle(title = stringResource(R.string.theme_my)) }
                        items(customThemes, key = { it.id }) { custom ->
                            val colors = remember(custom.palette) { CollectionColors(custom.palette) }
                            CollectionThemeCard(custom.name, stringResource(R.string.theme_custom), colors, custom.id == currentCustomThemeId) {
                                if (onSelectCustomPalette != null) {
                                    onSelectCustomPalette(custom)
                                    onDismiss()
                                } else {
                                    onOpenThemeMaker(custom.id)
                                }
                            }
                        }
                    }
                    items(CollectionTheme.entries, key = { "collection_${it.id}" }) { preset ->
                        val colors = remember(preset) { CollectionColors(preset) }
                        CollectionThemeCard(
                            stringResource(preset.titleRes), stringResource(preset.descriptionRes),
                            colors, preset.id == currentCollectionThemeId
                        ) {
                            onSelectCollection(preset)
                            onDismiss()
                        }
                    }
                }
            } else if (tab == 2) {
                LazyColumn(
                    state = listState,
                    modifier = listModifier,
                    contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
                ) {
                    items(RetroThemes.ALL, key = { "retro_${it.id}" }) { def ->
                        val palette = remember(def.id) { RetroThemes.paletteFor(def.id) }
                        SettingsSelectionCard(
                            title = def.localizedName(),
                            description = def.localizedDescription(),
                            isSelected = isRetroActive && def.id == currentRetroThemeId,
                            bannerColor = palette.background,
                            bannerTextColor = palette.mainText,
                            bannerSecondaryTextColor = palette.secondaryText,
                            hasPreview = true,
                            minHeight = SettingsDimensions.ThemeStyleBannerMinHeight,
                            onClick = {
                                onSelectRetroTheme(def.id)
                                onDismiss()
                            }
                        ) {
                            ScenicWaveArtwork(
                                baseColor = palette.background,
                                waveBackColor = def.baseSurface ?: palette.surfaceVariant,
                                waveFrontColor = palette.accent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(SettingsDimensions.ThemeStyleBannerMinHeight)
                            )
                        }
                    }
                }
            } else {
                val modesForTab = remember(tab) {
                    ThemeMode.entries.filter { it.isDark == (tab == 1) }
                }
                LazyColumn(
                    state = listState,
                    modifier = listModifier,
                    contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
                ) {
                    items(modesForTab, key = { it.id }) { mode ->
                        val bg = parseColorHex(mode.bgHex)
                        val textPrimary = if (mode.isDark) Color(0xFFF3F4F6) else Color(0xFF111827)
                        val textSecondary = if (mode.isDark) Color(0xFF9CA3AF) else Color(0xFF6B7280)
                        SettingsSelectionCard(
                            title = stringResource(mode.titleRes),
                            description = stringResource(mode.descriptionRes),
                            isSelected = !isRetroActive && currentCollectionThemeId == null &&
                                currentCustomThemeId == null && mode == currentMode,
                            bannerColor = bg,
                            bannerTextColor = textPrimary,
                            bannerSecondaryTextColor = textSecondary,
                            hasPreview = true,
                            minHeight = SettingsDimensions.ThemeStyleBannerMinHeight,
                            onClick = {
                                onSelectMode(mode)
                                onDismiss()
                            }
                        ) {
                            ThemeMiniAppPreview(
                                mode = mode,
                                accent = accent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(SettingsDimensions.ThemeStyleBannerMinHeight)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionThemeCard(
    title: String,
    description: String,
    colors: CollectionColors,
    selected: Boolean,
    onClick: () -> Unit
) {
    SettingsSelectionCard(
        title = title,
        description = description,
        isSelected = selected,
        bannerColor = colors.background,
        bannerTextColor = colors.text,
        bannerSecondaryTextColor = colors.secondary,
        hasPreview = true,
        minHeight = SettingsDimensions.ThemeStyleBannerMinHeight,
        onClick = onClick
    ) {
        CollectionThemeArtwork(
            colors,
            Modifier.fillMaxWidth().height(SettingsDimensions.ThemeStyleBannerMinHeight)
        )
    }
}

@Composable
internal fun CollectionThemeArtwork(colors: CollectionColors, modifier: Modifier = Modifier) {
    ScenicWaveArtwork(
        baseColor = colors.background,
        waveBackColor = colors.card,
        waveFrontColor = colors.accent.copy(alpha = 0.62f),
        glowColor = colors.accent,
        modifier = modifier
    )
}

@Composable
fun TypographyFontModal(
    visible: Boolean,
    settings: AppSettings,
    onSelectPreset: (String) -> Unit,
    onSelectImported: (ImportedFont) -> Unit,
    onImportFontClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val context = LocalContext.current

    val sample = stringResource(R.string.typography_sample)
    val latinSample = stringResource(R.string.typography_latin_sample)
    val preview = if (sample == latinSample) sample else "$sample\n$latinSample"

    val activeFontFamily = remember(settings.customFontName, settings.customFontUri, settings.fontFamily) {
        FontRegistry.resolveFontFamily(
            context = context,
            fontFamilyKey = settings.customFontName ?: settings.fontFamily,
            customFontUri = settings.customFontUri
        )
    }

    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.typography_font),
        subtitle = stringResource(R.string.typography_font_fallback),
        onDismiss = onDismiss,
        topContent = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SettingsDimensions.CompactBannerHeight)
                    .clip(RoundedCornerShape(SettingsDimensions.BannerCardRadius))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                theme.accent.copy(alpha = 0.70f),
                                theme.accent.copy(alpha = 0.35f)
                            )
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = preview,
                    color = Color.White,
                    fontFamily = activeFontFamily,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            items(DesignPresets.FONT_PRESETS, key = { "preset_${it.family}" }) { preset ->
                val isSelected = settings.customFontUri.isNullOrBlank() && preset.matches(settings.fontFamily)
                val fontFamily = remember(preset.family) {
                    FontRegistry.resolveFontFamily(context, preset.family, null)
                }
                SettingsSelectionCard(
                    title = if (preset.family == "System") stringResource(R.string.typography_system) else preset.name,
                    description = sample,
                    descriptionFontFamily = fontFamily,
                    isSelected = isSelected,
                    onClick = {
                        onSelectPreset(preset.family)
                    }
                )
            }

            if (settings.importedFonts.isNotEmpty()) {
                item(key = "imported_hdr") {
                    Text(
                        text = stringResource(R.string.typography_imported),
                        color = theme.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
                items(settings.importedFonts, key = { "imp_${it.uri}" }) { font ->
                    val isSelected = settings.customFontUri == font.uri
                    val fontFamily = remember(font.name, font.uri) {
                        FontRegistry.resolveFontFamily(context, font.name, font.uri)
                    }
                    SettingsSelectionCard(
                        title = font.name,
                        description = sample,
                        descriptionFontFamily = fontFamily,
                        isSelected = isSelected,
                        onClick = {
                            onSelectImported(font)
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onImportFontClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(999.dp),
            border = androidx.compose.foundation.BorderStroke(1.5.dp, theme.accent),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.accent)
        ) {
            Icon(
                imageVector = Icons.Outlined.UploadFile,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.typography_import),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun BubbleTextSizeModal(
    visible: Boolean,
    settings: AppSettings,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val label = stringResource(R.string.bubble_text_size)
    var size by remember(visible) { mutableIntStateOf(settings.bubbleTextSizeSp.coerceIn(BubbleTextSize.range)) }
    SettingsSelectionModal(
        visible = visible,
        title = label,
        subtitle = stringResource(R.string.bubble_text_size_summary),
        icon = Icons.Outlined.FormatSize,
        onDismiss = onDismiss,
        bottomContent = {
            Column(Modifier.fillMaxWidth().padding(horizontal = SettingsDimensions.ModalHorizontalPadding)) {
                SettingsStepSlider(
                    label = label,
                    value = size,
                    range = BubbleTextSize.range,
                    unit = " sp",
                    onValueChange = { size = it },
                    onValueChangeFinished = { onConfirm(size) },
                    modifier = Modifier.padding(vertical = 8.dp)
                )
                OutlinedButton(
                    onClick = {
                        size = BubbleTextSize.DEFAULT
                        onConfirm(size)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    border = androidx.compose.foundation.BorderStroke(1.dp, theme.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.textPrimary)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.appearance_reset_text_size) + " · ${BubbleTextSize.DEFAULT} sp")
                }
            }
        }
    ) {
        // Appearance locks its controls to 100%. Restore chat scaling only inside the preview.
        val scale = settings.customFontScale ?: settings.fontSize.scale
        val density = Density(LocalDensity.current.density, LocalConfiguration.current.fontScale * scale)
        val incoming = stringResource(R.string.bubble_preview_coffee)
        val outgoing = stringResource(R.string.bubble_preview_ten)
        val samples = remember(incoming, outgoing) {
            listOf(
                Message("preview-in", MessageSender.THEM, incoming, ""),
                Message("preview-out", MessageSender.ME, outgoing, "")
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = SettingsDimensions.ModalHorizontalPadding)
                .clip(RoundedCornerShape(SettingsDimensions.SectionCardRadius)).background(theme.bg)
                .verticalScroll(rememberScrollState()).heightIn(min = 160.dp).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
        ) {
            CompositionLocalProvider(LocalDensity provides density) {
                samples.forEach { message ->
                    MessageBubble(
                        message = message, dateFormat = settings.dateFormat, use24HourTime = settings.use24HourTime,
                        smartMessaging = false, showLinkPreviews = false, deliveryReportsEnabled = false,
                        appearance = settings.chatBubbleAppearance, bubbleTextSizeSp = size,
                        interactive = false, compactPreview = true
                    )
                }
            }
        }
    }
}

@Composable
fun DisplayFontSizeModal(
    visible: Boolean,
    initialScale: Float,
    onConfirm: (FontSizeOption, Float?) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val minPercent = 85
    val maxPercent = MaxDisplayFontScalePercent
    var percent by remember(visible) {
        mutableIntStateOf((initialScale * 100).roundToInt().coerceIn(minPercent, maxPercent))
    }
    val presets = FontSizeOption.entries
    fun commitPercent() {
        val scale = percent / 100f
        val nearestPreset = presets.minBy { abs(it.scale - scale) }
        onConfirm(nearestPreset, scale)
    }

    fun choosePreset(option: FontSizeOption) {
        percent = (option.scale * 100).roundToInt()
        onConfirm(option, null)
    }

    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.display_font_size),
        subtitle = stringResource(R.string.appearance_text_size_steps),
        icon = Icons.Outlined.FormatSize,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FontSizePreview(percent, Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding))

            SettingsGroupCard(contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    presets.forEachIndexed { index, option ->
                        val presetPercent = (option.scale * 100).roundToInt()
                        val selected = percent == presetPercent
                        Column(
                            modifier = Modifier.weight(1f)
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { choosePreset(option) }
                                )
                                .semantics { contentDescription = "${option.label}, $presetPercent%" },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier.heightIn(min = 44.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "A",
                                    color = if (selected) Color.White else theme.textPrimary,
                                    fontSize = (16 + index * 4).sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) theme.accent else Color.Transparent)
                                        .padding(horizontal = 14.dp, vertical = 3.dp)
                                        .clearAndSetSemantics {}
                                )
                            }
                            Text(
                                text = "$presetPercent%",
                                modifier = Modifier.clearAndSetSemantics {},
                                color = if (selected) theme.textPrimary else theme.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                SettingsStepSlider(
                    label = stringResource(R.string.display_font_size),
                    value = percent,
                    range = minPercent..maxPercent,
                    unit = "%",
                    onValueChange = { percent = it },
                    onValueChangeFinished = ::commitPercent,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            OutlinedButton(
                onClick = { choosePreset(FontSizeOption.DEFAULT) },
                modifier = Modifier.fillMaxWidth()
                    .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                shape = CircleShape,
                border = androidx.compose.foundation.BorderStroke(1.dp, theme.border),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = theme.textPrimary)
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.appearance_reset_text_size), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun FontSizePreview(percent: Int, modifier: Modifier = Modifier) {
    val theme = LocalFlowTheme.current
    val scale = percent / 100f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SettingsDimensions.CompactBannerHeight)
            .clip(RoundedCornerShape(SettingsDimensions.BannerCardRadius))
            .background(theme.surfaceSolid),
        contentAlignment = Alignment.CenterStart
    ) {
        ScenicWaveArtwork(
            baseColor = lerp(theme.surfaceSolid, theme.accent, 0.12f),
            waveBackColor = lerp(theme.surfaceSolid, theme.accent, 0.25f),
            waveFrontColor = lerp(theme.surfaceSolid, theme.accent, 0.16f),
            glowColor = theme.accent,
            modifier = Modifier.matchParentSize()
        )
        Box(Modifier.matchParentSize().background(settingsBannerFade(theme.surfaceSolid)))
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = stringResource(R.string.appearance_live_preview),
                color = theme.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.typography_sample),
                color = theme.textPrimary,
                fontSize = (15f * scale).sp,
                lineHeight = (21f * scale).sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun HomeLayoutSelectionModal(
    visible: Boolean,
    currentLayout: HomeHeaderLayout,
    onSelect: (HomeHeaderLayout) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val unselectedBackground = androidx.compose.ui.graphics.lerp(theme.surfaceSolid, theme.textPrimary, 0.055f)
    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.appearance_home_layout),
        subtitle = stringResource(R.string.appearance_home_layout_summary),
        icon = Icons.Outlined.Dashboard,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            SettingsSelectionCard(
                title = stringResource(R.string.appearance_layout_regular),
                description = stringResource(R.string.appearance_layout_regular_summary),
                isSelected = currentLayout == HomeHeaderLayout.REGULAR,
                hasPreview = true,
                unselectedBackground = unselectedBackground,
                minHeight = SettingsDimensions.ThemeStyleBannerMinHeight,
                onClick = {
                    onSelect(HomeHeaderLayout.REGULAR)
                    onDismiss()
                }
            ) {
                LayoutMiniPreview(
                    isExpanded = false,
                    modifier = Modifier.size(width = 132.dp, height = 90.dp)
                )
            }

            SettingsSelectionCard(
                title = stringResource(R.string.appearance_layout_expanded),
                description = stringResource(R.string.appearance_layout_expanded_summary),
                isSelected = currentLayout == HomeHeaderLayout.EXPANDED,
                hasPreview = true,
                unselectedBackground = unselectedBackground,
                minHeight = SettingsDimensions.ThemeStyleBannerMinHeight,
                onClick = {
                    onSelect(HomeHeaderLayout.EXPANDED)
                    onDismiss()
                }
            ) {
                LayoutMiniPreview(
                    isExpanded = true,
                    modifier = Modifier.size(width = 132.dp, height = 90.dp)
                )
            }
        }
    }
}

@Composable
internal fun SegmentedTabRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val theme = LocalFlowTheme.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier.fillMaxWidth()
            .clip(shape)
            .liquidGlass(theme.hoverBg, shape, sampleBackdrop = false)
            .border(0.75.dp, theme.border, shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = content
    )
}

@Composable
internal fun SegmentedTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    animateSelection: Boolean = false,
    selectedTextColor: Color = Color.White
) {
    val theme = LocalFlowTheme.current
    val targetBackground = if (selected) theme.accent else Color.Transparent
    val targetText = if (selected) selectedTextColor else theme.textSecondary
    val background = if (animateSelection) androidx.compose.animation.animateColorAsState(
        targetBackground, com.flowmessage.ui.theme.LocalMotionConfig.current.fastEffects(), label = "segmentedTabBackground"
    ).value else targetBackground
    val textColor = if (animateSelection) androidx.compose.animation.animateColorAsState(
        targetText, com.flowmessage.ui.theme.LocalMotionConfig.current.fastEffects(), label = "segmentedTabText"
    ).value else targetText
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = if (animateSelection) scaledSp(13.5f) else 13.5.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
internal fun ScenicWaveArtwork(
    baseColor: Color,
    waveBackColor: Color,
    waveFrontColor: Color,
    glowColor: Color? = null,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.background(baseColor)) {
        val w = size.width
        val h = size.height

        if (glowColor != null) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(w * 0.55f, h * 0.25f),
                    radius = w * 0.65f
                )
            )
        }

        val backPath = Path().apply {
            moveTo(0f, h * 0.62f)
            cubicTo(w * 0.28f, h * 0.40f, w * 0.52f, h * 0.72f, w * 0.76f, h * 0.44f)
            cubicTo(w * 0.88f, h * 0.30f, w * 0.96f, h * 0.36f, w, h * 0.42f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(backPath, color = waveBackColor.copy(alpha = 0.65f))

        val frontPath = Path().apply {
            moveTo(0f, h * 0.82f)
            cubicTo(w * 0.22f, h * 0.68f, w * 0.48f, h * 0.88f, w * 0.72f, h * 0.64f)
            cubicTo(w * 0.86f, h * 0.50f, w * 0.95f, h * 0.58f, w, h * 0.64f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(frontPath, color = waveFrontColor.copy(alpha = 0.78f))
    }
}

@Composable
internal fun StyleMiniAppPreview(
    style: SurfaceStyle,
    isDark: Boolean,
    accentColor: Color,
    retroThemeId: String,
    modifier: Modifier = Modifier
) {
    val retro = remember(retroThemeId) { RetroThemes.paletteFor(retroThemeId) }

    when (style) {
        SurfaceStyle.RETRO -> {
            Box(
                modifier = modifier.background(retro.background),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        color = Color(0xFFEC4899).copy(alpha = 0.45f),
                        radius = size.width * 0.32f,
                        center = Offset(size.width * 0.35f, size.height * 0.35f)
                    )
                    drawCircle(
                        color = Color(0xFFA855F7).copy(alpha = 0.40f),
                        radius = size.width * 0.28f,
                        center = Offset(size.width * 0.72f, size.height * 0.30f)
                    )
                    drawCircle(
                        color = retro.accent.copy(alpha = 0.35f),
                        radius = size.width * 0.26f,
                        center = Offset(size.width * 0.60f, size.height * 0.78f)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF141218).copy(alpha = 0.88f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ">_",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        SurfaceStyle.FROSTED_BLUR -> {
            ScenicWaveArtwork(
                baseColor = Color(0xFF475569),
                waveBackColor = Color(0xFF64748B),
                waveFrontColor = Color(0xFF334155),
                glowColor = Color(0xFFF1F5F9),
                modifier = modifier
            )
        }
        SurfaceStyle.MICA, SurfaceStyle.BLUR -> {
            ScenicWaveArtwork(
                baseColor = Color(0xFF1E3A5F),
                waveBackColor = Color(0xFF3B6998),
                waveFrontColor = Color(0xFF1B365D),
                glowColor = Color(0xFF93C5FD),
                modifier = modifier
            )
        }
        SurfaceStyle.MONOCHROME -> {
            ScenicWaveArtwork(
                baseColor = Color(0xFF18181B),
                waveBackColor = Color(0xFF27272A),
                waveFrontColor = Color(0xFF09090B),
                glowColor = Color(0xFF71717A),
                modifier = modifier
            )
        }
        SurfaceStyle.SOLID -> {
            ScenicWaveArtwork(
                baseColor = Color(0xFF0A1D42),
                waveBackColor = Color(0xFF13336D),
                waveFrontColor = Color(0xFF081633),
                glowColor = Color(0xFF2563EB),
                modifier = modifier
            )
        }
    }
}

@Composable
internal fun ThemeMiniAppPreview(
    mode: ThemeMode,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val bg = parseColorHex(mode.bgHex)
    val surface = parseColorHex(mode.surfaceHex)
    val tint = when {
        mode.displayName.contains("Sage", ignoreCase = true) -> Color(0xFF6B9E78)
        mode.displayName.contains("Blue", ignoreCase = true) -> Color(0xFF5B8FB9)
        mode.displayName.contains("Rose", ignoreCase = true) -> Color(0xFFB57882)
        mode.isDark -> accent
        else -> Color(0xFF7B93B8)
    }
    ScenicWaveArtwork(
        baseColor = if (mode.isDark) bg else tint.copy(alpha = 0.72f),
        waveBackColor = if (mode.isDark) surface else tint.copy(alpha = 0.85f),
        waveFrontColor = if (mode.isDark) tint.copy(alpha = 0.45f) else bg.copy(alpha = 0.90f),
        glowColor = if (mode.isDark) tint else Color.White,
        modifier = modifier
    )
}

@Composable
internal fun LayoutMiniPreview(
    isExpanded: Boolean,
    modifier: Modifier = Modifier
) {
    val theme = LocalFlowTheme.current
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(theme.bg)
            .border(0.75.dp, theme.border, shape)
            .padding(6.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (isExpanded) {
            Spacer(modifier = Modifier.height(12.dp))
        }
        Text(
            text = stringResource(R.string.app_name),
            color = theme.textPrimary,
            fontSize = if (isExpanded) 8.5.sp else 7.5.sp,
            fontWeight = FontWeight.Bold
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(theme.searchBg)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(theme.accent)
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(5.dp)
                    .clip(RoundedCornerShape(2.5.dp))
                    .background(theme.textPrimary.copy(alpha = 0.25f))
            )
        }
        if (!isExpanded) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(theme.hoverBg)
                )
                Box(
                    modifier = Modifier
                        .weight(0.7f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(2.5.dp))
                        .background(theme.textPrimary.copy(alpha = 0.18f))
                )
            }
        }
    }
}
