package com.flowmessage.ui.screens.settings

import android.icu.util.MeasureUnit
import android.icu.util.Measure
import android.icu.text.MeasureFormat
import androidx.compose.ui.platform.LocalConfiguration
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp

private data class MmsSizeOption(
    val kb: Int,
    @get:StringRes val descriptionRes: Int
)

private val MMS_SIZE_OPTIONS = listOf(
    MmsSizeOption(0, R.string.mms_size_auto_desc),
    MmsSizeOption(300, R.string.mms_size_small_desc),
    MmsSizeOption(600, R.string.mms_size_medium_desc),
    MmsSizeOption(1024, R.string.mms_size_large_desc)
)

@Composable
fun MmsSettingsScreen(
    onBack: () -> Unit,
    viewModel: MmsSettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val settings by viewModel.settings.collectAsState()
    val capabilities by viewModel.capabilities.collectAsState()
    var showSizeDialog by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCapabilities()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val containerBg = if (!theme.isWallpaperActive && theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        theme.bg
    } else {
        Color.Transparent
    }

    val sectionLabelColor = if (theme.style != SurfaceStyle.SOLID && theme.style != SurfaceStyle.RETRO && theme.isDark) {
        Color.White.copy(alpha = 0.65f)
    } else {
        theme.textSecondary
    }

    val carrierLimitKb = (capabilities.maxMessageSizeBytes / 1024).coerceAtLeast(100)
    val carrierSize = mmsSizeLabel(carrierLimitKb)
    val selectedSizeLabel = mmsSizeLabel(settings.mmsMaxSizeKb, carrierSize)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        SettingsPageLayout(title = stringResource(R.string.mms_service), onBack = onBack, titleMaxLines = 2) { headerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(top = headerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
            ) {
                SettingsSectionCard(
                    title = stringResource(R.string.mms_download_section),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_download01,
                        title = stringResource(R.string.mms_download_auto),
                        subtitle = stringResource(R.string.mms_download_auto_desc),
                        icon = Icons.Outlined.Download,
                        iconColor = Color(0xFF10B981),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.mmsAutoRetrieve,
                        onToggle = viewModel::setAutoRetrieve
                    )

                    SettingsRow(
                        hugeIcon = R.drawable.hi_global,
                        title = stringResource(R.string.mms_download_roaming),
                        subtitle = stringResource(R.string.mms_download_roaming_desc),
                        icon = Icons.Outlined.Public,
                        iconColor = Color(0xFFF59E0B),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.mmsAutoRetrieveRoaming,
                        showDivider = false,
                        onToggle = viewModel::setAutoRetrieveRoaming
                    )
                }

                SettingsSectionCard(
                    title = stringResource(R.string.mms_composition),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_pie_chart02,
                        title = stringResource(R.string.mms_max_size),
                        subtitle = stringResource(R.string.mms_carrier_max, carrierSize),
                        icon = Icons.Outlined.DataUsage,
                        iconColor = Color(0xFF3B82F6),
                        type = SettingsRowType.VALUE,
                        value = selectedSizeLabel,
                        onClick = { showSizeDialog = true }
                    )

                    SettingsRow(
                        hugeIcon = R.drawable.hi_user_multiple02,
                        title = stringResource(R.string.mms_group),
                        subtitle = if (capabilities.groupMmsEnabled) {
                            stringResource(R.string.mms_group_desc)
                        } else {
                            stringResource(R.string.mms_group_unavailable)
                        },
                        icon = Icons.Outlined.Groups,
                        iconColor = Color(0xFF8B5CF6),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.mmsGroupMessaging,
                        onToggle = viewModel::setGroupMessaging
                    )

                    SettingsRow(
                        hugeIcon = R.drawable.hi_text,
                        title = stringResource(R.string.mms_show_subject),
                        subtitle = stringResource(R.string.mms_show_subject_desc),
                        icon = Icons.Outlined.Title,
                        iconColor = Color(0xFF06B6D4),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.mmsShowSubjectField,
                        showDivider = false,
                        onToggle = viewModel::setShowSubjectField
                    )
                }

                SettingsSectionCard(
                    title = stringResource(R.string.mms_carrier_section),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_information_circle,
                        title = stringResource(R.string.mms_carrier_status),
                        subtitle = if (capabilities.isSupported) {
                            stringResource(
                                R.string.mms_status_details, carrierSize, capabilities.maxImageWidth,
                                capabilities.maxImageHeight, capabilities.recipientLimit
                            )
                        } else {
                            capabilities.reasonIfUnsupported ?: stringResource(R.string.mms_support_unknown)
                        },
                        icon = Icons.Outlined.Info,
                        iconColor = if (capabilities.isSupported) Color(0xFF10B981) else Color(0xFFEF4444),
                        badge = if (capabilities.isSupported) stringResource(R.string.mms_status_active) else stringResource(R.string.mms_status_limited),
                        badgeColor = if (capabilities.isSupported) Color(0xFF10B981) else Color(0xFFEF4444),
                        type = SettingsRowType.LINK,
                        showDivider = false,
                        onClick = { viewModel.refreshCapabilities() }
                    )
                }
            }
        }

        MmsMaxSizePickerDialog(
            visible = showSizeDialog,
            currentKb = settings.mmsMaxSizeKb,
            carrierLimitKb = carrierLimitKb,
            onSelect = { kb ->
                viewModel.setMaxSizeKb(kb)
                showSizeDialog = false
            },
            onDismiss = { showSizeDialog = false }
        )
    }
}

@Composable
private fun MmsMaxSizePickerDialog(
    visible: Boolean,
    currentKb: Int,
    carrierLimitKb: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val carrierSize = mmsSizeLabel(carrierLimitKb)
    val currentLabel = mmsSizeLabel(currentKb, carrierSize)
    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.mms_max_size),
        subtitle = stringResource(R.string.mms_compress_desc),
        onDismiss = onDismiss,
        topContent = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SettingsDimensions.CompactBannerHeight)
                    .clip(RoundedCornerShape(SettingsDimensions.BannerCardRadius))
                    .background(
                        Brush.horizontalGradient(
                            0.0f to theme.surfaceSolid,
                            0.25f to theme.accent.copy(alpha = 0.22f),
                            0.70f to theme.accent.copy(alpha = 0.62f),
                            1.0f to theme.accent.copy(alpha = 0.85f)
                        )
                    )
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Column {
                    Text(
                        text = currentLabel,
                        color = theme.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.mms_carrier_max, carrierSize),
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            MMS_SIZE_OPTIONS.forEach { opt ->
                val isSelected = currentKb == opt.kb
                val description = stringResource(opt.descriptionRes)
                val effectiveDesc = if (opt.kb > carrierLimitKb) {
                    "$description\n" + stringResource(R.string.mms_carrier_max, carrierSize)
                } else description

                SettingsSelectionCard(
                    title = mmsSizeLabel(opt.kb, carrierSize),
                    description = effectiveDesc,
                    isSelected = isSelected,
                    onClick = { onSelect(opt.kb) }
                )
            }
        }
    }
}

@Composable
private fun mmsSizeLabel(sizeKb: Int, automaticLimit: String? = null): String {
    if (sizeKb == 0 && automaticLimit != null) {
        return stringResource(R.string.mms_size_auto, automaticLimit)
    }
    val locale = LocalConfiguration.current.locales[0]
    val size = if (sizeKb == 1024) Measure(1, MeasureUnit.MEGABYTE)
        else Measure(sizeKb, MeasureUnit.KILOBYTE)
    return MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
        .format(size)
        .replace(' ', '\u00a0')
}
