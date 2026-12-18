package com.flowmessage.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.R
import com.flowmessage.data.model.BlocklistNotificationOption
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.system.AppLocales
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
fun BlocklistScreen(
    onBack: () -> Unit,
    onOpenExceptions: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsState()
    val exceptionCount = settings.exceptionEntries.size
    SenderPageBackground {
        BlockedNumbersList(onBack) {
            Spacer(Modifier.height(SettingsDimensions.BetweenSectionsSpacing))
            SenderSectionTitle(stringResource(R.string.blocking_exceptions_heading), Modifier.padding(horizontal = SenderPagePadding))
            Spacer(Modifier.height(SettingsDimensions.SectionTitleBottomPadding))
            SettingsGroupCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                SettingsRow(
                    title = stringResource(R.string.blocking_allowed_senders),
                    subtitle = pluralStringResource(R.plurals.blocking_exception_count, exceptionCount, exceptionCount),
                    icon = Icons.Outlined.VerifiedUser,
                    hugeIcon = R.drawable.hi_shield_check,
                    onClick = onOpenExceptions,
                    showDivider = false
                )
            }
            Spacer(Modifier.height(SettingsDimensions.BetweenSectionsSpacing))
            SenderSectionTitle(stringResource(R.string.block_notification_policy), Modifier.padding(horizontal = SenderPagePadding))
            Spacer(Modifier.height(SettingsDimensions.SectionTitleBottomPadding))
            SettingsGroupCard(Modifier.selectableGroup(), contentPadding = PaddingValues(vertical = 4.dp)) {
                BlocklistNotificationOption.entries.forEachIndexed { index, policy ->
                    val selected = settings.blocklistNotifications == policy
                    SettingsRow(
                        title = stringResource(when (policy) {
                            BlocklistNotificationOption.ALL -> R.string.blocking_alert_all
                            BlocklistNotificationOption.BLOCKED_ONLY -> R.string.blocking_alert_badge
                            BlocklistNotificationOption.NONE -> R.string.blocking_alert_silent
                        }),
                        subtitle = stringResource(when (policy) {
                            BlocklistNotificationOption.ALL -> R.string.blocking_alert_all_desc
                            BlocklistNotificationOption.BLOCKED_ONLY -> R.string.blocking_alert_badge_desc
                            BlocklistNotificationOption.NONE -> R.string.blocking_alert_silent_desc
                        }),
                        icon = when (policy) {
                            BlocklistNotificationOption.ALL -> Icons.Outlined.NotificationsNone
                            BlocklistNotificationOption.BLOCKED_ONLY -> Icons.Outlined.Notifications
                            BlocklistNotificationOption.NONE -> Icons.Outlined.NotificationsOff
                        },
                        hugeIcon = when (policy) {
                            BlocklistNotificationOption.ALL -> R.drawable.hi_notification01
                            BlocklistNotificationOption.BLOCKED_ONLY -> R.drawable.hi_notification_block01
                            BlocklistNotificationOption.NONE -> R.drawable.hi_notification_off01
                        },
                        onClick = { viewModel.setBlocklistNotificationPolicy(policy) },
                        feedbackAction = null,
                        radioSelected = selected,
                        showDivider = index < BlocklistNotificationOption.entries.lastIndex,
                        trailingContent = { RadioDotIndicator(selected) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun SenderPageBackground(content: @Composable BoxScope.() -> Unit) {
    val theme = LocalFlowTheme.current
    val background = if ((!theme.isWallpaperActive && theme.style == SurfaceStyle.SOLID) || theme.style == SurfaceStyle.RETRO) {
        theme.bg
    } else Color.Transparent
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val localized = remember(context, configuration) {
        AppLocales.localizedContext(context, SenderPageSystemLanguages).resources
    }
    if (localized.configuration.locales[0]?.language in SenderPageSystemLanguages) {
        CompositionLocalProvider(
            LocalResources provides localized,
            LocalConfiguration provides localized.configuration,
            LocalLayoutDirection provides LayoutDirection.Rtl
        ) {
            Box(Modifier.fillMaxSize().background(background), content = content)
        }
    } else {
        Box(Modifier.fillMaxSize().background(background), content = content)
    }
}

internal val SenderPageSystemLanguages = setOf("ar", "fa")
