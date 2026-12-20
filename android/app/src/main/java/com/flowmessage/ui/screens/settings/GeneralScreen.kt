package com.flowmessage.ui.screens.settings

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.SlowMotionVideo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.res.stringResource
import com.flowmessage.system.AppLocales
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.data.model.AppLanguageOption
import com.flowmessage.ui.components.FlowSearchBar
import com.flowmessage.data.model.OtpRetention
import androidx.compose.material3.Text
import androidx.compose.runtime.saveable.rememberSaveable
import com.flowmessage.ui.components.ReminderPrimaryButton
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.flowmessage.data.model.LauncherAppName
import com.flowmessage.data.model.homeTabs
import com.flowmessage.data.model.resolvedDefaultHomeTab
import com.flowmessage.ui.screens.home.HomeTabsModal
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
fun GeneralScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val settings by viewModel.settings.collectAsState()
    val localeConfiguration = LocalConfiguration.current
    val context = LocalContext.current
    var currentLanguage by remember(localeConfiguration, context) { mutableStateOf(AppLocales.selected(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        currentLanguage = AppLocales.selected(context)
    }
    var showLanguageModal by remember { mutableStateOf(false) }
    var showHomeTabModal by remember { mutableStateOf(false) }
    var showManageTabs by remember { mutableStateOf(false) }
    var showLauncherName by remember { mutableStateOf(false) }
    var showOtpRetention by rememberSaveable { mutableStateOf(false) }
    var showSignature by rememberSaveable { mutableStateOf(false) }
    var showShortcutSelection by rememberSaveable { mutableStateOf(false) }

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
        SettingsPageLayout(title = stringResource(R.string.general_settings), onBack = onBack) { headerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(top = headerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .padding(top = 12.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                SettingsSectionCard(
                    title = stringResource(R.string.language),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_language_circle,
                        title = stringResource(R.string.app_language),
                        subtitle = currentLanguage.label(),
                        icon = Icons.Outlined.Language,
                        iconColor = Color(0xFF6366F1),
                        type = SettingsRowType.LINK,
                        showDivider = false,
                        onClick = { showLanguageModal = true }
                    )
                }

                SettingsSectionCard(
                    title = stringResource(R.string.home),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_message_notification01,
                        title = stringResource(R.string.unread_dot),
                        subtitle = stringResource(R.string.unread_dot_description),
                        icon = Icons.Outlined.Notifications,
                        iconColor = theme.accent,
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.useUnreadDot,
                        onToggle = viewModel::setUseUnreadDot
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_home01,
                        title = stringResource(R.string.default_home_tab),
                        subtitle = settings.resolvedDefaultHomeTab.title ?: stringResource(settings.resolvedDefaultHomeTab.labelRes),
                        icon = Icons.Outlined.Home,
                        iconColor = Color(0xFF0EA5E9),
                        type = SettingsRowType.LINK,
                        onClick = { showHomeTabModal = true }
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_add01,
                        title = stringResource(R.string.add_home_tab),
                        icon = Icons.Outlined.Add,
                        onClick = { showManageTabs = true }
                    )
                    SwipeBetweenTabsRow(
                        checked = settings.swipeBetweenHomeTabs,
                        onToggle = viewModel::setSwipeBetweenHomeTabs
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_text,
                        icon = Icons.Outlined.Label,
                        title = stringResource(R.string.launcher_app_name),
                        subtitle = stringResource(settings.launcherName.labelRes),
                        showDivider = false,
                        onClick = { showLauncherName = true }
                    )
                }

                AppShortcutSettings(settings, viewModel) { showShortcutSelection = true }

                SettingsSectionCard(title = stringResource(R.string.launcher_name_sms), contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingsRow(
                        title = stringResource(R.string.sms_signature),
                        subtitle = stringResource(R.string.sms_signature_description),
                        icon = Icons.Outlined.Edit,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_pencil_edit02,
                        type = SettingsRowType.VALUE,
                        value = if (settings.smsSignatureEnabled) stringResource(R.string.on) else stringResource(R.string.off),
                        onClick = { showSignature = true }
                    )
                    SettingsRow(
                        title = stringResource(R.string.auto_delete_otp),
                        subtitle = stringResource(R.string.auto_delete_otp_description),
                        icon = Icons.Outlined.DeleteOutline,
                        iconColor = theme.accent,
                        hugeIcon = R.drawable.hi_delete02,
                        type = SettingsRowType.VALUE,
                        value = stringResource(settings.otpRetention.labelRes),
                        showDivider = false,
                        onClick = { showOtpRetention = true }
                    )
                }

                SettingsSectionCard(
                    title = stringResource(R.string.confirmations),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_delete02,
                        title = stringResource(R.string.confirm_delete),
                        subtitle = stringResource(R.string.confirm_delete_summary),
                        icon = Icons.Outlined.DeleteOutline,
                        iconColor = Color(0xFFEF4444),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.confirmBeforeDeleting,
                        onToggle = viewModel::setConfirmBeforeDeleting
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_unavailable,
                        title = stringResource(R.string.confirm_block),
                        subtitle = stringResource(R.string.confirm_block_summary),
                        icon = Icons.Outlined.Block,
                        iconColor = Color(0xFFF97316),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.confirmBeforeBlocking,
                        showDivider = false,
                        onToggle = viewModel::setConfirmBeforeBlocking
                    )
                }

                SettingsSectionCard(
                    title = stringResource(R.string.conversations),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_calendar03,
                        title = stringResource(R.string.group_messages_by_date),
                        subtitle = stringResource(R.string.group_messages_by_date_summary),
                        icon = Icons.Outlined.DateRange,
                        iconColor = Color(0xFF3B82F6),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.groupMessagesByDate,
                        onToggle = viewModel::setGroupMessagesByDate
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_phone_lock,
                        title = stringResource(R.string.keep_screen_awake),
                        subtitle = stringResource(R.string.keep_screen_awake_summary),
                        icon = Icons.Outlined.ScreenLockPortrait,
                        iconColor = Color(0xFF8B5CF6),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.keepScreenAwake,
                        onToggle = viewModel::setKeepScreenAwake
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_bookmark01,
                        title = stringResource(R.string.remember_chat_position),
                        subtitle = stringResource(R.string.remember_chat_position_summary),
                        icon = Icons.Outlined.BookmarkBorder,
                        iconColor = Color(0xFF3B82F6),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.rememberChatPosition,
                        showDivider = false,
                        onToggle = viewModel::setRememberChatPosition
                    )
                }

                SettingsSectionCard(
                    title = stringResource(R.string.motion),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_motion01,
                        title = stringResource(R.string.remove_animations),
                        subtitle = stringResource(R.string.remove_animations_summary),
                        icon = Icons.Outlined.Animation,
                        iconColor = Color(0xFF10B981),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = !settings.animationsEnabled,
                        onToggle = { remove -> viewModel.setAnimationsEnabled(!remove) }
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_motion02,
                        title = stringResource(R.string.reduce_motion),
                        subtitle = stringResource(R.string.reduce_motion_summary),
                        icon = Icons.Outlined.SlowMotionVideo,
                        iconColor = Color(0xFFF59E0B),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.reduceMotion,
                        onToggle = viewModel::setReduceMotion
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_paint_board,
                        title = stringResource(R.string.static_banner),
                        subtitle = stringResource(R.string.static_banner_summary),
                        icon = Icons.Outlined.Palette,
                        iconColor = Color(0xFF8B5CF6),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.useStaticBannerDesign,
                        showDivider = false,
                        onToggle = viewModel::setUseStaticBannerDesign
                    )
                }
            }
        }

        SettingsSelectionModal(
            visible = showOtpRetention,
            title = stringResource(R.string.auto_delete_otp),
            subtitle = stringResource(R.string.auto_delete_otp_description),
            onDismiss = { showOtpRetention = false }
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
            ) {
                OtpRetention.entries.forEach { retention ->
                    SettingsSelectionCard(
                        title = stringResource(retention.labelRes), description = "", isSelected = settings.otpRetention == retention,
                        minHeight = 52.dp,
                        onClick = {
                            viewModel.updateSettings { it.copy(otpRetention = retention) }
                            showOtpRetention = false
                        }
                    )
                }
            }
        }

        if (showSignature) {
            var enabled by rememberSaveable { mutableStateOf(settings.smsSignatureEnabled) }
            var draft by rememberSaveable { mutableStateOf(settings.smsSignature) }
            SettingsSelectionModal(
                visible = true,
                title = stringResource(R.string.sms_signature),
                subtitle = stringResource(R.string.sms_signature_modal_summary),
                avoidKeyboard = true,
                onDismiss = { showSignature = false }
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsRow(
                        title = stringResource(R.string.sms_signature), type = SettingsRowType.TOGGLE, isEnabled = enabled,
                        showDivider = false, onToggle = { enabled = it }
                    )
                    SettingsTextField(
                        value = draft, onValueChange = { draft = it },
                        label = stringResource(R.string.signature), modifier = Modifier.fillMaxWidth(), maxLines = 4
                    )
                    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) {
                        ReminderPrimaryButton(stringResource(R.string.save), enabled = !enabled || draft.isNotBlank()) {
                            viewModel.updateSettings { it.copy(smsSignatureEnabled = enabled, smsSignature = draft.trim()) }
                            showSignature = false
                        }
                    }
                }
            }
        }

        // App Language Modal
        var languageQuery by remember(showLanguageModal) { mutableStateOf("") }
        val languages = remember(languageQuery) {
            AppLanguageOption.entries.filter { it.matchesLanguage(languageQuery) }
        }
        SettingsSelectionModal(
            visible = showLanguageModal,
            title = stringResource(R.string.app_language),
            subtitle = stringResource(R.string.app_language_prompt),
            onDismiss = { showLanguageModal = false },
            avoidKeyboard = true,
            fixedHeight = true,
            topContent = {
                FlowSearchBar(languageQuery, { languageQuery = it }, Modifier.fillMaxWidth(),
                    placeholder = stringResource(R.string.tr_search))
            }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
            ) {
                items(languages, key = { it.tag }) { language ->
                    SettingsSelectionCard(
                        title = language.label(),
                        description = if (language == AppLanguageOption.SYSTEM) {
                            stringResource(R.string.app_language_system_description)
                        } else "",
                        isSelected = currentLanguage == language,
                        titleMaxLines = 2,
                        descriptionMaxLines = 3,
                        onClick = {
                            if (currentLanguage != language) {
                                viewModel.setAppLanguage(language)
                                currentLanguage = language
                            }
                            showLanguageModal = false
                        }
                    )
                }
            }
        }

        SettingsSelectionModal(
            visible = showHomeTabModal,
            title = stringResource(R.string.default_home_tab),
            subtitle = stringResource(R.string.default_home_tab_description),
            onDismiss = { showHomeTabModal = false }
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
            ) {
                items(settings.homeTabs, key = { it.id }) { tab ->
                    SettingsSelectionCard(
                        title = tab.title ?: stringResource(tab.labelRes),
                        description = "",
                        isSelected = settings.resolvedDefaultHomeTab == tab,
                        onClick = {
                            viewModel.setDefaultHomeTab(tab)
                            showHomeTabModal = false
                        }
                    )
                }
            }
        }

        AppShortcutSelectionModal(
            settings = settings,
            visible = showShortcutSelection,
            onDismiss = { showShortcutSelection = false },
            onSelect = { selection ->
                viewModel.updateSettings { it.copy(shortcutSelection = selection) }
                showShortcutSelection = false
            }
        )

        HomeTabsModal(
            visible = showManageTabs,
            enabledTabs = settings.homeTabs,
            loadSims = viewModel::homeTabSimCards,
            swipeBetweenTabs = settings.swipeBetweenHomeTabs,
            onSwipeBetweenTabsChange = viewModel::setSwipeBetweenHomeTabs,
            settings = settings,
            loadContacts = viewModel::inboxContacts,
            onSave = viewModel::saveHomeTabs,
            onDismiss = { showManageTabs = false }
        )

        SettingsSelectionModal(
            visible = showLauncherName,
            title = stringResource(R.string.launcher_app_name),
            subtitle = stringResource(R.string.launcher_app_name_description),
            onDismiss = { showLauncherName = false }
        ) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
            ) {
                items(LauncherAppName.entries, key = { it.name }) { name ->
                    SettingsSelectionCard(
                        title = if (name == LauncherAppName.MESSAGING) {
                            stringResource(R.string.launcher_default_name, stringResource(name.labelRes))
                        } else {
                            stringResource(name.labelRes)
                        },
                        description = "",
                        isSelected = settings.launcherName == name,
                        onClick = {
                            viewModel.updateSettings { it.copy(launcherName = name) }
                            showLauncherName = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppLanguageOption.label(): String =
    if (this == AppLanguageOption.SYSTEM) stringResource(R.string.app_language_system) else label
