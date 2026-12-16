package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
fun AdditionalScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val settings by viewModel.settings.collectAsState()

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
        SettingsPageLayout(title = stringResource(R.string.additional_settings), onBack = onBack) { headerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(top = headerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
            ) {
                // SECTION 1: CARRIER DELIVERY
                SettingsSectionCard(
                    title = stringResource(R.string.settings_delivery_section),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_delivered_sent,
                        title = stringResource(R.string.settings_delivery_reports),
                        subtitle = stringResource(R.string.settings_delivery_reports_desc),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.deliveryReportsEnabled,
                        onToggle = viewModel::setDeliveryReportsEnabled
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_magic_wand01,
                        title = stringResource(R.string.settings_smart_messaging),
                        subtitle = stringResource(R.string.settings_smart_messaging_desc),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.smartMessaging,
                        showDivider = false,
                        onToggle = viewModel::setSmartMessaging
                    )
                }

                // SECTION 2: FILTERING & ORGANIZATION
                SettingsSectionCard(
                    title = stringResource(R.string.settings_filtering_section),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_notification_circle,
                        title = stringResource(R.string.settings_group_notifications),
                        subtitle = stringResource(R.string.settings_group_notifications_desc),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.notificationsGroup,
                        onToggle = viewModel::setNotificationsGroup
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_message_blocked,
                        title = stringResource(R.string.settings_show_quarantine),
                        subtitle = stringResource(R.string.settings_show_quarantine_desc),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.showBlockedSms,
                        onToggle = viewModel::setShowBlockedSms
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_phone_lock,
                        title = stringResource(R.string.display_lock_screen_notifications),
                        subtitle = stringResource(R.string.display_lock_screen_notifications_description),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.lockScreenNotifications,
                        showDivider = false,
                        onToggle = viewModel::setLockScreenNotifications
                    )
                }
            }
        }
    }
}
