package com.flowmessage.ui.screens.settings

import com.flowmessage.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp

@Composable
fun AdvancedScreen(
    onBack: () -> Unit,
    onReplayGuide: () -> Unit,
    viewModel: AdvancedSettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val isDefaultSms by viewModel.isDefaultSms.collectAsState()
    val lastRoleResult by viewModel.lastRoleResult.collectAsState()
    val cacheSizeText by viewModel.temporaryCacheSizeText.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val toastState = rememberToastState()

    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showRestartConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showDefaultAppsDialog by remember { mutableStateOf(false) }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onRoleLauncherResult()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDefaultSmsStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshTemporaryCacheSize()
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            toastState.show(msg, type = ToastType.SUCCESS)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(lastRoleResult) {
        val res = lastRoleResult ?: return@LaunchedEffect
        if (!res.isDefault) {
            showDefaultAppsDialog = true
        }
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
    val dividerColor = if (theme.style != SurfaceStyle.SOLID && theme.style != SurfaceStyle.RETRO) {
        if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
    } else {
        theme.border
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        SettingsPageLayout(title = stringResource(R.string.advanced_options), onBack = onBack) { headerPadding ->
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
                    title = stringResource(R.string.advanced_system_runtime),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_message01,
                        title = stringResource(R.string.default_sms_app),
                        subtitle = if (isDefaultSms) {
                            stringResource(R.string.advanced_sms_active)
                        } else {
                            stringResource(R.string.advanced_sms_set)
                        },
                        icon = Icons.Outlined.ChatBubbleOutline,
                        iconColor = if (isDefaultSms) Color(0xFF10B981) else Color(0xFFF59E0B),
                        badge = if (isDefaultSms) stringResource(R.string.advanced_sms_default_badge) else stringResource(R.string.advanced_sms_not_default_badge),
                        badgeColor = if (isDefaultSms) Color(0xFF10B981) else Color(0xFFF59E0B),
                        type = SettingsRowType.LINK,
                        onClick = {
                            if (!isDefaultSms) {
                                val roleIntent = viewModel.buildDefaultSmsRoleIntent()
                                if (roleIntent != null) {
                                    roleLauncher.launch(roleIntent)
                                } else {
                                    viewModel.requestDefaultSmsRoleFallback()
                                }
                            } else {
                                showDefaultAppsDialog = true
                            }
                        }
                    )

                    SettingsRow(
                        hugeIcon = R.drawable.hi_refresh,
                        title = stringResource(R.string.advanced_restart),
                        subtitle = stringResource(R.string.advanced_restart_summary),
                        icon = Icons.Outlined.Refresh,
                        iconColor = Color(0xFF3B82F6),
                        type = SettingsRowType.LINK,
                        onClick = { showRestartConfirm = true }
                    )

                    SettingsRow(
                        hugeIcon = R.drawable.hi_cleaning_bucket,
                        title = stringResource(R.string.advanced_clear_temporary),
                        subtitle = stringResource(R.string.advanced_clear_temporary_summary, cacheSizeText),
                        icon = Icons.Outlined.CleaningServices,
                        iconColor = Color(0xFF64748B),
                        type = SettingsRowType.LINK,
                        onClick = {
                            viewModel.refreshTemporaryCacheSize()
                            showClearCacheConfirm = true
                        }
                    )

                    SettingsRow(
                        hugeIcon = R.drawable.hi_information_circle,
                        title = stringResource(R.string.guide_replay),
                        icon = Icons.Outlined.Settings,
                        type = SettingsRowType.LINK,
                        showDivider = false,
                        onClick = onReplayGuide
                    )
                }

                SettingsSectionCard(
                    title = stringResource(R.string.common_reset),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_rotate_ccw,
                        title = stringResource(R.string.advanced_reset_settings),
                        subtitle = stringResource(R.string.advanced_reset_settings_summary),
                        icon = Icons.Outlined.RestartAlt,
                        iconColor = theme.dangerColor,
                        type = SettingsRowType.LINK,
                        isDestructive = true,
                        showDivider = false,
                        onClick = { showResetConfirm = true }
                    )
                }
            }
        }

        ActionConfirmDialog(
            visible = showDefaultAppsDialog,
            title = stringResource(R.string.default_sms_app),
            description = if (isDefaultSms) {
                stringResource(R.string.advanced_sms_active_prompt)
            } else {
                lastRoleResult?.reason
                    ?: stringResource(R.string.default_sms_banner)
            },
            confirmLabel = stringResource(R.string.common_open_settings),
            cancelLabel = if (isDefaultSms) stringResource(R.string.done) else stringResource(R.string.cancel),
            isDestructive = false,
            icon = ConfirmIconType.ALERT,
            onConfirm = {
                showDefaultAppsDialog = false
                viewModel.dismissRoleDialog()
                viewModel.openDefaultAppsSettings()
            },
            onDismiss = {
                showDefaultAppsDialog = false
                viewModel.dismissRoleDialog()
            }
        )

        ActionConfirmDialog(
            visible = showRestartConfirm,
            title = stringResource(R.string.advanced_restart_title),
            description = stringResource(R.string.advanced_restart_prompt),
            confirmLabel = stringResource(R.string.advanced_restart),
            isDestructive = false,
            icon = ConfirmIconType.ALERT,
            onConfirm = {
                showRestartConfirm = false
                viewModel.restartApp()
            },
            onDismiss = { showRestartConfirm = false }
        )

        ActionConfirmDialog(
            visible = showResetConfirm,
            title = stringResource(R.string.advanced_reset_title),
            description = stringResource(R.string.advanced_reset_prompt),
            confirmLabel = stringResource(R.string.advanced_reset_defaults),
            isDestructive = true,
            icon = ConfirmIconType.CLEAR,
            onConfirm = {
                showResetConfirm = false
                viewModel.resetAllSettings()
            },
            onDismiss = { showResetConfirm = false }
        )

        ActionConfirmDialog(
            visible = showClearCacheConfirm,
            title = stringResource(R.string.advanced_clear_temporary),
            description = stringResource(R.string.advanced_clear_prompt, cacheSizeText),
            confirmLabel = stringResource(R.string.common_clear),
            isDestructive = false,
            icon = ConfirmIconType.CLEAR,
            onConfirm = {
                showClearCacheConfirm = false
                viewModel.clearTemporaryData()
            },
            onDismiss = { showClearCacheConfirm = false }
        )

        ToastHost(
            toastState = toastState,
            modifier = Modifier.navigationBarsPadding()
        )
    }
}
