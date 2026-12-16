package com.flowmessage.ui.screens.settings

import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import com.flowmessage.ui.icons.AppIcon as Icon
import com.flowmessage.R
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.data.model.BlocklistNotificationOption
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.ThemedModalOverlay
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp

private enum class BlocklistAddMode {
    BLOCKED,
    EXCEPTION
}

private data class PolicyOptionUi(
    val option: BlocklistNotificationOption,
    @get:StringRes val title: Int,
    @get:StringRes val description: Int,
    val hugeIcon: Int
)

private val NOTIFICATION_POLICIES = listOf(
    PolicyOptionUi(
        option = BlocklistNotificationOption.ALL,
        title = R.string.block_notify_all,
        description = R.string.block_notify_all_desc,
        hugeIcon = R.drawable.hi_notification01
    ),
    PolicyOptionUi(
        option = BlocklistNotificationOption.BLOCKED_ONLY,
        title = R.string.block_badge_only,
        description = R.string.block_badge_only_desc,
        hugeIcon = R.drawable.hi_notification_block01
    ),
    PolicyOptionUi(
        option = BlocklistNotificationOption.NONE,
        title = R.string.block_notify_none,
        description = R.string.block_notify_none_desc,
        hugeIcon = R.drawable.hi_notification_off01
    )
)

@Composable
fun BlocklistScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val settings by viewModel.settings.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val toastState = rememberToastState()

    var addMode by remember { mutableStateOf<BlocklistAddMode?>(null) }
    var numberInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }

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
        SettingsPageLayout(title = stringResource(R.string.blocklist_spam), onBack = onBack) { headerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(top = headerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Exception Priority Banner
                val bannerBg = if (theme.isMonochrome) {
                    if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.04f)
                } else {
                    Color(0xFF10B981).copy(alpha = if (theme.isDark) 0.12f else 0.08f)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(bannerBg)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = if (theme.isMonochrome) theme.textPrimary else Color(0xFF10B981),
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.block_exceptions_rule),
                            color = theme.textPrimary,
                            fontSize = scaledSp(13f),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.block_exceptions_rule_desc),
                            color = theme.textSecondary,
                            fontSize = scaledSp(11.5f),
                            lineHeight = scaledSp(16f)
                        )
                    }
                }

                // Blocked Senders Section
                SettingsSectionCard(
                    icon = Icons.Outlined.Block,
                    iconTint = theme.dangerColor,
                    title = stringResource(R.string.block_senders_count, settings.blockedEntries.size),
                    subtitle = stringResource(R.string.block_senders_desc)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(theme.dangerColor.copy(alpha = 0.12f))
                                .clickable {
                                    numberInput = ""
                                    nameInput = ""
                                    addMode = BlocklistAddMode.BLOCKED
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = theme.dangerColor,
                                modifier = Modifier.size(15.dp),
                                hugeIcon = R.drawable.hi_unavailable
                            )
                            Text(
                                text = stringResource(R.string.block_add_sender),
                                color = theme.dangerColor,
                                fontSize = scaledSp(12f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (settings.blockedEntries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.block_empty_senders),
                                color = theme.textMuted,
                                fontSize = scaledSp(13f)
                            )
                        }
                    } else {
                        settings.blockedEntries.forEach { entry ->
                            BlocklistEntryRow(
                                number = entry.number,
                                subtitle = listOfNotNull(entry.name, stringResource(R.string.block_added_at, entry.addedAt)).joinToString(" • "),
                                deleteTint = theme.dangerColor,
                                dividerColor = dividerColor,
                                onDelete = { viewModel.removeBlockedEntry(entry.id) }
                            )
                        }
                    }
                }

                // Exceptions Whitelist Section
                val exceptionTint = if (theme.isMonochrome) theme.textPrimary else Color(0xFF10B981)
                val exceptionBg = if (theme.isMonochrome) theme.hoverBg else Color(0xFF10B981).copy(alpha = 0.12f)
                SettingsSectionCard(
                    icon = Icons.Outlined.Shield,
                    iconTint = exceptionTint,
                    title = stringResource(R.string.block_exceptions_count, settings.exceptionEntries.size),
                    subtitle = stringResource(R.string.block_exceptions_desc)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(exceptionBg)
                                .clickable {
                                    numberInput = ""
                                    nameInput = ""
                                    addMode = BlocklistAddMode.EXCEPTION
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = exceptionTint,
                                modifier = Modifier.size(15.dp),
                                hugeIcon = R.drawable.hi_shield_check
                            )
                            Text(
                                text = stringResource(R.string.block_add_exception),
                                color = exceptionTint,
                                fontSize = scaledSp(12f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (settings.exceptionEntries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.block_empty_exceptions),
                                color = theme.textMuted,
                                fontSize = scaledSp(13f)
                            )
                        }
                    } else {
                        settings.exceptionEntries.forEach { entry ->
                            BlocklistEntryRow(
                                number = entry.number,
                                subtitle = listOfNotNull(entry.name, stringResource(R.string.block_added_at, entry.addedAt)).joinToString(" • "),
                                deleteTint = theme.textMuted,
                                dividerColor = dividerColor,
                                onDelete = { viewModel.removeExceptionEntry(entry.id) }
                            )
                        }
                    }
                }

                // Quarantine Notification Policy
                SettingsSectionCard(
                    icon = Icons.Outlined.NotificationsOff,
                    iconTint = Color(0xFFF59E0B),
                    title = stringResource(R.string.block_notification_policy),
                    subtitle = stringResource(R.string.block_notification_policy_desc)
                ) {
                    NOTIFICATION_POLICIES.forEachIndexed { idx, policy ->
                        val isSelected = settings.blocklistNotifications == policy.option
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setBlocklistNotificationPolicy(policy.option) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(contentDescription = null, tint = theme.accent,
                                modifier = Modifier.padding(end = 10.dp).size(18.dp),
                                hugeIcon = policy.hugeIcon)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(policy.title),
                                    color = theme.textPrimary,
                                    fontSize = scaledSp(14f),
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(policy.description),
                                    color = theme.textSecondary,
                                    fontSize = scaledSp(11.5f)
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = stringResource(R.string.privacy_lock_selected),
                                    tint = theme.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (idx < NOTIFICATION_POLICIES.lastIndex) {
                            HorizontalDivider(
                                color = dividerColor,
                                thickness = 0.5.dp
                            )
                        }
                    }
                }
            }
        }

        var cachedAddMode by remember { mutableStateOf<BlocklistAddMode?>(null) }
        if (addMode != null) cachedAddMode = addMode
        cachedAddMode?.let { mode ->
            AddBlocklistEntryDialog(
                visible = addMode != null,
                title = if (mode == BlocklistAddMode.BLOCKED) {
                    stringResource(R.string.block_add_sender)
                } else {
                    stringResource(R.string.block_add_exception)
                },
                number = numberInput,
                name = nameInput,
                onNumberChange = { numberInput = it },
                onNameChange = { nameInput = it },
                onSave = {
                    val saved = if (mode == BlocklistAddMode.BLOCKED) {
                        viewModel.addBlockedEntry(numberInput, nameInput)
                    } else {
                        viewModel.addExceptionEntry(numberInput, nameInput)
                    }
                    if (saved) {
                        addMode = null
                    }
                },
                onDismiss = { addMode = null }
            )
        }

        ToastHost(
            toastState = toastState,
            modifier = Modifier.navigationBarsPadding()
        )
    }
}

@Composable
private fun BlocklistEntryRow(
    number: String,
    subtitle: String,
    deleteTint: Color,
    dividerColor: Color,
    onDelete: () -> Unit
) {
    val theme = LocalFlowTheme.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = number,
                    color = theme.textPrimary,
                    fontSize = scaledSp(14f),
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = theme.textSecondary,
                    fontSize = scaledSp(11.5f)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.remove),
                    tint = deleteTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 20.dp),
            color = dividerColor,
            thickness = 0.5.dp
        )
    }
}

@Composable
private fun AddBlocklistEntryDialog(
    visible: Boolean,
    title: String,
    number: String,
    name: String,
    onNumberChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    ThemedModalOverlay(
        visible = visible,
        onDismiss = onDismiss,
        maxWidth = 350.dp
    ) {
        Column(modifier = Modifier.padding(24.dp)) {
            Text(
                text = title,
                color = theme.textPrimary,
                fontSize = scaledSp(19f),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(16.dp))
            SettingsTextField(
                value = number,
                onValueChange = onNumberChange,
                label = stringResource(R.string.block_sender),
                singleLine = true,
                placeholder = stringResource(R.string.block_number_hint),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            SettingsTextField(
                value = name,
                onValueChange = onNameChange,
                label = stringResource(R.string.block_sender_label),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, theme.border)
                ) {
                    Text(stringResource(R.string.cancel), color = theme.textPrimary, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = theme.accent,
                        contentColor = theme.accentText
                    )
                ) {
                    Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
