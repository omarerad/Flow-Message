package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalConfiguration
import com.flowmessage.R
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.data.model.ContactAvatarStyle
import com.flowmessage.data.model.DateFormatOption
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.DateFormatter

@Composable
fun DisplayScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val settings by viewModel.settings.collectAsState()

    var showDateFormatModal by remember { mutableStateOf(false) }
    var showAvatarStyleSheet by remember { mutableStateOf(false) }

    val containerBg = if (!theme.isWallpaperActive && (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO)) {
        theme.bg
    } else {
        Color.Transparent
    }

    val sampleNowMs = remember { System.currentTimeMillis() }
    val locale = LocalConfiguration.current.locales[0]
    val currentFormatPreview = remember(settings.dateFormat, sampleNowMs, locale) {
        DateFormatter.formatDate(sampleNowMs, settings.dateFormat, locale)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        SettingsPageLayout(title = stringResource(R.string.display_settings), onBack = onBack) { headerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(top = headerPadding)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
            ) {
                // SECTION 1: DATE & TIME FORMAT
                SettingsSectionCard(
                    title = stringResource(R.string.display_date_time_format),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        title = settings.dateFormat.label,
                        subtitle = stringResource(R.string.display_date_example, currentFormatPreview),
                        icon = Icons.Outlined.CalendarMonth,
                        iconColor = Color(0xFF3B82F6),
                        type = SettingsRowType.LINK,
                        onClick = {
                            viewModel.triggerClickHaptic()
                            showDateFormatModal = true
                        }
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_clock01,
                        title = stringResource(R.string.display_24h),
                        subtitle = stringResource(R.string.display_24h_description),
                        icon = Icons.Outlined.Schedule,
                        iconColor = Color(0xFF3B82F6),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.use24HourTime,
                        showDivider = false,
                        onToggle = viewModel::setUse24HourTime
                    )
                }

                // SECTION 2: CONTACT PHOTOS
                SettingsSectionCard(
                    title = stringResource(R.string.display_contact_photos),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_user_circle,
                        title = stringResource(R.string.display_show_photos),
                        subtitle = stringResource(R.string.display_show_photos_description),
                        icon = Icons.Outlined.AccountCircle,
                        iconColor = Color(0xFF3B82F6),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.showProfilePhotos,
                        onToggle = viewModel::setShowProfilePhotos
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_user_group,
                        title = stringResource(R.string.display_generate_avatars),
                        subtitle = stringResource(R.string.display_generate_avatars_description),
                        icon = Icons.Outlined.Group,
                        iconColor = Color(0xFF3B82F6),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.assignContactPhotos,
                        onToggle = viewModel::setAssignContactPhotos
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.triggerClickHaptic()
                                showAvatarStyleSheet = true
                            }
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Face,
                            contentDescription = null,
                            tint = theme.accent,
                            modifier = Modifier.padding(end = 16.dp).size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.display_contact_avatar_style),
                                color = theme.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = stringResource(settings.contactAvatarStyle.labelRes),
                                color = theme.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ContactAvatar(name = "Alice", size = 28.dp, styleOverride = settings.contactAvatarStyle)
                            ContactAvatar(name = "Sam", size = 28.dp, styleOverride = settings.contactAvatarStyle)
                            ContactAvatar(name = "Maya", size = 28.dp, styleOverride = settings.contactAvatarStyle)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = theme.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // SECTION 3: PREVIEWS & LOCK SCREEN
                SettingsSectionCard(
                    title = stringResource(R.string.display_previews_lock_screen),
                    subtitle = stringResource(R.string.display_previews_lock_screen_summary),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SettingsRow(
                        hugeIcon = R.drawable.hi_link_square01,
                        title = stringResource(R.string.display_link_previews),
                        subtitle = stringResource(R.string.display_link_previews_description),
                        type = SettingsRowType.TOGGLE,
                        isEnabled = settings.showLinkPreviews,
                        onToggle = viewModel::setShowLinkPreviews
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

        SettingsSelectionModal(
            visible = showDateFormatModal,
            title = stringResource(R.string.display_choose_date_format),
            subtitle = stringResource(R.string.display_choose_date_format_description),
            onDismiss = { showDateFormatModal = false },
            topContent = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 72.dp)
                        .clip(RoundedCornerShape(SettingsDimensions.BannerCardRadius))
                        .background(
                            Brush.horizontalGradient(
                                0.0f to theme.surfaceSolid,
                                0.25f to theme.accent.copy(alpha = 0.22f),
                                0.70f to theme.accent.copy(alpha = 0.62f),
                                1.0f to theme.accent.copy(alpha = 0.85f)
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.dateFormat.label,
                                color = theme.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.display_active_date_format),
                                color = theme.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .widthIn(max = 148.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(theme.surfaceSolid)
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = currentFormatPreview,
                                color = theme.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
            ) {
                items(DateFormatOption.entries, key = { it.id }) { option ->
                    val isSelected = settings.dateFormat == option
                    val preview = DateFormatter.formatDate(sampleNowMs, option, locale)
                    SettingsSelectionCard(
                        title = option.label,
                        description = "",
                        isSelected = isSelected,
                        onClick = { viewModel.setDateFormat(option) },
                        bannerColor = theme.surfaceSolid,
                        hasPreview = true,
                        showSelectedBorder = true,
                        minHeight = 56.dp,
                        titleMaxLines = 2,
                        trailingContent = {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 142.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(theme.surfaceSolid)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = preview,
                                    color = theme.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    ) {
                        Box(
                            modifier = Modifier.matchParentSize()
                                .background(Brush.horizontalGradient(
                                    listOf(theme.surfaceSolid, lerp(theme.surfaceSolid, theme.accent, 0.24f))
                                )),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = theme.accent.copy(alpha = 0.25f),
                                modifier = Modifier.padding(end = 116.dp).size(44.dp)
                            )
                        }
                    }
                }
            }
        }

        ContactAvatarStyleModal(
            visible = showAvatarStyleSheet,
            selectedStyle = settings.contactAvatarStyle,
            onSelect = { style ->
                viewModel.setContactAvatarStyle(style)
            },
            onDismiss = { showAvatarStyleSheet = false }
        )
    }
}

@Composable
private fun ContactAvatarStyleModal(
    visible: Boolean,
    selectedStyle: ContactAvatarStyle,
    onSelect: (ContactAvatarStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val existingStyles = remember {
        listOf(
            ContactAvatarStyle.INITIALS,
            ContactAvatarStyle.ABSTRACT,
            ContactAvatarStyle.ILLUSTRATED,
            ContactAvatarStyle.MINIMAL
        )
    }
    val additionalStyles = remember {
        ContactAvatarStyle.ADDITIONAL_ILLUSTRATION_STYLES + ContactAvatarStyle.RANDOMIZED
    }

    SettingsSelectionModal(
        visible = visible,
        title = stringResource(R.string.display_contact_avatar_style),
        subtitle = stringResource(R.string.display_contact_avatar_style_description),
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
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(selectedStyle.labelRes),
                            color = theme.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(selectedStyle.descriptionRes),
                            color = theme.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ContactAvatar(name = "Alice", size = 34.dp, styleOverride = selectedStyle)
                        ContactAvatar(name = "Sam", size = 34.dp, styleOverride = selectedStyle)
                        ContactAvatar(name = "Maya", size = 34.dp, styleOverride = selectedStyle)
                    }
                }
            }
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            item(key = "header_existing") {
                Text(
                    text = stringResource(R.string.display_avatar_existing),
                    color = theme.textSecondary,
                    fontSize = scaledSp(11f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            items(existingStyles, key = { it.id }) { style ->
                AvatarStyleOption(style, selectedStyle, onSelect)
            }
            item(key = "header_additional") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.display_avatar_additional),
                    color = theme.textSecondary,
                    fontSize = scaledSp(11f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
            items(additionalStyles, key = { it.id }) { style ->
                AvatarStyleOption(style, selectedStyle, onSelect)
            }
        }
    }
}

@Composable
private fun AvatarStyleOption(
    style: ContactAvatarStyle,
    selectedStyle: ContactAvatarStyle,
    onSelect: (ContactAvatarStyle) -> Unit
) {
    val theme = LocalFlowTheme.current
    SettingsSelectionCard(
        title = stringResource(style.labelRes),
        description = stringResource(style.descriptionRes),
        isSelected = style == selectedStyle,
        onClick = { onSelect(style) },
        bannerColor = theme.surfaceSolid,
        hasPreview = true,
        showSelectedBorder = true,
        minHeight = 84.dp,
        titleMaxLines = 2,
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ContactAvatar(name = "Alice", size = 30.dp, styleOverride = style)
                ContactAvatar(name = "Sam", size = 30.dp, styleOverride = style)
                ContactAvatar(name = "Maya", size = 30.dp, styleOverride = style)
            }
        }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                color = theme.accent.copy(alpha = 0.12f),
                radius = size.height * 0.75f,
                center = Offset(size.width - size.height * 0.95f, size.height * 0.68f)
            )
            drawCircle(
                color = theme.accent.copy(alpha = 0.20f),
                radius = size.height * 0.85f,
                center = Offset(size.width - size.height * 0.3f, size.height * 0.25f)
            )
        }
    }
}
