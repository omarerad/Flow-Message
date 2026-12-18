package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Widgets

import android.graphics.Bitmap
import com.flowmessage.FlowMessageApp
import com.flowmessage.data.model.HapticAction
import com.flowmessage.ui.components.LocalInteractionFeedback

import com.flowmessage.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.navigation.Route
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
fun SettingsHomeScreen(
    onBack: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenQuickMessages: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenWidgets: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenScheduled: () -> Unit,
    onOpenSound: () -> Unit,
    onOpenGestures: () -> Unit,
    onOpenDisplay: () -> Unit,
    onOpenAdditional: () -> Unit,
    onOpenMms: () -> Unit,
    onOpenBlocklist: () -> Unit,
    onOpenSpamProtection: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAdvanced: () -> Unit,
    onOpenAbout: () -> Unit,
    aboutUpdateAvailable: Boolean,
    onShowToast: (String, ToastType) -> Unit,
    selectedCategory: Route? = null,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val settings by viewModel.settings.collectAsState()
    val app = LocalContext.current.applicationContext as FlowMessageApp
    val deviceContact by app.deviceContactProfile.profile.collectAsState()
    val interactionFeedback = LocalInteractionFeedback.current
    var editingProfile by rememberSaveable { mutableStateOf(false) }
    var editSession by rememberSaveable { mutableIntStateOf(0) }
    var profileQr by remember { mutableStateOf<Bitmap?>(null) }
    val containerBg = if (!theme.isWallpaperActive && theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        theme.bg
    } else {
        Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        SettingsPageLayout(title = stringResource(R.string.settings), onBack = onBack) { headerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(top = headerPadding + 10.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
            ) {
                item(key = "profile") {
                    SettingsProfileBanner(
                        profile = settings.userProfile,
                        contact = deviceContact,
                        staticDesign = settings.useStaticBannerDesign,
                        onEdit = {
                            editSession++
                            interactionFeedback?.feedback(HapticAction.OPEN_PROFILE)
                            editingProfile = true
                        },
                        shareActions = { ink ->
                            ProfileCardActions(viewModel::loadUserProfile, { profileQr = it }, onShowToast, ink)
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                item(key = "general") {
                    SettingsGroupCard(
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        SettingsRow(
                            hugeIcon = R.drawable.hi_settings01,
                            title = stringResource(R.string.general_settings),
                            subtitle = stringResource(R.string.general_settings_summary),
                            icon = Icons.Outlined.Settings,
                            iconColor = Color(0xFF6366F1),
                            type = SettingsRowType.LINK,
                            showDivider = false,
                            activeCategory = selectedCategory == Route.SettingsGeneral,
                            onClick = onOpenGeneral
                        )
                    }
                }
                item(key = "appearanceAndControls") {
                    SettingsGroupCard(
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        SettingsRow(
                            hugeIcon = R.drawable.hi_paint_board,
                            title = stringResource(R.string.appearance),
                            subtitle = stringResource(R.string.appearance_summary),
                            icon = Icons.Outlined.Palette,
                            iconColor = Color(0xFFA855F7),
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsAppearance,
                            onClick = onOpenAppearance
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_volume_high,
                            title = stringResource(R.string.sound_vibration),
                            subtitle = stringResource(R.string.settings_sound_summary),
                            icon = Icons.AutoMirrored.Outlined.VolumeUp,
                            iconColor = Color(0xFF3B82F6),
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsSound,
                            onClick = onOpenSound
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_sliders_horizontal,
                            title = stringResource(R.string.display_settings),
                            subtitle = stringResource(R.string.settings_display_summary),
                            icon = Icons.Outlined.Tune,
                            iconColor = Color(0xFFF59E0B),
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsDisplay,
                            onClick = onOpenDisplay
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_arrow_left_right,
                            title = stringResource(R.string.swipe_gestures),
                            subtitle = stringResource(R.string.settings_swipe_summary),
                            icon = Icons.Outlined.SwapHoriz,
                            iconColor = Color(0xFF10B981),
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsGestures,
                            onClick = onOpenGestures
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_grid_view,
                            title = stringResource(R.string.widgets),
                            subtitle = stringResource(R.string.settings_widgets_summary),
                            icon = Icons.Outlined.Widgets,
                            iconColor = Color(0xFF8B5CF6),
                            type = SettingsRowType.LINK,
                            showDivider = false,
                            activeCategory = selectedCategory == Route.SettingsWidgets,
                            onClick = onOpenWidgets
                        )
                    }
                }
                item(key = "messages") {
                    SettingsGroupCard(
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        SettingsRow(
                            hugeIcon = R.drawable.hi_calendar_clock,
                            title = stringResource(R.string.scheduled_messages),
                            subtitle = stringResource(R.string.settings_scheduled_summary),
                            icon = Icons.Outlined.Schedule,
                            iconColor = Color(0xFF38BDF8),
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.Scheduled,
                            onClick = onOpenScheduled
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_message_edit01,
                            title = stringResource(R.string.quick_messages),
                            subtitle = stringResource(R.string.settings_quick_messages_summary),
                            icon = Icons.Outlined.Layers,
                            iconColor = theme.accent,
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsQuickMessages,
                            onClick = onOpenQuickMessages
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_image01,
                            title = stringResource(R.string.mms_service),
                            subtitle = stringResource(R.string.settings_mms_summary),
                            icon = Icons.Outlined.PhotoLibrary,
                            iconColor = Color(0xFFEC4899),
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsMms,
                            onClick = onOpenMms
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_language_circle,
                            title = stringResource(R.string.tr_title),
                            subtitle = stringResource(R.string.tr_summary),
                            activeCategory = selectedCategory == Route.SettingsTranslate,
                            onClick = onOpenTranslate
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_layers01,
                            title = stringResource(R.string.additional_settings),
                            subtitle = stringResource(R.string.settings_additional_summary),
                            icon = Icons.Outlined.Layers,
                            iconColor = Color(0xFF06B6D4),
                            type = SettingsRowType.LINK,
                            showDivider = false,
                            activeCategory = selectedCategory == Route.SettingsAdditional,
                            onClick = onOpenAdditional
                        )
                    }
                }
                item(key = "privacyAndStorage") {
                    SettingsGroupCard(
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        SettingsRow(
                            title = stringResource(R.string.privacy),
                            subtitle = stringResource(R.string.settings_privacy_summary),
                            icon = Icons.Outlined.Lock,
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsPrivacy(),
                            onClick = onOpenPrivacy
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_shield01,
                            title = stringResource(R.string.blocked_numbers),
                            subtitle = stringResource(R.string.block_settings_summary),
                            icon = Icons.Outlined.Shield,
                            iconColor = Color(0xFFF43F5E),
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsBlocklist,
                            onClick = onOpenBlocklist
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_shield_check,
                            title = stringResource(R.string.spam_protection_heading),
                            subtitle = stringResource(R.string.spam_protection_summary),
                            icon = Icons.Outlined.VerifiedUser,
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsSpamProtection,
                            onClick = onOpenSpamProtection
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_database_backup,
                            title = stringResource(R.string.storage_restore),
                            subtitle = stringResource(R.string.settings_storage_summary),
                            icon = Icons.Outlined.Backup,
                            iconColor = Color(0xFF10B981),
                            type = SettingsRowType.LINK,
                            showDivider = false,
                            activeCategory = selectedCategory == Route.SettingsStorage,
                            onClick = onOpenStorage
                        )
                    }
                }
                item(key = "advanced") {
                    SettingsGroupCard(
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        SettingsRow(
                            hugeIcon = R.drawable.hi_settings02,
                            title = stringResource(R.string.advanced_options),
                            subtitle = stringResource(R.string.settings_advanced_summary),
                            icon = Icons.Outlined.Settings,
                            iconColor = Color(0xFF64748B),
                            type = SettingsRowType.LINK,
                            activeCategory = selectedCategory == Route.SettingsAdvanced,
                            onClick = onOpenAdvanced
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_information_circle,
                            title = stringResource(R.string.about_title),
                            subtitle = stringResource(R.string.about_summary),
                            type = SettingsRowType.LINK,
                            showDivider = false,
                            activeCategory = selectedCategory == Route.SettingsAbout,
                            onClick = onOpenAbout,
                            trailingContent = if (aboutUpdateAvailable) ({ AboutUpdateIndicator() }) else null
                        )
                    }
                }
            }
        }
        key(editSession) {
            SettingsProfileEditor(
                visible = editingProfile,
                profile = settings.userProfile,
                contact = deviceContact,
                onSave = viewModel::saveUserProfile,
                onDismiss = { editingProfile = false }
            )
        }
        profileQr?.let { ProfileQrScreen(it, { profileQr = null }, onShowToast) }
    }
}
