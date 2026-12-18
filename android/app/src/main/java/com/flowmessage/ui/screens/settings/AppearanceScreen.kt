package com.flowmessage.ui.screens.settings

import com.flowmessage.ui.theme.localizedDescription
import com.flowmessage.ui.theme.localizedName
import androidx.compose.ui.res.stringResource
import com.flowmessage.data.model.CollectionTheme
import com.flowmessage.data.model.DesignPresets
import com.flowmessage.data.model.activeCustomTheme
import com.flowmessage.data.model.activeThemePalette
import com.flowmessage.data.model.effectiveSurfaceStyle

import com.flowmessage.R
import com.flowmessage.data.model.BubbleTextSize
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.LocalActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.HorizontalDivider
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.flowmessage.ui.navigation.withoutFontScaling
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.flowmessage.MainActivity
import com.flowmessage.data.model.HomeHeaderLayout
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.system.LauncherIcon
import com.flowmessage.system.SystemNavigator
import com.flowmessage.system.WallpaperRenderMode
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.components.StyledSwitch
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.RetroThemes
import com.flowmessage.ui.theme.TypographyScope
import com.flowmessage.ui.theme.parseColorHex
import kotlin.math.roundToInt

@Composable
fun AppearanceScreen(
    onBack: () -> Unit,
    onOpenChatBubbles: () -> Unit,
    onOpenThemeMaker: (String?) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val currentDensity = LocalDensity.current
    // Lock fontScale to 1.0f on AppearanceScreen so UI remains crisp regardless of scale preview
    CompositionLocalProvider(
        LocalDensity provides remember(currentDensity) { currentDensity.withoutFontScaling() }
    ) {
        TypographyScope(fontScale = 1.0f, isAppearancePage = true) {
            AppearanceScreenContent(
                onBack = onBack,
                onOpenChatBubbles = onOpenChatBubbles,
                onOpenThemeMaker = onOpenThemeMaker,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun AppearanceScreenContent(
    onBack: () -> Unit,
    onOpenChatBubbles: () -> Unit,
    onOpenThemeMaker: (String?) -> Unit,
    viewModel: SettingsViewModel
) {
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val settings by viewModel.settings.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val toastState = rememberToastState()

    val activity = LocalActivity.current as? MainActivity
    val reopenCustomWallpaper = remember(activity) {
        activity?.intent?.getBooleanExtra(SystemNavigator.EXTRA_RESTORE_CUSTOM_WALLPAPER, false) == true
    }
    var showWallpaperModal by rememberSaveable { mutableStateOf(reopenCustomWallpaper) }
    var showCustomWallpaper by rememberSaveable { mutableStateOf(reopenCustomWallpaper) }
    LaunchedEffect(activity) {
        activity?.intent?.removeExtra(SystemNavigator.EXTRA_RESTORE_CUSTOM_WALLPAPER)
    }
    var showLiquidGlassStyleModal by remember { mutableStateOf(false) }
    var showLauncherIconModal by remember { mutableStateOf(false) }
    var showStyleModal by remember { mutableStateOf(false) }
    var showThemeModal by rememberSaveable { mutableStateOf(false) }
    var restoreThemePicker by rememberSaveable { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (restoreThemePicker) showThemeModal = true
    }
    var showColorModal by remember { mutableStateOf(false) }
    var showTypographyModal by remember { mutableStateOf(false) }
    var showFontSizeModal by remember { mutableStateOf(false) }
    var showBubbleTextSize by rememberSaveable { mutableStateOf(false) }
    var showLayoutModal by remember { mutableStateOf(false) }

    val wallpaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importCustomWallpaper(uri)
        }
    }

    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveFileName(context, uri)
            val lower = fileName.lowercase()
            if (lower.endsWith(".ttf") || lower.endsWith(".otf")) {
                viewModel.importCustomFont(uri, fileName.substringBeforeLast('.'))
                showTypographyModal = false
            } else {
                viewModel.showToast(resources.getString(R.string.appearance_choose_font_file))
            }
        }
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            toastState.show(msg, type = ToastType.INFO)
            viewModel.clearToast()
        }
    }

    val effectiveStyle = settings.effectiveSurfaceStyle
    val normalizedStyle = if (effectiveStyle == SurfaceStyle.BLUR) SurfaceStyle.MICA else effectiveStyle
    val selectedCustomTheme = settings.activeCustomTheme
    val selectedCollectionTheme = CollectionTheme.fromId(settings.collectionThemeId)
    val usesPalette = settings.activeThemePalette != null
    val isSolid = normalizedStyle == SurfaceStyle.SOLID
    val canUseMaterialYou = isSolid && !usesPalette
    val isRetro = normalizedStyle == SurfaceStyle.RETRO
    val isWallpaperSupported =
        normalizedStyle == SurfaceStyle.MICA || normalizedStyle == SurfaceStyle.FROSTED_BLUR

    val currentStyleMeta = remember(normalizedStyle) {
        STYLE_OPTIONS.firstOrNull { it.style == normalizedStyle } ?: STYLE_OPTIONS.first()
    }
    val currentRetroName = RetroThemes.fromId(settings.retroThemeId).localizedName()
    val currentFontDisplay = remember(settings.customFontName, settings.fontFamily) {
        cleanFontDisplayName(settings.customFontName ?: settings.fontFamily)
    }
    val currentScalePercent = remember(settings.customFontScale, settings.fontSize) {
        val scale = settings.customFontScale ?: settings.fontSize.scale
        "${(scale * 100f).roundToInt()}%"
    }

    val accentColor = if (usesPalette || theme.isMonochrome || theme.isRetro || theme.isMaterialYou) {
        theme.accent
    } else {
        parseColorHex(settings.accentColor)
    }

    val dividerColor = if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        theme.border
    } else if (theme.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.06f)
    }

    val containerBg = if (!theme.isWallpaperActive && (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO)) {
        theme.bg
    } else {
        Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        SettingsPageLayout(title = stringResource(R.string.appearance), onBack = onBack) { headerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(top = headerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 36.dp)
            ) {
                // SECTION 1: APP STYLE
                SettingsSectionTitle(title = stringResource(R.string.appearance_app_style))

                SettingsBannerCard(
                    hugeIcon = R.drawable.hi_layers01,
                    title = stringResource(currentStyleMeta.label),
                    subtitle = stringResource(currentStyleMeta.description),
                    bannerColor = when (normalizedStyle) {
                        SurfaceStyle.RETRO -> RetroThemes.paletteFor(settings.retroThemeId).background
                        SurfaceStyle.MONOCHROME -> if (theme.isDark) Color(0xFF141414) else Color(0xFFF5F5F5)
                        else -> theme.surfaceSolid
                    },
                    bannerTextColor = if (normalizedStyle == SurfaceStyle.RETRO) {
                        RetroThemes.paletteFor(settings.retroThemeId).mainText
                    } else {
                        theme.textPrimary
                    },
                    bannerSecondaryTextColor = if (normalizedStyle == SurfaceStyle.RETRO) {
                        RetroThemes.paletteFor(settings.retroThemeId).secondaryText
                    } else {
                        theme.textSecondary
                    },
                    onClick = {
                        viewModel.triggerClickHaptic()
                        showStyleModal = true
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    StyleMiniAppPreview(
                        style = normalizedStyle,
                        isDark = theme.isDark,
                        accentColor = accentColor,
                        retroThemeId = settings.retroThemeId,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                SettingsGroupCard {
                    AppearanceEffectRow(
                        title = stringResource(R.string.appearance_wallpaper_background),
                        subtitle = when {
                            !isWallpaperSupported -> "Available with Blur or Frosted Blur."
                            !settings.wallpaperBackground -> stringResource(R.string.appearance_wallpaper_background_description)
                            settings.activeCustomWallpaperUri != null -> "Using a custom picture."
                            theme.wallpaperRenderMode == WallpaperRenderMode.FROSTED_TINT_FALLBACK ->
                                stringResource(R.string.appearance_wallpaper_color_fallback)
                            else -> stringResource(R.string.appearance_wallpaper_system_active)
                        },
                        icon = Icons.Outlined.Wallpaper,
                        enabled = isWallpaperSupported && settings.wallpaperBackground,
                        onToggle = { enabled ->
                            if (!isWallpaperSupported) {
                                viewModel.showToast(resources.getString(R.string.appearance_choose_blur))
                            } else if (activity != null) {
                                viewModel.setWallpaperBackground(enabled, activity::restartForWallpaperToggle)
                            }
                        },
                        onChoose = {
                            if (isWallpaperSupported) {
                                viewModel.triggerClickHaptic()
                                showCustomWallpaper = false
                                showWallpaperModal = true
                            } else viewModel.showToast(resources.getString(R.string.appearance_choose_blur))
                        }
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = dividerColor,
                        thickness = 0.5.dp
                    )
                    AppearanceEffectRow(
                        title = stringResource(R.string.appearance_glass_effect),
                        subtitle = if (selectedCustomTheme != null) "Available when another theme is active."
                            else stringResource(R.string.appearance_glass_description),
                        icon = Icons.Outlined.AutoAwesome,
                        hugeIcon = R.drawable.hi_stars,
                        enabled = selectedCustomTheme == null && settings.liquidGlassEnabled,
                        onToggle = { enabled ->
                            if (selectedCustomTheme == null) {
                                viewModel.updateSettings { it.copy(liquidGlassEnabled = enabled) }
                            } else {
                                viewModel.showToast(resources.getString(R.string.appearance_custom_theme_solid))
                            }
                        },
                        onChoose = {
                            if (selectedCustomTheme == null) {
                                viewModel.triggerClickHaptic()
                                showLiquidGlassStyleModal = true
                            } else {
                                viewModel.showToast(resources.getString(R.string.appearance_custom_theme_solid))
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(SettingsDimensions.BetweenSectionsSpacing))

                // SECTION 2: THEME
                SettingsSectionTitle(title = stringResource(R.string.theme))

                val retroDef = remember(settings.retroThemeId) { RetroThemes.fromId(settings.retroThemeId) }
                val retroPal = remember(settings.retroThemeId) { RetroThemes.paletteFor(settings.retroThemeId) }
                val palette = theme.collectionColors
                val modeBg = palette?.background ?: if (isRetro) retroPal.background else parseColorHex(settings.themeMode.bgHex)
                val modePrimary = palette?.text ?: if (isRetro) retroPal.mainText else if (settings.themeMode.isDark) Color(0xFFF3F4F6) else Color(0xFF111827)
                val modeSecondary = palette?.secondary ?: if (isRetro) retroPal.secondaryText else if (settings.themeMode.isDark) Color(0xFF9CA3AF) else Color(0xFF6B7280)

                SettingsBannerCard(
                    hugeIcon = if (theme.isDark) R.drawable.hi_moon02 else R.drawable.hi_sun01,
                    title = selectedCustomTheme?.name ?: selectedCollectionTheme?.let { stringResource(it.titleRes) }
                        ?: if (isRetro) retroDef.localizedName() else stringResource(settings.themeMode.titleRes),
                    subtitle = if (selectedCustomTheme != null) "Custom theme · Solid"
                        else selectedCollectionTheme?.let { stringResource(it.descriptionRes) } ?: if (isRetro) retroDef.localizedDescription() else stringResource(settings.themeMode.descriptionRes),
                    bannerColor = modeBg,
                    bannerTextColor = modePrimary,
                    bannerSecondaryTextColor = modeSecondary,
                    trailingIconTint = palette?.text ?: Color.White.copy(alpha = 0.85f),
                    onClick = {
                        viewModel.triggerClickHaptic()
                        showThemeModal = true
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    if (palette != null) {
                        CollectionThemeArtwork(palette, Modifier.fillMaxWidth().height(104.dp))
                    } else if (isRetro) {
                        ScenicWaveArtwork(
                            baseColor = retroPal.background,
                            waveBackColor = retroPal.surfaceVariant,
                            waveFrontColor = retroPal.accent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                        )
                    } else {
                        ThemeMiniAppPreview(
                            mode = settings.themeMode,
                            accent = accentColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(104.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                SettingsGroupCard {
                    // Use Material You Design
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = canUseMaterialYou) {
                                viewModel.setMaterialYouEnabled(!settings.materialYouEnabled)
                            }
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = if (canUseMaterialYou) theme.accent else theme.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.appearance_use_material_you),
                                color = if (canUseMaterialYou) theme.textPrimary else theme.textSecondary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (usesPalette) "This theme provides its own colors."
                                    else stringResource(R.string.appearance_material_colors_description),
                                color = theme.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        StyledSwitch(
                            checked = canUseMaterialYou && settings.materialYouEnabled,
                            onCheckedChange = viewModel::setMaterialYouEnabled,
                            enabled = canUseMaterialYou,
                            modifier = Modifier.alpha(if (canUseMaterialYou) 1f else 0.55f)
                        )
                    }

                    HorizontalDivider(color = dividerColor, thickness = 0.5.dp)

                    // Accent Color
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.triggerClickHaptic()
                                when {
                                    selectedCustomTheme != null -> onOpenThemeMaker(selectedCustomTheme.id)
                                    usesPalette -> showThemeModal = true
                                    else -> showColorModal = true
                                }
                            }
                            .padding(top = 12.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Palette,
                            contentDescription = null,
                            tint = if (theme.isMonochrome) theme.textPrimary else Color(0xFFA855F7),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.appearance_accent_color),
                                color = theme.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.appearance_accent_summary),
                                color = theme.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(width = 28.dp, height = 16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(accentColor)
                                .border(1.dp, theme.border, RoundedCornerShape(8.dp))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = theme.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(SettingsDimensions.BetweenSectionsSpacing))

                SettingsSectionTitle(title = stringResource(R.string.appearance_icons))

                SettingsGroupCard {
                    AppearanceActionRow(
                        hugeIcon = R.drawable.hi_grid_view,
                        title = stringResource(R.string.appearance_launcher_icon),
                        icon = Icons.Outlined.Apps,
                        subtitle = stringResource(R.string.appearance_launcher_icon_description),
                        value = LauncherIcon.options.getValue(settings.resolvedLauncherIcon).label,
                        valueColor = theme.textPrimary,
                        onClick = {
                            viewModel.triggerClickHaptic()
                            showLauncherIconModal = true
                        }
                    )
                    HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
                    SettingsRow(
                        hugeIcon = R.drawable.hi_computer_terminal01,
                        title = stringResource(R.string.appearance_retro_icons),
                        subtitle = stringResource(R.string.appearance_retro_icons_description),
                        icon = Icons.Outlined.Terminal,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.usesRetroIcons,
                        onToggle = { enabled ->
                            viewModel.updateSettings {
                                it.copy(
                                    retroIconsOverride = enabled,
                                    launcherIcon = it.resolvedLauncherIcon
                                )
                            }
                        },
                        showDivider = false,
                        contentPadding = PaddingValues(top = 12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(SettingsDimensions.BetweenSectionsSpacing))

                // SECTION 3: TYPOGRAPHY
                SettingsSectionTitle(title = stringResource(R.string.typography))

                SettingsGroupCard {
                    AppearanceActionRow(
                        hugeIcon = R.drawable.hi_text_font,
                        title = stringResource(R.string.typography_font),
                        subtitle = stringResource(R.string.typography_font_sources),
                        icon = Icons.Outlined.TextFields,
                        value = currentFontDisplay,
                        valueColor = accentColor,
                        onClick = {
                            viewModel.triggerClickHaptic()
                            showTypographyModal = true
                        }
                    )
                    HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
                    AppearanceActionRow(
                        hugeIcon = R.drawable.hi_text,
                        title = stringResource(R.string.display_font_size),
                        subtitle = stringResource(R.string.appearance_text_size_summary),
                        icon = Icons.Outlined.FormatSize,
                        value = currentScalePercent,
                        valueColor = accentColor,
                        onClick = {
                            viewModel.triggerClickHaptic()
                            showFontSizeModal = true
                        }
                    )
                    HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
                    AppearanceActionRow(
                        hugeIcon = R.drawable.hi_message01,
                        title = stringResource(R.string.bubble_text_size),
                        subtitle = stringResource(R.string.bubble_text_size_summary),
                        icon = Icons.Outlined.ChatBubbleOutline,
                        value = "${settings.bubbleTextSizeSp.coerceIn(BubbleTextSize.range)} sp",
                        valueColor = accentColor,
                        onClick = {
                            viewModel.triggerClickHaptic()
                            showBubbleTextSize = true
                        }
                    )
                }

                Spacer(modifier = Modifier.height(SettingsDimensions.BetweenSectionsSpacing))

                SettingsSectionTitle(title = stringResource(R.string.chat))

                SettingsGroupCard {
                    AppearanceActionRow(
                        title = stringResource(R.string.appearance_chat_bubbles),
                        subtitle = stringResource(R.string.chat_bubble_style_summary),
                        icon = Icons.Outlined.ChatBubbleOutline,
                        hugeIcon = R.drawable.hi_message01,
                        value = "",
                        valueColor = accentColor,
                        onClick = {
                            viewModel.triggerClickHaptic()
                            onOpenChatBubbles()
                        }
                    )
                    HorizontalDivider(color = dividerColor, thickness = 0.5.dp)
                    SettingsRow(
                        title = stringResource(R.string.appearance_message_send_animation),
                        subtitle = stringResource(R.string.appearance_message_send_animation_description),
                        icon = Icons.Outlined.AutoAwesome,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.messageSendAnimationEnabled,
                        onToggle = viewModel::setMessageSendAnimationEnabled,
                        showDivider = false,
                        contentPadding = PaddingValues(top = 12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(SettingsDimensions.BetweenSectionsSpacing))

                // SECTION 4: LAYOUT
                SettingsSectionTitle(title = stringResource(R.string.layout))

                val isExpanded = settings.homeHeaderLayout == HomeHeaderLayout.EXPANDED
                SettingsBannerCard(
                    hugeIcon = R.drawable.hi_dashboard_square01,
                    title = stringResource(R.string.appearance_home_layout),
                    subtitle = if (isExpanded) {
                        "Expanded (Lower, spacious position)"
                    } else {
                        "Regular (Standard position)"
                    },
                    bannerColor = theme.surfaceSolid,
                    onClick = {
                        viewModel.triggerClickHaptic()
                        showLayoutModal = true
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    LayoutMiniPreview(
                        isExpanded = isExpanded,
                        modifier = Modifier.size(width = 112.dp, height = 74.dp)
                    )
                }

            }
        }

        WallpaperBackgroundModal(
            visible = showWallpaperModal && isWallpaperSupported,
            choosingPicture = showCustomWallpaper,
            wallpaperEnabled = settings.wallpaperBackground,
            customSelected = settings.activeCustomWallpaperUri != null,
            hasCustomPicture = settings.customWallpaperUri != null,
            onUseSystem = { viewModel.selectWallpaperSource(useSystem = true) },
            onUseSaved = { viewModel.selectWallpaperSource(useSystem = false) },
            onChoosePicture = { wallpaperPickerLauncher.launch(arrayOf("image/*")) },
            onResetPicture = viewModel::clearCustomWallpaper,
            onShowCustom = { showCustomWallpaper = true },
            onShowSources = { showCustomWallpaper = false },
            onDismiss = { showWallpaperModal = false }
        )

        LiquidGlassStyleModal(
            visible = showLiquidGlassStyleModal,
            settings = settings,
            onSelect = { style ->
                viewModel.triggerClickHaptic()
                viewModel.updateSettings { it.copy(liquidGlassStyle = style) }
                showLiquidGlassStyleModal = false
            },
            onDismiss = { showLiquidGlassStyleModal = false }
        )

        LauncherIconModal(
            visible = showLauncherIconModal,
            selectedIcon = settings.resolvedLauncherIcon,
            onSelect = { icon ->
                viewModel.triggerClickHaptic()
                viewModel.updateSettings { it.copy(launcherIcon = icon) }
                showLauncherIconModal = false
            },
            onDismiss = { showLauncherIconModal = false }
        )

        ChooseStyleModal(
            visible = showStyleModal,
            currentStyle = effectiveStyle,
            settings = settings,
            onSelectStyle = {
                if (selectedCustomTheme != null) viewModel.showToast(resources.getString(R.string.appearance_material_choose_another))
                else viewModel.setStyle(it)
            },
            onDismiss = { showStyleModal = false }
        )

        ChooseThemeModal(
            visible = showThemeModal,
            currentMode = settings.themeMode,
            accentHex = settings.accentColor,
            isRetroActive = isRetro,
            currentRetroThemeId = settings.retroThemeId,
            currentCollectionThemeId = settings.collectionThemeId,
            currentCustomThemeId = settings.activeCustomThemeId,
            customThemes = settings.customThemes,
            onSelectCollection = viewModel::setCollectionTheme,
            onOpenThemeMaker = { id ->
                restoreThemePicker = true
                showThemeModal = false
                onOpenThemeMaker(id)
            },
            restorePosition = restoreThemePicker,
            onSelectMode = { mode ->
                viewModel.setThemeMode(mode)
                if (settings.style == SurfaceStyle.RETRO) {
                    viewModel.setStyle(SurfaceStyle.SOLID)
                }
            },
            onSelectRetroTheme = { id ->
                viewModel.setRetroThemeId(id)
                if (!isRetro) {
                    viewModel.setStyle(SurfaceStyle.RETRO)
                }
            },
            onDismiss = {
                showThemeModal = false
                restoreThemePicker = false
            }
        )

        AccentColorPickerDialog(
            visible = showColorModal,
            currentHex = settings.accentColor,
            materialYouEnabled = settings.materialYouEnabled,
            isSolidStyle = isSolid,
            materialYouAccentColor = theme.accent,
            onToggleMaterialYou = { enabled ->
                if (isSolid) {
                    viewModel.setMaterialYouEnabled(enabled)
                } else {
                    viewModel.showToast(resources.getString(R.string.appearance_choose_solid_first))
                }
            },
            onSelectAccent = { name, hex -> viewModel.setAccentColor(name, hex) },
            onDismiss = { showColorModal = false }
        )

        TypographyFontModal(
            visible = showTypographyModal,
            settings = settings,
            onSelectPreset = { viewModel.setFontPreset(it) },
            onSelectImported = { viewModel.selectImportedFont(it) },
            onImportFontClick = { fontPickerLauncher.launch(arrayOf("*/*")) },
            onDismiss = { showTypographyModal = false }
        )

        DisplayFontSizeModal(
            visible = showFontSizeModal,
            initialScale = settings.customFontScale ?: settings.fontSize.scale,
            onConfirm = { option, scale -> viewModel.setFontSize(option, scale) },
            onDismiss = { showFontSizeModal = false }
        )

        BubbleTextSizeModal(
            visible = showBubbleTextSize,
            settings = settings,
            onConfirm = { size ->
                viewModel.triggerClickHaptic()
                viewModel.updateSettings { it.copy(bubbleTextSizeSp = size) }
            },
            onDismiss = { showBubbleTextSize = false }
        )

        HomeLayoutSelectionModal(
            visible = showLayoutModal,
            currentLayout = settings.homeHeaderLayout,
            onSelect = { viewModel.setHomeHeaderLayout(it) },
            onDismiss = { showLayoutModal = false }
        )

        ToastHost(
            toastState = toastState,
            modifier = Modifier.navigationBarsPadding()
        )
    }
}

@Composable
private fun AppearanceLeadingIcon(
    image: ImageVector,
    tint: Color = LocalFlowTheme.current.accent,
    hugeIcon: Int = 0
) {
    Icon(
        imageVector = image,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.padding(end = 16.dp).size(22.dp),
        hugeIcon = hugeIcon
    )
}

@Composable
private fun AppearanceEffectRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onChoose: () -> Unit,
    hugeIcon: Int = 0
) {
    val theme = LocalFlowTheme.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = "Configure $title", onClick = onChoose)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppearanceLeadingIcon(icon, hugeIcon = hugeIcon)
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = theme.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = theme.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .size(30.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = theme.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        StyledSwitch(
            checked = enabled,
            onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = title }
        )
    }
}

@Composable
private fun AppearanceActionRow(
    title: String,
    subtitle: String,
    value: String,
    valueColor: Color,
    icon: ImageVector? = null,
    hugeIcon: Int = 0,
    onClick: () -> Unit
) {
    val theme = LocalFlowTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) AppearanceLeadingIcon(icon, hugeIcon = hugeIcon)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = theme.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = theme.textSecondary,
                fontSize = 12.sp
            )
        }
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = theme.textSecondary,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun cleanFontDisplayName(name: String?): String {
    if (name.isNullOrBlank() ||
        name.equals("System", ignoreCase = true) ||
        name.equals("System Font", ignoreCase = true) ||
        name.equals("Default", ignoreCase = true)
    ) {
        return "System Font"
    }
    val lower = name.lowercase()
    return when {
        lower.contains("google sans") || lower.contains("googlesans") || lower.contains("google-sans") -> "Google Sans"
        lower.startsWith("sf-pro") || lower == "sfpro" || lower == "sf pro" ->
            DesignPresets.CLASSIC_SANS_NAME
        lower.contains("plus jakarta") || lower.contains("plus-jakarta") -> "Plus Jakarta Sans"
        lower.contains("jetbrains") || lower.contains("jet-brains") -> "JetBrains Mono"
        lower == "monospace" || lower == "mono" || lower == "system monospace" -> "Monospace"
        else -> name.trim()
    }
}

private fun resolveFileName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val value = cursor.getString(idx)
                        if (!value.isNullOrBlank()) return value
                    }
                }
            }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "custom-font.ttf"
}
