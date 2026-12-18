package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.SwipeAction
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.parseColorHex

private enum class SwipeTargetSide {
    LEFT,
    RIGHT
}

@Composable
fun GesturesScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val settings by viewModel.settings.collectAsState()
    var modalTarget by remember { mutableStateOf<SwipeTargetSide?>(null) }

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
        SettingsPageLayout(title = stringResource(R.string.swipe_gestures), onBack = onBack) { headerPadding ->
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
                    title = stringResource(R.string.gesture_swipe_actions),
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp)
                ) {
                    SwipeBetweenTabsRow(
                        checked = settings.swipeBetweenHomeTabs,
                        onToggle = viewModel::setSwipeBetweenHomeTabs
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_arrow_right02,
                        title = stringResource(R.string.gesture_swipe_right),
                        subtitle = stringResource(settings.leftSwipeAction.localizedLabelRes()),
                        enabled = !settings.swipeBetweenHomeTabs,
                        icon = Icons.AutoMirrored.Outlined.ArrowForward,
                        iconColor = Color(0xFF10B981),
                        type = SettingsRowType.LINK,
                        onClick = {
                            viewModel.triggerClickHaptic()
                            modalTarget = SwipeTargetSide.LEFT
                        }
                    )
                    SettingsRow(
                        hugeIcon = R.drawable.hi_arrow_left02,
                        title = stringResource(R.string.gesture_swipe_left),
                        subtitle = stringResource(settings.rightSwipeAction.localizedLabelRes()),
                        enabled = !settings.swipeBetweenHomeTabs,
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        iconColor = Color(0xFFEF4444),
                        type = SettingsRowType.LINK,
                        showDivider = false,
                        onClick = {
                            viewModel.triggerClickHaptic()
                            modalTarget = SwipeTargetSide.RIGHT
                        }
                    )
                }
            }
        }

        var cachedModalTarget by remember { mutableStateOf<SwipeTargetSide?>(null) }
        if (modalTarget != null) cachedModalTarget = modalTarget
        cachedModalTarget?.let { side ->
            val currentAction = if (side == SwipeTargetSide.LEFT) {
                settings.leftSwipeAction
            } else {
                settings.rightSwipeAction
            }
            SettingsSelectionModal(
                visible = modalTarget != null && !settings.swipeBetweenHomeTabs,
                title = if (side == SwipeTargetSide.LEFT) "Swipe Right Action" else "Swipe Left Action",
                subtitle = stringResource(R.string.gesture_choose_swipe),
                onDismiss = { modalTarget = null },
                topContent = {
                    val actionColor = if (theme.isMonochrome) theme.accent else parseColorHex(currentAction.colorHex)
                    val isLeftAction = side == SwipeTargetSide.LEFT
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SettingsDimensions.CompactBannerHeight)
                            .clip(RoundedCornerShape(SettingsDimensions.BannerCardRadius))
                            .background(
                                if (isLeftAction) {
                                    Brush.horizontalGradient(
                                        0.0f to actionColor.copy(alpha = 0.88f),
                                        0.32f to actionColor.copy(alpha = 0.68f),
                                        0.75f to actionColor.copy(alpha = 0.22f),
                                        1.0f to theme.surfaceSolid
                                    )
                                } else {
                                    Brush.horizontalGradient(
                                        0.0f to theme.surfaceSolid,
                                        0.25f to actionColor.copy(alpha = 0.22f),
                                        0.68f to actionColor.copy(alpha = 0.68f),
                                        1.0f to actionColor.copy(alpha = 0.88f)
                                    )
                                }
                            )
                            .padding(horizontal = 18.dp),
                        contentAlignment = if (isLeftAction) Alignment.CenterStart else Alignment.CenterEnd
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.White.copy(alpha = 0.22f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isLeftAction) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.30f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 18.dp, height = 3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.White.copy(alpha = 0.9f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(width = 12.dp, height = 3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.White.copy(alpha = 0.65f))
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 18.dp, height = 3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.White.copy(alpha = 0.9f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(width = 12.dp, height = 3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.White.copy(alpha = 0.65f))
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.30f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
                    verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
                ) {
                    items(SwipeAction.entries, key = { it.id }) { action ->
                        val isSelected = currentAction == action
                        SettingsSelectionCard(
                            title = stringResource(action.localizedLabelRes()),
                            description = if (side == SwipeTargetSide.LEFT) "Triggered on right swipe" else "Triggered on left swipe",
                            isSelected = isSelected,
                            showSelectedBorder = false,
                            onClick = {
                                if (side == SwipeTargetSide.LEFT) {
                                    viewModel.setLeftSwipeAction(action)
                                } else {
                                    viewModel.setRightSwipeAction(action)
                                }
                                modalTarget = null
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SwipeBetweenTabsRow(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    enabled: Boolean = true,
    showDivider: Boolean = true
) {
    SettingsRow(
        hugeIcon = R.drawable.hi_arrow_left_right,
        title = stringResource(R.string.swipe_between_tabs),
        subtitle = stringResource(R.string.swipe_between_tabs_summary),
        icon = Icons.Outlined.SwapHoriz,
        type = SettingsRowType.TOGGLE,
        isEnabled = checked,
        onToggle = onToggle,
        enabled = enabled,
        showDivider = showDivider
    )
}

private fun SwipeAction.localizedLabelRes(): Int = when (this) {
    SwipeAction.CALL -> R.string.gesture_call
    SwipeAction.SMS -> R.string.gesture_open_chat
    SwipeAction.BLOCK -> R.string.gesture_block_sms
    SwipeAction.FAVORITE -> R.string.gesture_favorite
    SwipeAction.VIEW_CONTACT -> R.string.gesture_contact
    SwipeAction.WHATSAPP -> R.string.chat_open_whatsapp
    SwipeAction.MARK_AS_READ -> R.string.mark_as_read
    SwipeAction.ARCHIVE -> R.string.archive
    SwipeAction.PIN -> R.string.gesture_pin
    SwipeAction.MUTE -> R.string.gesture_mute
    SwipeAction.DELETE -> R.string.delete
    SwipeAction.NONE -> R.string.gesture_none
}
