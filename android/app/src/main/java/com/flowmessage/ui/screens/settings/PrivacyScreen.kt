package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalResources
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.flowmessage.R
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.system.AutoLockDelay
import com.flowmessage.system.PrivacyController
import com.flowmessage.system.PrivacyCredential
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.ConfirmIconType
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.components.LocalPrivacyState
import com.flowmessage.ui.components.PinPad
import com.flowmessage.ui.components.PrivacyPinModal
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.components.canUseStrongBiometrics
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class PrivacyViewModel @Inject constructor(
    val controller: PrivacyController,
    val sms: SmsRepository
) : ViewModel()

private data class SettingsAuth(
    val credential: PrivacyCredential,
    val title: String,
    val action: suspend () -> Boolean
)

@Composable
internal fun PrivacyScreen(
    threadIdToLock: String?,
    onBack: () -> Unit,
    onManageChats: () -> Unit,
    viewModel: PrivacyViewModel = hiltViewModel()
) {
    val controller = viewModel.controller
    val resources = LocalResources.current
    val state = LocalPrivacyState.current
    val activity = LocalActivity.current
    val biometrics = activity?.let(::canUseStrongBiometrics) == true
    val theme = LocalFlowTheme.current
    val scope = rememberCoroutineScope()
    var challenge by remember { mutableStateOf<SettingsAuth?>(null) }
    var setup by remember { mutableStateOf<PrivacyCredential?>(null) }
    var setupPrivatePages by remember { mutableStateOf(false) }
    var chooseChatMode by remember { mutableStateOf(false) }
    var chooseDelay by remember { mutableStateOf(false) }
    var confirmDisable by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingThread by remember(threadIdToLock) { mutableStateOf(threadIdToLock) }

    suspend fun finishChatSetup(saved: Boolean): Boolean {
        if (!saved) return false
        val id = pendingThread ?: return true
        val conversation = viewModel.sms.getCachedConversation(id)
            ?: viewModel.sms.loadConversations().firstOrNull { it.id == id }
        if (conversation == null || !controller.lockChat(conversation)) {
            status = resources.getString(R.string.privacy_chat_lock_enabled)
            return true
        }
        pendingThread = null
        status = resources.getString(R.string.privacy_conversation_locked)
        onBack()
        return true
    }
    fun runChange(operation: suspend () -> Boolean) {
        scope.launch {
            if (!operation()) status = resources.getString(R.string.privacy_save_failed)
        }
    }
    fun authenticate(credential: PrivacyCredential, title: String, work: suspend () -> Boolean) {
        challenge = SettingsAuth(credential, title, work)
    }
    fun changeOption(requiresPin: Boolean = false, work: suspend () -> Boolean) {
        when {
            !requiresPin -> runChange(work)
            state.appEnabled && state.chatEnabled && !state.sharedPin ->
                authenticate(PrivacyCredential.APP, resources.getString(R.string.privacy_verify_app_pin)) {
                    authenticate(PrivacyCredential.CHAT, resources.getString(R.string.privacy_verify_chat_pin), work)
                    true
                }
            state.appEnabled -> authenticate(PrivacyCredential.APP, resources.getString(R.string.privacy_confirm_change), work)
            state.chatEnabled -> authenticate(PrivacyCredential.CHAT, resources.getString(R.string.privacy_confirm_change), work)
            else -> runChange(work)
        }
    }

    LaunchedEffect(threadIdToLock) {
        if (threadIdToLock != null && !state.chatEnabled) chooseChatMode = true
    }

    SettingsPageLayout(title = stringResource(R.string.privacy), onBack = onBack) { headerPadding ->
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = headerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding().padding(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            status?.let { Text(it, color = theme.textSecondary, modifier = Modifier.padding(horizontal = 20.dp)) }
            val rowPadding = PaddingValues(vertical = 4.dp)
            SettingsSectionCard(title = stringResource(R.string.app_lock), contentPadding = rowPadding) {
                PrivacyToggle(stringResource(R.string.app_lock), stringResource(R.string.app_lock_description), state.appEnabled,
                    Icons.Outlined.Lock, R.drawable.hi_square_lock01) { enable ->
                    if (enable && state.appPinLength == 0) setup = PrivacyCredential.APP
                    else authenticate(PrivacyCredential.APP, if (enable) resources.getString(R.string.privacy_enable_app_lock) else resources.getString(R.string.privacy_disable_app_lock)) {
                        controller.setAppEnabled(enable)
                    }
                }
                PrivacyLink(if (state.appPinLength == 0) stringResource(R.string.privacy_create_pin) else stringResource(R.string.privacy_change_pin), icon = Icons.Outlined.Key) {
                    if (state.appPinLength == 0) setup = PrivacyCredential.APP
                    else authenticate(PrivacyCredential.APP, resources.getString(R.string.privacy_verify_app_pin)) {
                        setup = PrivacyCredential.APP
                        true
                    }
                }
                PrivacyLink(stringResource(R.string.privacy_auto_lock), stringResource(state.options.autoLock.labelRes), Icons.Outlined.Timer, R.drawable.hi_clock01) { chooseDelay = true }
                PrivacyToggle(stringResource(R.string.privacy_lock_screen_off), "", state.options.lockOnScreenOff,
                    Icons.Outlined.ScreenLockPortrait, R.drawable.hi_phone_lock) { enable ->
                    changeOption(requiresPin = !enable) { controller.updateOptions { it.copy(lockOnScreenOff = enable) } }
                }
                PrivacyToggle(
                    stringResource(R.string.privacy_biometric_unlock),
                    if (biometrics) stringResource(R.string.privacy_biometrics_ready)
                    else stringResource(R.string.privacy_biometrics_unavailable),
                    biometrics && state.options.biometrics,
                    Icons.Outlined.Fingerprint,
                    showDivider = false
                ) { enable ->
                    if (biometrics && (state.appEnabled || state.chatEnabled)) {
                        changeOption(requiresPin = true) { controller.updateOptions { it.copy(biometrics = enable) } }
                    } else {
                        status = resources.getString(R.string.privacy_biometrics_require_pin)
                    }
                }
            }
            SettingsSectionCard(title = stringResource(R.string.chat_lock), contentPadding = rowPadding) {
                PrivacyToggle(stringResource(R.string.chat_lock), stringResource(R.string.chat_lock_description), state.chatEnabled,
                    Icons.Outlined.ChatBubbleOutline, R.drawable.hi_message01, showDivider = state.chatEnabled) { enable ->
                    if (enable) chooseChatMode = true else confirmDisable = true
                }
                if (state.chatEnabled) {
                    PrivacyLink(stringResource(R.string.privacy_change_chat_pin), if (state.sharedPin) stringResource(R.string.privacy_shared_pin_status) else stringResource(R.string.privacy_separate_pin_status),
                        Icons.Outlined.Key) {
                        authenticate(PrivacyCredential.CHAT, resources.getString(R.string.privacy_verify_chat_pin)) {
                            chooseChatMode = true
                            true
                        }
                    }
                    PrivacyLink(stringResource(R.string.locked_conversations), stringResource(R.string.privacy_protected_count, state.lockedIds.size),
                        Icons.Outlined.Lock, R.drawable.hi_square_lock01, showDivider = false, onOpen = onManageChats)
                }
            }
            SettingsSectionCard(title = stringResource(R.string.private_pages), contentPadding = rowPadding) {
                PrivacyToggle(
                    stringResource(R.string.privacy_lock_private_pages),
                    stringResource(R.string.privacy_lock_private_pages_desc),
                    state.options.privatePagesLocked,
                    Icons.Outlined.Lock,
                    R.drawable.hi_square_lock01,
                    showDivider = false
                ) { enable ->
                    if (enable && state.appPinLength == 0) {
                        setupPrivatePages = true
                    } else {
                        authenticate(PrivacyCredential.APP, resources.getString(R.string.privacy_confirm_private_lock)) {
                            controller.setPrivatePagesLock(enable)
                        }
                    }
                }
            }
            SettingsSectionCard(title = stringResource(R.string.additional_privacy), contentPadding = rowPadding) {
                PrivacyToggle(stringResource(R.string.privacy_hide_chat_previews), "", state.options.hideChatPreviews, Icons.Outlined.VisibilityOff) { enable ->
                    changeOption(!enable) { controller.updateOptions { it.copy(hideChatPreviews = enable) } }
                }
                PrivacyToggle(stringResource(R.string.privacy_hide_notification_content), "", state.options.hideNotifications,
                    Icons.Outlined.NotificationsOff, R.drawable.hi_notification_off01) { enable ->
                    changeOption(!enable) { controller.updateOptions { it.copy(hideNotifications = enable) } }
                }
                PrivacyToggle(stringResource(R.string.privacy_hide_search_content), "", state.options.hideSearch,
                    Icons.Outlined.Search, R.drawable.hi_search01) { enable ->
                    changeOption(!enable) { controller.updateOptions { it.copy(hideSearch = enable) } }
                }
                PrivacyToggle(stringResource(R.string.privacy_hide_recents), "", state.options.hideRecents,
                    Icons.Outlined.Apps, R.drawable.hi_dashboard_square01) { enable ->
                    changeOption(!enable) { controller.updateOptions { it.copy(hideRecents = enable) } }
                }
                PrivacyToggle(stringResource(R.string.privacy_screenshot_protection), stringResource(R.string.privacy_screenshot_protection_summary), state.options.blockScreenshots,
                    Icons.Outlined.PhotoCamera, R.drawable.hi_camera01, showDivider = false) { enable ->
                    changeOption(!enable) { controller.updateOptions { it.copy(blockScreenshots = enable) } }
                }
            }
            Text(
                stringResource(R.string.privacy_android_sms_access),
                color = theme.textSecondary,
                fontSize = scaledSp(12f),
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
    }
    challenge?.let { request ->
        PrivacyPinModal(controller, request.credential, request.title, onCancel = { challenge = null }) {
            challenge = null
            runChange(request.action)
        }
    }
    setup?.let { credential ->
        CreatePinModal(
            credential = credential,
            onDismiss = { setup = null },
            onSave = { pin ->
                val enable = if (credential == PrivacyCredential.APP) state.appEnabled || state.appPinLength == 0 else true
                val saved = controller.savePin(credential, pin, enable)
                if (credential == PrivacyCredential.CHAT) finishChatSetup(saved) else saved
            }
        )
    }
    if (setupPrivatePages) {
        CreatePinModal(
            credential = PrivacyCredential.APP,
            title = stringResource(R.string.privacy_private_pin),
            onDismiss = { setupPrivatePages = false },
            onSave = controller::createPrivatePagesLock
        )
    }
    SettingsSelectionModal(
        visible = chooseChatMode,
        title = stringResource(R.string.privacy_chat_pin),
        subtitle = stringResource(R.string.privacy_chat_pin_choice),
        onDismiss = { chooseChatMode = false }
    ) {
        SettingsGroupCard {
            if (state.appPinLength > 0) PrivacyLink(stringResource(R.string.privacy_use_app_pin)) {
                chooseChatMode = false
                authenticate(PrivacyCredential.APP, resources.getString(R.string.privacy_verify_app_pin)) {
                    finishChatSetup(controller.useAppPinForChat())
                }
            }
            PrivacyLink(stringResource(R.string.privacy_use_separate_pin)) {
                chooseChatMode = false
                setup = PrivacyCredential.CHAT
            }
        }
    }
    SettingsSelectionModal(
        visible = chooseDelay, title = stringResource(R.string.privacy_auto_lock), subtitle = stringResource(R.string.privacy_auto_lock_summary),
        onDismiss = { chooseDelay = false }
    ) {
        SettingsGroupCard {
            AutoLockDelay.entries.forEach { delay ->
                PrivacyLink(stringResource(delay.labelRes), if (delay == state.options.autoLock) stringResource(R.string.privacy_lock_selected) else "") {
                    chooseDelay = false
                    changeOption(delay.millis > state.options.autoLock.millis) {
                        controller.updateOptions { it.copy(autoLock = delay) }
                    }
                }
            }
        }
    }
    ActionConfirmDialog(
        visible = confirmDisable,
        title = stringResource(R.string.privacy_disable_chat_lock_prompt),
        description = stringResource(R.string.privacy_disable_chat_lock_desc),
        confirmLabel = stringResource(R.string.continue_action),
        icon = ConfirmIconType.ALERT,
        isDestructive = false,
        onConfirm = {
            confirmDisable = false
            authenticate(PrivacyCredential.CHAT, resources.getString(R.string.privacy_disable_chat_lock), controller::disableChatLock)
        },
        onDismiss = { confirmDisable = false }
    )
}

@Composable
internal fun LockedChatsScreen(onBack: () -> Unit, onOpenChat: (String) -> Unit, viewModel: PrivacyViewModel = hiltViewModel()) {
    val theme = LocalFlowTheme.current
    val resources = LocalResources.current
    val privacy = LocalPrivacyState.current
    val scope = rememberCoroutineScope()
    val conversations by produceState<List<Conversation>?>(null, privacy.lockedIds) {
        value = runCatching { viewModel.sms.loadConversations() }.getOrDefault(emptyList())
            .filter { privacy.isChatLocked(it.id, it.phoneNumber) }
    }
    var toRemove by remember { mutableStateOf<Conversation?>(null) }
    var verifyRemoval by remember { mutableStateOf<Conversation?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    SettingsPageLayout(title = stringResource(R.string.locked_conversations), onBack = onBack) { headerPadding ->
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = headerPadding).navigationBarsPadding().padding(vertical = 16.dp)
        ) {
            val items = conversations
            status?.let { Text(it, color = theme.dangerColor, modifier = Modifier.padding(16.dp)) }
            if (items.isNullOrEmpty()) {
                Text(
                    if (items == null) stringResource(R.string.privacy_loading_chats) else stringResource(R.string.privacy_no_locked_chats),
                    color = theme.textSecondary, modifier = Modifier.padding(16.dp)
                )
            } else {
                SettingsGroupCard {
                    items.forEach { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            ContactAvatar(item.title, item.phoneNumber, item.photoUri, item.avatarBg, 36.dp)
                            TextButton(onClick = { onOpenChat(item.id) }, modifier = Modifier.weight(1f)) {
                                Text(item.title, color = theme.textPrimary, modifier = Modifier.fillMaxWidth())
                            }
                            Icon(Icons.Outlined.Lock, stringResource(R.string.privacy_locked_chat), tint = theme.textSecondary, modifier = Modifier.size(17.dp))
                            TextButton(onClick = { toRemove = item }) { Text(stringResource(R.string.remove)) }
                        }
                    }
                }
            }
        }
    }
    ActionConfirmDialog(
        visible = toRemove != null,
        title = stringResource(R.string.privacy_remove_chat_lock_prompt),
        description = stringResource(R.string.privacy_remove_chat_lock_summary),
        confirmLabel = stringResource(R.string.continue_action),
        icon = ConfirmIconType.ALERT,
        isDestructive = false,
        onConfirm = { verifyRemoval = toRemove; toRemove = null },
        onDismiss = { toRemove = null }
    )
    verifyRemoval?.let { item ->
        PrivacyPinModal(viewModel.controller, PrivacyCredential.CHAT, stringResource(R.string.privacy_remove_chat_lock), onCancel = { verifyRemoval = null }) {
            verifyRemoval = null
            scope.launch {
                if (!viewModel.controller.unlockChatPermanently(item.id)) status = resources.getString(R.string.privacy_remove_chat_failed)
            }
        }
    }
}

@Composable
private fun CreatePinModal(
    credential: PrivacyCredential,
    onDismiss: () -> Unit,
    onSave: suspend (CharArray) -> Boolean,
    title: String = if (credential == PrivacyCredential.APP) stringResource(R.string.privacy_app_pin) else stringResource(R.string.privacy_chat_pin)
) {
    val theme = LocalFlowTheme.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var length by remember { mutableIntStateOf(6) }
    var first by remember { mutableStateOf<String?>(null) }
    var entered by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    SettingsSelectionModal(
        visible = true,
        title = title,
        subtitle = if (first == null) stringResource(R.string.privacy_pin_choose) else stringResource(R.string.privacy_pin_repeat),
        icon = Icons.Outlined.Lock,
        onDismiss = { if (!saving) onDismiss() },
        drawShadow = false
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                stringResource(R.string.privacy_pin_no_reset),
                color = theme.textSecondary, fontSize = scaledSp(13f)
            )
            if (first == null && !saving) {
                SegmentedTabRow(Modifier.selectableGroup().padding(vertical = 8.dp)) {
                    listOf(4, 6).forEach { digits ->
                        val selectedLength = length == digits
                        SegmentedTabPill(
                            label = stringResource(R.string.privacy_pin_length, digits),
                            selected = selectedLength,
                            onClick = {
                                if (!selectedLength) {
                                    length = digits
                                    entered = ""
                                    error = null
                                }
                            },
                            modifier = Modifier.weight(1f).semantics {
                                selected = selectedLength
                                role = Role.Tab
                            }
                        )
                    }
                }
            }
            PinPad(length, entered.length, enabled = !saving,
                error = error != null, onBackspace = { entered = entered.dropLast(1) },
                onDigit = { digit ->
                    val next = entered + digit
                    entered = next
                    error = null
                    if (next.length == length) {
                        entered = ""
                        when {
                            first == null -> first = next
                            first != next -> {
                                first = null
                                error = resources.getString(R.string.privacy_pin_mismatch)
                            }
                            else -> {
                                saving = true
                                first = null
                                scope.launch {
                                    val saved = onSave(next.toCharArray())
                                    saving = false
                                    if (saved) onDismiss() else error = resources.getString(R.string.privacy_pin_save_failed)
                                }
                            }
                        }
                    }
                }
            )
            error?.let { Text(it, color = theme.dangerColor) }
            TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun PrivacyToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    icon: ImageVector,
    hugeIcon: Int = 0,
    showDivider: Boolean = true,
    onToggle: (Boolean) -> Unit
) {
    SettingsRow(title, subtitle, icon, type = SettingsRowType.TOGGLE, isEnabled = checked,
        onToggle = onToggle, hugeIcon = hugeIcon, showDivider = showDivider)
}

@Composable
private fun PrivacyLink(
    title: String,
    subtitle: String = "",
    icon: ImageVector = Icons.Outlined.Key,
    hugeIcon: Int = 0,
    showDivider: Boolean = true,
    onOpen: () -> Unit
) {
    SettingsRow(title, subtitle, icon, type = SettingsRowType.LINK, onClick = onOpen,
        hugeIcon = hugeIcon, showDivider = showDivider)
}
