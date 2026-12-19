package com.flowmessage.ui.screens.settings

import com.flowmessage.data.model.ChannelImportanceLevel

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.flowmessage.R
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.HapticStyle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.SettingsVoice
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowmessage.data.model.NotificationDiagnostics
import com.flowmessage.data.model.ReadOutLoudOption
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.scaledSp

private val RATE_OPTIONS = listOf(
    0.75f to "0.75×",
    1.0f to "1.0×",
    1.25f to "1.25×",
    1.5f to "1.5×"
)
private val RATE_LABELS = RATE_OPTIONS.map { it.second }

@Composable
fun SoundScreen(
    onBack: () -> Unit,
    viewModel: SoundSettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val settings by viewModel.settings.collectAsState()
    val diagnostics by viewModel.diagnostics.collectAsState()
    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val toastState = rememberToastState()

    var showHapticStyles by remember { mutableStateOf(false) }
    var showCustomHaptics by remember { mutableStateOf(false) }
    var showReadAloudPicker by remember { mutableStateOf(false) }
    var showVoices by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val catalog by viewModel.voices.catalog.collectAsState()
    val selected = viewModel.voices.find(settings.offlineVoice)
    val voiceError by viewModel.voices.error.collectAsState()
    LaunchedEffect(voiceError, showVoices) {
        if (!showVoices) voiceError?.let {
            toastState.show(viewModel.voices.context.getString(it), type = ToastType.INFO)
            viewModel.voices.error.value = null
        }
    }
    val motion = LocalMotionConfig.current

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDiagnostics()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.dismissPreview()
        }
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let { msg ->
            toastState.show(msg, type = ToastType.INFO)
            viewModel.clearToast()
        }
    }

    val containerBg = if (!theme.isWallpaperActive && theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        theme.bg
    } else {
        Color.Transparent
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
        SettingsPageLayout(title = stringResource(R.string.sound_vibration), onBack = onBack) { headerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(top = headerPadding + 8.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
            ) {
                item(key = "sound") {
                    SettingsSectionCard(
                        title = stringResource(R.string.sound),
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        SettingsRow(
                            hugeIcon = R.drawable.hi_notification01,
                            title = stringResource(R.string.sound_incoming_channel),
                            subtitle = if (diagnostics?.channelExists == true) {
                                stringResource(R.string.notification_channel_status,
                                    stringResource(when (diagnostics?.channelImportanceLevel) {
                                        ChannelImportanceLevel.HIGH -> R.string.notification_importance_high
                                        ChannelImportanceLevel.DEFAULT -> R.string.notification_importance_default
                                        ChannelImportanceLevel.LOW -> R.string.notification_importance_low
                                        ChannelImportanceLevel.MIN -> R.string.notification_importance_min
                                        ChannelImportanceLevel.NONE -> R.string.notification_importance_none
                                        else -> R.string.notification_importance_unknown
                                    }),
                                    boolLabel(diagnostics?.channelSoundConfigured),
                                    boolLabel(diagnostics?.channelVibration))
                            } else {
                                stringResource(R.string.notification_channel_setup)
                            },
                            icon = Icons.Outlined.Notifications,
                            iconColor = Color(0xFF10B981),
                            type = SettingsRowType.LINK,
                            onClick = viewModel::openChannelNotificationSettings
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_volume_high,
                            title = stringResource(R.string.sound_system_notification),
                            subtitle = stringResource(R.string.sound_system_notification_description),
                            icon = Icons.AutoMirrored.Outlined.VolumeUp,
                            iconColor = Color(0xFF3B82F6),
                            type = SettingsRowType.LINK,
                            onClick = viewModel::openChannelNotificationSettings
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_delivered_sent,
                            title = stringResource(R.string.sound_delivery),
                            subtitle = stringResource(R.string.sound_delivery_description),
                            type = SettingsRowType.TOGGLE,
                            isEnabled = settings.deliverySoundEnabled,
                            onToggle = viewModel::setDeliverySoundEnabled
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_sent,
                            title = stringResource(R.string.sound_test_sms),
                            subtitle = stringResource(R.string.notification_test_explanation),
                            icon = Icons.AutoMirrored.Outlined.Send,
                            iconColor = Color(0xFF8B5CF6),
                            type = SettingsRowType.LINK,
                            showDivider = false,
                            onClick = viewModel::sendTestNotification
                        )
                    }
                }
                item(key = "notifications") {
                    NotificationDiagnosticsCard(
                        diagnostics = diagnostics,
                        onOpenAppNotificationSettings = viewModel::openAppNotificationSettings,
                        onOpenAppDetailsSettings = viewModel::openAppDetailsSettings
                    )
                }
                item(key = "vibration") {
                    SettingsSectionCard(
                        title = stringResource(R.string.vibration),
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        SettingsRow(
                            hugeIcon = R.drawable.hi_vibrate,
                            title = stringResource(R.string.haptic_feedback),
                            subtitle = stringResource(R.string.haptic_feedback_description),
                            type = SettingsRowType.TOGGLE,
                            isEnabled = settings.hapticEnabled,
                            toggleFeedback = false,
                            onToggle = viewModel::setHapticEnabled
                        )
                        SettingsRow(
                            hugeIcon = R.drawable.hi_sliders_horizontal,
                            title = stringResource(R.string.haptic_feedback_style),
                            subtitle = stringResource(R.string.haptic_feedback_style_description),
                            type = SettingsRowType.VALUE,
                            value = stringResource(settings.hapticStyle.labelRes),
                            showDivider = false,
                            feedbackAction = HapticAction.MODAL_OPEN,
                            onClick = { showHapticStyles = true }
                        )
                    }
                }
                item(key = "voice") {
                    SettingsSectionCard(
                        title = stringResource(R.string.sound_voice_speech),
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                    ) {
                        SettingsRow(
                            hugeIcon = R.drawable.hi_mic01,
                            title = stringResource(R.string.sound_read_aloud),
                            subtitle = stringResource(R.string.sound_read_aloud_description),
                            type = SettingsRowType.VALUE,
                            value = readAloudLabel(settings.readOutLoud),
                            showDivider = false,
                            feedbackAction = HapticAction.MODAL_OPEN,
                            onClick = { showReadAloudPicker = true }
                        )
                        if (settings.readOutLoud == ReadOutLoudOption.ALWAYS) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.WarningAmber, null, Modifier.size(16.dp), theme.textSecondary)
                                }
                                Text(
                                    text = stringResource(R.string.sound_read_aloud_privacy),
                                    color = theme.textSecondary,
                                    fontSize = scaledSp(12f),
                                    lineHeight = scaledSp(16f)
                                )
                            }
                        }
                        if (catalog.isNotEmpty()) {
                            VoiceDivider(dividerColor)
                            VoiceOptions(
                                title = stringResource(R.string.voice_source),
                                icon = R.drawable.hi_audio_wave01,
                                labels = listOf(stringResource(R.string.voice_system), stringResource(R.string.voice_offline)),
                                selectedIndex = if (selected == null) 0 else 1
                            ) { index ->
                                if (index == 0) viewModel.selectVoice(null) else showVoices = true
                            }
                            VoiceDivider(dividerColor)
                            selected?.let { p ->
                                SettingsRow(hugeIcon = R.drawable.hi_mic01,
                                    title = settings.offlineVoice.orEmpty().substringAfterLast('/'),
                                    subtitle = "${p.locale(p.index(settings.offlineVoice)).displayName} · ${p.family} ${p.name}",
                                    type = SettingsRowType.LINK, onClick = { showVoices = true })
                            }
                            SettingsRow(hugeIcon = R.drawable.hi_sliders_horizontal,
                                title = stringResource(R.string.voice_manage),
                                subtitle = stringResource(R.string.voice_description),
                                type = SettingsRowType.LINK, feedbackAction = HapticAction.MODAL_OPEN,
                                showDivider = false,
                                onClick = { showVoices = true })
                        }

                        AnimatedVisibility(
                            visible = settings.readOutLoud != ReadOutLoudOption.OFF || selected != null,
                            enter = fadeIn(motion.defaultEffects()) +
                                expandVertically(motion.spatial(motion.defaultEffects()), expandFrom = Alignment.Top),
                            exit = fadeOut(motion.fastEffects()) +
                                shrinkVertically(motion.spatial(motion.defaultEffects()), shrinkTowards = Alignment.Top)
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                VoiceDivider(dividerColor)
                                VoiceOptions(
                                    title = stringResource(R.string.sound_speech_speed),
                                    icon = R.drawable.hi_dashboard_speed01,
                                    labels = RATE_LABELS,
                                    selectedIndex = RATE_OPTIONS.indexOfFirst { it.first == settings.ttsRate }
                                ) { viewModel.setTtsRate(RATE_OPTIONS[it].first) }
                                if (selected == null) VoiceDivider(dividerColor)
                                if (selected == null) SettingsRow(
                                    hugeIcon = R.drawable.hi_sliders_horizontal,
                                    title = stringResource(R.string.sound_voice_settings),
                                    subtitle = stringResource(R.string.sound_system_tts_description),
                                    icon = Icons.Outlined.SettingsVoice,
                                    iconColor = theme.accent,
                                    type = SettingsRowType.LINK,
                                    showDivider = false,
                                    onClick = viewModel::openTtsSettings
                                )
                                val sample = stringResource(R.string.sound_voice_preview_sample)
                                val preparing by viewModel.voices.engine.preparingPreview.collectAsState()
                                if (!showVoices && isSpeaking && preparing != null && preparing == settings.offlineVoice) {
                                    Text(stringResource(R.string.voice_preparing_preview),
                                        modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp),
                                        color = theme.textSecondary, fontSize = scaledSp(13f))
                                }
                                Button(
                                    onClick = { viewModel.toggleVoicePreview(sample) },
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                                        .padding(bottom = 12.dp).heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSpeaking) theme.dangerColor else theme.accent,
                                        contentColor = if (isSpeaking) Color.White else theme.accentText
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(if (isSpeaking) R.string.sound_voice_preview_stop else R.string.sound_voice_preview),
                                        textAlign = TextAlign.Center,
                                        fontSize = scaledSp(14f),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showVoices) VoiceSheet(viewModel) { showVoices = false }
        HapticStyleModal(
            visible = showHapticStyles,
            selectedStyle = settings.hapticStyle,
            onSelect = { style ->
                viewModel.setHapticStyle(style)
                showHapticStyles = false
                showCustomHaptics = style == HapticStyle.CUSTOM
            },
            onDismiss = { showHapticStyles = false }
        )
        CustomHapticModal(
            visible = showCustomHaptics,
            settings = settings,
            onSave = { preferences ->
                viewModel.saveCustomHaptics(preferences) { showCustomHaptics = false }
            },
            onDismiss = { showCustomHaptics = false }
        )

        SettingsSelectionModal(
            visible = showReadAloudPicker,
            title = stringResource(R.string.sound_read_aloud),
            subtitle = stringResource(R.string.sound_read_aloud_description),
            onDismiss = { showReadAloudPicker = false }
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = SettingsDimensions.ModalHorizontalPadding, vertical = 8.dp)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReadOutLoudOption.entries.forEach { option ->
                    SettingsSelectionCard(
                        title = readAloudLabel(option),
                        description = stringResource(when (option) {
                            ReadOutLoudOption.OFF -> R.string.sound_read_aloud_off_description
                            ReadOutLoudOption.ALWAYS -> R.string.sound_read_aloud_privacy
                            ReadOutLoudOption.HEADPHONES -> R.string.sound_read_aloud_headphones_description
                        }),
                        isSelected = settings.readOutLoud == option,
                        showSelectedBorder = true,
                        onClick = {
                            viewModel.setReadOutLoud(option)
                            showReadAloudPicker = false
                        }
                    )
                }
            }
        }

        ToastHost(
            toastState = toastState,
            modifier = Modifier.navigationBarsPadding()
        )
    }
}

@Composable
private fun NotificationDiagnosticsCard(
    diagnostics: NotificationDiagnostics?,
    onOpenAppNotificationSettings: () -> Unit,
    onOpenAppDetailsSettings: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val cardBg = if (theme.style != SurfaceStyle.SOLID && theme.style != SurfaceStyle.RETRO) {
        if (theme.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.03f)
    } else {
        if (theme.isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
    }
    Column(
        modifier = Modifier.fillMaxWidth()
            .padding(horizontal = SettingsDimensions.ScreenHorizontalPadding)
            .clip(RoundedCornerShape(SettingsDimensions.SectionCardRadius))
            .background(cardBg).padding(16.dp)
    ) {
        Text(stringResource(R.string.notifications), color = theme.textPrimary,
            fontSize = scaledSp(14f), fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(10.dp))
        diagnostics?.let { state ->
            val guidance = when {
                !state.isDefaultSms -> R.string.notification_role_needed
                !state.hasPostNotificationPermission || !state.areNotificationsEnabled -> R.string.message_notifications_off
                !state.channelExists -> R.string.notification_missing_channel
                state.channelImportance == 0 || state.groupBlocked == true -> R.string.notification_blocked_channel
                state.backgroundRestricted == true -> R.string.notification_background_restricted
                state.isXiaomi -> R.string.notification_xiaomi_help
                state.isOppoFamily -> R.string.notification_oppo_help
                else -> R.string.notification_general_help
            }
            Text(stringResource(guidance), color = theme.textSecondary,
                fontSize = scaledSp(12f), lineHeight = scaledSp(18f))
        }
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val btnBg = if (theme.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFE2E8F0)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(btnBg)
                    .clickable(onClick = onOpenAppNotificationSettings)
                    .padding(vertical = 10.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = theme.accent,
                    modifier = Modifier.size(13.dp),
                    hugeIcon = R.drawable.hi_notification01
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.sound_app_notifications),
                    color = theme.textPrimary,
                    fontSize = scaledSp(12f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(btnBg)
                    .clickable(onClick = onOpenAppDetailsSettings)
                    .padding(vertical = 10.dp, horizontal = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = theme.accent,
                    modifier = Modifier.size(13.dp),
                    hugeIcon = R.drawable.hi_battery_full
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.sound_app_info_battery),
                    color = theme.textPrimary,
                    fontSize = scaledSp(12f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun VoiceDivider(color: Color) {
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = 0.5.dp, color = color)
}

@Composable
private fun VoiceOptions(
    title: String,
    @androidx.annotation.DrawableRes icon: Int,
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val theme = LocalFlowTheme.current
    val labelSize = scaledSp(12f)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(hugeIcon = icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = theme.accent)
            Text(title, color = theme.textPrimary, fontSize = scaledSp(15f), fontWeight = FontWeight.SemiBold)
        }
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            // Keep complete rows when a narrow screen or larger type needs more room.
            val minCell = with(androidx.compose.ui.platform.LocalDensity.current) { labelSize.toDp() } * (if (labels.size == 2) 11f else 5f)
            val columns = when {
                maxWidth >= minCell * labels.size + 8.dp * (labels.size - 1) -> labels.size
                maxWidth >= minCell * 2 + 8.dp -> 2
                else -> 1
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (start in labels.indices step columns) {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (index in start until minOf(start + columns, labels.size)) {
                            val selected = selectedIndex == index
                            Box(
                                modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(if (selected) theme.accent else theme.searchBg)
                                    .selectable(selected = selected, role = Role.RadioButton) { onSelect(index) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = labels[index],
                                    color = if (selected) theme.accentText else theme.textPrimary,
                                    fontSize = labelSize,
                                    textAlign = TextAlign.Center,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun readAloudLabel(option: ReadOutLoudOption): String = stringResource(when (option) {
    ReadOutLoudOption.OFF -> R.string.off
    ReadOutLoudOption.ALWAYS -> R.string.sound_read_aloud_always
    ReadOutLoudOption.HEADPHONES -> R.string.sound_read_aloud_headphones
})

@Composable
private fun boolLabel(value: Boolean?): String = when (value) {
    true -> stringResource(R.string.on)
    false -> stringResource(R.string.off)
    null -> "—"
}
