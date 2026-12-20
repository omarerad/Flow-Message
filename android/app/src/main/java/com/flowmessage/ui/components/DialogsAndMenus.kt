package com.flowmessage.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.outlined.Lock

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import com.flowmessage.ui.theme.glassModalForeground
import com.flowmessage.ui.theme.LocalMotionConfig
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import com.flowmessage.ui.icons.AppIcon as Icon
import com.flowmessage.ui.icons.LocalRetroIcons
import com.flowmessage.R
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.flowmessage.ui.navigation.LocalAdaptivePaneBounds
import com.flowmessage.ui.navigation.localAnchor
import com.flowmessage.ui.navigation.retainLayoutSize
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import com.flowmessage.data.model.HapticAction
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.SimCardInfo
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.theme.glassAwareScrimAlpha
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.opaqueHeaderBackground
import com.flowmessage.ui.theme.ModalMotion
import com.flowmessage.ui.theme.OverlayMenu
import com.flowmessage.ui.theme.OverlayScrim
import com.flowmessage.ui.theme.OverlaySurface
import com.flowmessage.ui.theme.contextMenuPlacement
import com.flowmessage.ui.theme.MotionScales
import com.flowmessage.ui.theme.MotionSprings
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.RecipientUtils
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// -----------------------------------------------------------------------------
// UnreadCountBadge
// -----------------------------------------------------------------------------

@Composable
fun UnreadCountBadge(
    count: Int,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    fontSize: TextUnit = 11.sp,
    containerColor: Color = LocalFlowTheme.current.collectionColors?.unread ?: LocalFlowTheme.current.accent,
    contentColor: Color = LocalFlowTheme.current.collectionColors?.unreadText ?: LocalFlowTheme.current.accentText
) {
    val label = if (count > 99) "99+" else count.toString()
    val horizontalPad = if (label.length > 1) 6.dp else 0.dp
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = size, minHeight = size)
            .height(size)
            .clip(RoundedCornerShape(size / 2))
            .background(containerColor)
            .padding(horizontal = horizontalPad),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontFeatureSettings = "tnum",
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(
                    alignment = LineHeightStyle.Alignment.Center,
                    trim = LineHeightStyle.Trim.Both
                )
            )
        )
    }
}

// -----------------------------------------------------------------------------
// 1. SimSelectDialog
// -----------------------------------------------------------------------------

/**
 * Compact notched SIM card icon with the slot number (`1` or `2`) centered inside.
 */
@Composable
fun SimIconBadge(
    slot: Int,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(width = 20.dp, height = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!LocalRetroIcons.current) {
            Icon(
                contentDescription = null,
                tint = containerColor,
                modifier = Modifier.fillMaxSize(),
                hugeIcon = R.drawable.hi_simcard_badge
            )
        } else Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = w * 0.18f
            val cut = w * 0.34f
            val path = Path().apply {
                moveTo(r, 0f)
                lineTo(w - cut, 0f)
                lineTo(w, cut)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                lineTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                close()
            }
            drawPath(path = path, color = containerColor)
        }
        Text(
            text = slot.coerceIn(1, 2).toString(),
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1
        )
    }
}

@Composable
internal fun ComposerSimButton(slot: Int, onClick: () -> Unit) {
    val theme = LocalFlowTheme.current
    val badgeColor = if (theme.isMonochrome) {
        if (theme.isDark) Color.White else Color(0xFF0F172A)
    } else {
        theme.accent
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        SimIconBadge(
            slot = slot,
            containerColor = badgeColor,
            contentColor = theme.accentText
        )
    }
}

@Composable
fun SimSelectDialog(
    visible: Boolean,
    activeSim: Int,
    simCards: List<SimCardInfo>,
    onSelectSim: (slot: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible
    val overlayTransition = rememberTransition(transitionState)
    if (transitionState.isIdle && !transitionState.targetState) return

    val theme = LocalFlowTheme.current
    val haptic = LocalHapticFeedback.current
    val selectedSlot = activeSim.coerceIn(1, 2)

    val displayCards = remember(simCards) {
        when {
            simCards.size >= 2 -> simCards.take(2)
            simCards.size == 1 -> listOf(
                simCards[0],
                SimCardInfo(slotIndex = 1, carrierName = "SIM 2", phoneNumber = "", subId = 2)
            )
            else -> listOf(
                SimCardInfo(slotIndex = 0, carrierName = "SIM 1", phoneNumber = "", subId = 1),
                SimCardInfo(slotIndex = 1, carrierName = "SIM 2", phoneNumber = "", subId = 2)
            )
        }
    }

    BackHandler(enabled = transitionState.targetState) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(80f),
        contentAlignment = Alignment.BottomEnd
    ) {
        overlayTransition.OverlayScrim(Color.Black.copy(alpha = glassAwareScrimAlpha(0.28f)), onDismiss, menu = true)
        overlayTransition.OverlaySurface(
            enter = ModalMotion.menuEnter(TransformOrigin(0.85f, 1f)),
            exit = ModalMotion.menuExit(TransformOrigin(0.85f, 1f)),
            modifier = Modifier
                .imePadding()
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 72.dp)
        ) {
            val cardShape = RoundedCornerShape(20.dp)
            ThemedMaterial(
                variant = MaterialVariant.MODAL,
                shape = cardShape,
                modifier = Modifier
                    .widthIn(min = 236.dp, max = 286.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = cardShape,
                        ambientColor = Color.Black.copy(alpha = 0.18f),
                        spotColor = Color.Black.copy(alpha = 0.18f)
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier.padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    displayCards.forEach { sim ->
                        val slotNumber = (sim.slotIndex + 1).coerceIn(1, 2)
                        val isSelected = selectedSlot == slotNumber
                        val carrier = sim.carrierName.ifBlank { "SIM $slotNumber" }
                        val subtitle = sim.phoneNumber.ifBlank { "SIM $slotNumber" }

                        val rowBg = if (isSelected) {
                            if (theme.isDark) {
                                if (theme.isMonochrome) Color.White.copy(alpha = 0.10f)
                                else theme.accent.copy(alpha = 0.16f)
                            } else {
                                theme.accent.copy(alpha = 0.10f)
                            }
                        } else {
                            Color.Transparent
                        }

                        val badgeBg = if (isSelected) {
                            if (theme.isMonochrome) {
                                if (theme.isDark) Color.White else Color(0xFF0F172A)
                            } else {
                                theme.accent
                            }
                        } else {
                            if (theme.isDark) Color.White.copy(alpha = 0.14f)
                            else Color.Black.copy(alpha = 0.10f)
                        }

                        val badgeTextColor = if (isSelected) {
                            theme.accentText
                        } else {
                            theme.textSecondary
                        }

                        val titleColor = if (isSelected && !theme.isMonochrome) {
                            theme.accent
                        } else {
                            theme.textPrimary
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(rowBg)
                                .clickable {
                                    onSelectSim(slotNumber)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SimIconBadge(
                                slot = slotNumber,
                                containerColor = badgeBg,
                                contentColor = badgeTextColor,
                                modifier = Modifier.size(width = 24.dp, height = 28.dp)
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = carrier,
                                    color = titleColor,
                                    fontSize = scaledSp(15f),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitle,
                                    color = glassModalForeground(theme.textSecondary),
                                    fontSize = scaledSp(12.5f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = if (theme.isMonochrome) theme.textPrimary else theme.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 2. ActionConfirmDialog
// -----------------------------------------------------------------------------

enum class ConfirmIconType {
    TRASH,
    CLEAR,
    ALERT,
    DELETE,
    HIDE
}

private data class ConfirmDialogContent(
    val title: String,
    val description: String,
    val confirmLabel: String,
    val cancelLabel: String,
    val isDestructive: Boolean,
    val icon: ConfirmIconType,
    val isLoading: Boolean,
    val alternateLabel: String?,
    val alternateEnabled: Boolean,
    val stackActions: Boolean
)

@Composable
fun ActionConfirmDialog(
    visible: Boolean,
    title: String,
    description: String,
    confirmLabel: String = stringResource(R.string.confirm),
    cancelLabel: String = stringResource(R.string.cancel),
    isDestructive: Boolean = true,
    icon: ConfirmIconType = ConfirmIconType.TRASH,
    isLoading: Boolean = false,
    alternateLabel: String? = null,
    alternateEnabled: Boolean = true,
    stackActions: Boolean = false,
    confirmColor: Color? = null,
    onAlternate: () -> Unit = {},
    onConfirm: () -> Unit,
    onHidden: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val currentContent = ConfirmDialogContent(
        title, description, confirmLabel, cancelLabel, isDestructive, icon, isLoading, alternateLabel, alternateEnabled, stackActions
    )
    var lastVisibleContent by remember { mutableStateOf(currentContent) }
    if (visible) SideEffect { lastVisibleContent = currentContent }
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible
    val overlayTransition = rememberTransition(transitionState)
    val hidden = transitionState.isIdle && !transitionState.targetState
    if (onHidden != null) LaunchedEffect(hidden) { if (hidden) onHidden() }
    if (hidden) return
    val content = if (visible) currentContent else lastVisibleContent
    val canInteract = visible && !content.isLoading

    val theme = LocalFlowTheme.current
    val haptic = LocalHapticFeedback.current
    val isMono = theme.isMonochrome
    val monoIconColor = if (theme.isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)

    val iconVector = when (content.icon) {
        ConfirmIconType.CLEAR -> Icons.Outlined.AutoDelete
        ConfirmIconType.ALERT -> Icons.Outlined.WarningAmber
        ConfirmIconType.HIDE -> Icons.Outlined.VisibilityOff
        ConfirmIconType.TRASH, ConfirmIconType.DELETE -> Icons.Outlined.DeleteOutline
    }
    val iconColor = when {
        isMono -> monoIconColor
        content.icon == ConfirmIconType.HIDE -> theme.accent
        content.icon == ConfirmIconType.CLEAR -> Color(0xFFF59E0B)
        else -> Color(0xFFEF4444)
    }
    val badgeBg = when {
        isMono -> if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f)
        content.icon == ConfirmIconType.HIDE -> theme.accent.copy(alpha = 0.14f)
        content.icon == ConfirmIconType.CLEAR -> Color(0xFFF59E0B).copy(alpha = 0.14f)
        else -> Color(0xFFEF4444).copy(alpha = 0.14f)
    }

    BackHandler { if (canInteract) onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(80f),
        contentAlignment = Alignment.Center
    ) {
        overlayTransition.OverlayScrim(
            Color.Black.copy(alpha = glassAwareScrimAlpha(0.56f)),
            onDismiss,
            dismissEnabled = canInteract
        )
        overlayTransition.OverlaySurface(
            enter = ModalMotion.dialogEnter(),
            exit = ModalMotion.dialogExit(),
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            ThemedMaterial(
                variant = MaterialVariant.MODAL,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 348.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(badgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = iconVector,
                                contentDescription = null,
                                tint = iconColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = content.title,
                            color = glassModalForeground(theme.textPrimary),
                            fontSize = scaledSp(19f),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = content.description,
                        color = if (theme.isDark) Color.White.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.68f),
                        fontSize = scaledSp(14.5f),
                        lineHeight = scaledSp(22f)
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    val dismissButton: @Composable (Modifier) -> Unit = { actionModifier ->
                        TextButton(onClick = onDismiss, enabled = canInteract, modifier = actionModifier) {
                            Text(
                                text = content.cancelLabel,
                                color = glassModalForeground(theme.textPrimary),
                                fontSize = scaledSp(14f),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    val alternateButton: @Composable (Modifier) -> Unit = { actionModifier ->
                        content.alternateLabel?.let { label ->
                            TextButton(
                                onClick = onAlternate,
                                enabled = canInteract && content.alternateEnabled,
                                modifier = actionModifier
                            ) {
                                Text(
                                    text = label,
                                    color = if (content.alternateEnabled) theme.accent else theme.textMuted,
                                    fontSize = scaledSp(14f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    val confirmBg = confirmColor ?: when {
                        isMono && content.isDestructive -> if (theme.isDark) Color(0xFF27272A) else Color(0xFF3F3F46)
                        isMono -> theme.accent
                        content.isDestructive -> Color(0xFFEF4444)
                        else -> theme.accent
                    }
                    val confirmTextColor = if (isMono && !content.isDestructive) theme.accentText else Color.White
                    val confirmButton: @Composable (Modifier) -> Unit = { actionModifier ->
                        Box(
                            modifier = actionModifier
                                .heightIn(min = 40.dp)
                                .widthIn(min = 88.dp)
                                .clip(CircleShape)
                                .background(confirmBg)
                                .clickable(enabled = canInteract) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onConfirm()
                                }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (content.isLoading) {
                                CircularProgressIndicator(
                                    color = confirmTextColor,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Text(
                                    text = content.confirmLabel,
                                    color = confirmTextColor,
                                    fontSize = scaledSp(14f),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (content.stackActions) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            alternateButton(Modifier.fillMaxWidth())
                            confirmButton(Modifier.fillMaxWidth())
                            dismissButton(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            dismissButton(Modifier)
                            alternateButton(Modifier)
                            Spacer(modifier = Modifier.width(8.dp))
                            confirmButton(Modifier)
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 3. ContextMenuPopup & OverflowMenuPopup
// -----------------------------------------------------------------------------

@Composable
fun ContextMenuPopup(
    visible: Boolean,
    conversation: Conversation?,
    anchorRect: Rect? = null,
    onDismiss: () -> Unit,
    onTogglePin: (String) -> Unit,
    onSetRead: (String, Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onToggleArchive: ((String) -> Unit)? = null,
    onDelete: (String) -> Unit,
    onToast: ((String) -> Unit)? = null,
    isLocked: Boolean = false,
    onChangeChatLock: ((Conversation) -> Unit)? = null
) {
    var cachedConversation by remember { mutableStateOf(conversation) }
    var cachedLock by remember { mutableStateOf(isLocked) }
    if (visible && conversation != null) {
        cachedConversation = conversation
        cachedLock = isLocked
    }
    val activeConversation = conversation ?: cachedConversation ?: return

    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible && conversation != null
    val overlayTransition = rememberTransition(transitionState)
    if (transitionState.isIdle && !transitionState.targetState) return

    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current

    val analysis = remember(activeConversation) {
        RecipientUtils.resolveRecipientDetails(activeConversation)
    }

    val pane = LocalAdaptivePaneBounds.current
    val screenHeightPx = pane?.height?.toFloat() ?: with(density) { config.screenHeightDp.dp.toPx() }
    val screenWidthPx = pane?.width?.toFloat() ?: with(density) { config.screenWidthDp.dp.toPx() }
    val menuWidthPx = with(density) { 248.dp.toPx() }
    val marginPx = with(density) { 16.dp.toPx() }
    val overlapPx = with(density) { 14.dp.toPx() }
    val minYPx = with(density) { 48.dp.toPx() }
    val maxYPx = screenHeightPx - with(density) { 32.dp.toPx() }

    val xOffset = (screenWidthPx - menuWidthPx - marginPx).roundToInt().coerceAtLeast(16)

    BackHandler(enabled = transitionState.targetState) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(85f)
    ) {
        overlayTransition.OverlayMenu(onDismiss) {
            AnchoredMenuSurface(
                shape = RoundedCornerShape(24.dp),
                modifier = contextMenuPlacement(
                    anchor = pane.localAnchor(anchorRect)?.takeIf { it.height > 0f },
                    x = xOffset,
                    top = minYPx,
                    bottom = maxYPx,
                    overlap = overlapPx,
                    fallbackTop = screenHeightPx * 0.35f
                )
                    .width(248.dp)
                    .heightIn(max = with(density) { (maxYPx - minYPx).coerceAtLeast(1f).toDp() })
            ) {
                Column(
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = analysis.displayName,
                            color = glassModalForeground(theme.textPrimary),
                            fontSize = scaledSp(15f),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!analysis.secondaryText.isNullOrBlank() && analysis.secondaryText != analysis.displayName) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = analysis.secondaryText,
                                color = glassModalForeground(theme.textSecondary),
                                fontSize = scaledSp(12f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }


                    if (analysis.isDialable) {
                        PopupMenuItem(
                            icon = Icons.Outlined.Call,
                            iconColor = glassModalForeground(theme.accent),
                            hugeIcon = R.drawable.hi_call02,
                            label = "Call contact",
                            labelColor = glassModalForeground(theme.textPrimary),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDismiss()
                                RecipientUtils.openDialer(context, analysis, onToast)
                            }
                        )
                    }

                    if (analysis.isWhatsAppEligible) {
                        PopupMenuItem(
                            icon = Icons.Outlined.ChatBubbleOutline,
                            iconColor = glassModalForeground(theme.accent),
                            hugeIcon = R.drawable.hi_whatsapp,
                            label = "Open in WhatsApp",
                            labelColor = glassModalForeground(theme.textPrimary),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDismiss()
                                RecipientUtils.openWhatsApp(context, analysis, onToast)
                            }
                        )
                    }

                    if (onChangeChatLock != null) {
                        PopupMenuItem(
                            icon = Icons.Outlined.Lock,
                            iconColor = glassModalForeground(theme.accent),
                            label = if (cachedLock) "Remove chat lock" else "Lock conversation",
                            labelColor = glassModalForeground(theme.textPrimary),
                            onClick = {
                                onDismiss()
                                onChangeChatLock(activeConversation)
                            }
                        )
                    }
                    PopupMenuItem(
                        icon = Icons.Outlined.PushPin,
                        iconColor = glassModalForeground(theme.accent),
                        hugeIcon = if (activeConversation.isPinned) R.drawable.hi_pin_off else R.drawable.hi_pin,
                        label = if (activeConversation.isPinned) "Unpin message" else "Pin to top",
                        labelColor = glassModalForeground(theme.textPrimary),
                        onClick = {
                            onTogglePin(activeConversation.id)
                            onDismiss()
                        }
                    )

                    PopupMenuItem(
                        icon = Icons.Outlined.DoneAll,
                        iconColor = glassModalForeground(theme.accent),
                        hugeIcon = if (activeConversation.unreadCount > 0) R.drawable.hi_tick_double01 else R.drawable.hi_message_notification01,
                        label = if (activeConversation.unreadCount > 0) "Mark as read" else "Mark as unread",
                        labelColor = glassModalForeground(theme.textPrimary),
                        onClick = {
                            onSetRead(activeConversation.id, activeConversation.unreadCount > 0)
                            onDismiss()
                        }
                    )

                    PopupMenuItem(
                        icon = Icons.Filled.Check,
                        iconColor = glassModalForeground(theme.accent),
                        hugeIcon = R.drawable.hi_checkmark_square02,
                        label = "Select",
                        labelColor = glassModalForeground(theme.textPrimary),
                        onClick = {
                            onSelect(activeConversation.id)
                            onDismiss()
                        }
                    )

                    if (onToggleArchive != null) {
                        PopupMenuItem(
                            icon = if (activeConversation.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                            iconColor = glassModalForeground(theme.accent),
                            hugeIcon = if (activeConversation.isArchived) R.drawable.hi_archive_restore else R.drawable.hi_archive01,
                            label = if (activeConversation.isArchived) stringResource(R.string.unarchive) else stringResource(R.string.archive),
                            labelColor = glassModalForeground(theme.textPrimary),
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleArchive(activeConversation.id)
                                onDismiss()
                            }
                        )
                    }

                    PopupMenuItem(
                        icon = Icons.Outlined.DeleteOutline,
                        iconColor = theme.dangerColor,
                        hugeIcon = R.drawable.hi_delete02,
                        label = "Delete conversation",
                        labelColor = theme.dangerColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDelete(activeConversation.id)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun OverflowMenuPopup(
    visible: Boolean,
    anchorRect: Rect? = null,
    onDismiss: () -> Unit,
    onSelectNotes: () -> Unit,
    onSelectScheduled: () -> Unit,
    onSelectArchived: () -> Unit = {},
    onSelectTrash: () -> Unit = {},
    onSelectSettings: () -> Unit,
    onSelectDateFilter: () -> Unit
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible
    val overlayTransition = rememberTransition(transitionState)
    if (transitionState.isIdle && !transitionState.targetState) return

    val theme = LocalFlowTheme.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current

    val pane = LocalAdaptivePaneBounds.current
    val anchor = pane.localAnchor(anchorRect)
    val screenWidthPx = pane?.width?.toFloat() ?: with(density) { config.screenWidthDp.dp.toPx() }
    val menuWidth = density.retainLayoutSize(206.dp)
    val menuWidthPx = with(density) { menuWidth.toPx() }
    val topPx = if (anchor != null && anchor.top > 0f) {
        (anchor.top + with(density) { 8.dp.toPx() }).roundToInt().coerceAtLeast(
            with(density) { 40.dp.toPx() }.roundToInt()
        )
    } else {
        with(density) { 64.dp.toPx() }.roundToInt()
    }
    val xPx = if (anchor != null && anchor.width > 0f) {
        (anchor.right - menuWidthPx).roundToInt().coerceIn(16, (screenWidthPx - menuWidthPx - 16).roundToInt().coerceAtLeast(16))
    } else {
        (screenWidthPx - menuWidthPx - with(density) { 16.dp.toPx() }).roundToInt()
    }

    BackHandler(enabled = transitionState.targetState) { onDismiss() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(85f)
    ) {
        overlayTransition.OverlayMenu(
            onDismiss = onDismiss,
            modifier = Modifier.offset { IntOffset(xPx, topPx) }
        ) {
            AnchoredMenuSurface(
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.width(menuWidth),
                useSoftwareWallpaperBackdrop = theme.isWallpaperActive && android.os.Build.VERSION.SDK_INT == 30
            ) {
                val iconTint = glassModalForeground(theme.accent)
                val labelColor = glassModalForeground(if (theme.isDark) Color.White else Color(0xFF0F172A))

                Column(
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    OverflowRow(
                        icon = Icons.Outlined.CalendarToday,
                        iconTint = iconTint,
                        hugeIcon = R.drawable.hi_calendar_search,
                        label = stringResource(R.string.date_filter),
                        labelColor = labelColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                            onSelectDateFilter()
                        }
                    )
                    OverflowRow(
                        icon = Icons.Outlined.Description,
                        iconTint = iconTint,
                        hugeIcon = R.drawable.hi_note01,
                        label = stringResource(R.string.notes_reminders),
                        labelColor = labelColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                            onSelectNotes()
                        }
                    )
                    OverflowRow(
                        icon = Icons.Outlined.Schedule,
                        iconTint = iconTint,
                        hugeIcon = R.drawable.hi_calendar_clock,
                        label = stringResource(R.string.menu_scheduled),
                        labelColor = labelColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                            onSelectScheduled()
                        }
                    )
                    OverflowRow(
                        icon = Icons.Outlined.Archive,
                        iconTint = iconTint,
                        hugeIcon = R.drawable.hi_archive01,
                        label = stringResource(R.string.archived),
                        labelColor = labelColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                            onSelectArchived()
                        }
                    )
                    OverflowRow(
                        icon = Icons.Outlined.DeleteOutline,
                        iconTint = iconTint,
                        hugeIcon = R.drawable.hi_delete02,
                        label = stringResource(R.string.trash),
                        labelColor = labelColor,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                            onSelectTrash()
                        }
                    )
                    OverflowRow(
                        icon = Icons.Outlined.Settings,
                        iconTint = iconTint,
                        hugeIcon = R.drawable.hi_settings01,
                        label = stringResource(R.string.settings),
                        labelColor = labelColor,
                        onClick = {
                            onDismiss()
                            onSelectSettings()
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun PopupMenuItem(
    icon: ImageVector,
    iconColor: Color,
    label: String,
    labelColor: Color,
    hugeIcon: Int = 0,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(18.dp),
            hugeIcon = hugeIcon
        )
        Column {
            Text(
                text = label,
                color = labelColor,
                fontSize = scaledSp(14f),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(subtitle, color = glassModalForeground(LocalFlowTheme.current.textSecondary), fontSize = scaledSp(12f))
            }
        }
    }
}

@Composable
private fun OverflowRow(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    labelColor: Color,
    hugeIcon: Int = 0,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
                hugeIcon = hugeIcon
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = labelColor,
            fontSize = scaledSp(14.5f),
            fontWeight = FontWeight.Medium,
            softWrap = true
        )
    }
}

// -----------------------------------------------------------------------------
// 4. ToastHost
// -----------------------------------------------------------------------------

enum class ToastType {
    SUCCESS,
    INFO,
    WARNING,
    ERROR,
    DELETE,
    CLOCK,
    NOTE,
    COPY,
    SEND
}

data class ToastMessage(
    val id: Long,
    val message: String,
    val type: ToastType = ToastType.INFO,
    val durationMs: Long = 2200L
)

@Stable
class ToastState {
    var currentToast by mutableStateOf<ToastMessage?>(null)
        private set

    fun show(
        message: String,
        type: ToastType = ToastType.INFO,
        durationMs: Long = 2200L
    ) {
        currentToast = ToastMessage(
            id = System.nanoTime(),
            message = message,
            type = type,
            durationMs = durationMs
        )
    }

    fun hide() {
        currentToast = null
    }
}

@Composable
fun rememberToastState(): ToastState = remember { ToastState() }

@Composable
fun ToastHost(
    toastState: ToastState,
    modifier: Modifier = Modifier
) {
    val activeToast = toastState.currentToast
    var renderedToast by remember { mutableStateOf(activeToast) }
    SideEffect { if (activeToast != null) renderedToast = activeToast }

    LaunchedEffect(activeToast?.id) {
        if (activeToast != null) {
            delay(activeToast.durationMs)
            if (toastState.currentToast?.id == activeToast.id) {
                toastState.hide()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(95f)
            .navigationBarsPadding()
            .padding(bottom = 36.dp, start = 24.dp, end = 24.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = activeToast != null,
            enter = ModalMotion.sheetEnter(fullTravel = false),
            exit = ModalMotion.sheetExit(fullTravel = false)
        ) {
            (activeToast ?: renderedToast)?.let { toast ->
                val theme = LocalFlowTheme.current
                val (icon, iconColor) = when (toast.type) {
                    ToastType.NOTE -> Icons.Outlined.Description to theme.textPrimary
                    ToastType.CLOCK -> Icons.Outlined.Schedule to theme.textPrimary
                    ToastType.DELETE -> Icons.Outlined.DeleteOutline to theme.dangerColor
                    ToastType.COPY -> Icons.Outlined.ContentCopy to theme.textPrimary
                    ToastType.SEND -> Icons.AutoMirrored.Outlined.Send to theme.textPrimary
                    ToastType.ERROR, ToastType.WARNING -> Icons.Outlined.WarningAmber to theme.dangerColor
                    ToastType.INFO -> Icons.Outlined.Info to theme.textPrimary
                    ToastType.SUCCESS -> Icons.Filled.Check to Color(0xFF22C55E)
                }

                ThemedMaterial(
                    variant = MaterialVariant.SURFACE,
                    shape = CircleShape,
                    modifier = Modifier.clip(CircleShape)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = toast.message,
                            color = theme.textPrimary,
                            fontSize = scaledSp(14f),
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// 5. ConversationSkeleton
// -----------------------------------------------------------------------------

private val SKELETON_TITLE_WIDTHS = listOf(120.dp, 150.dp, 105.dp, 135.dp, 115.dp, 140.dp, 125.dp, 110.dp)
private val SKELETON_SNIPPET_WIDTHS = listOf(230.dp, 190.dp, 250.dp, 210.dp, 180.dp, 240.dp, 200.dp, 220.dp)

@Composable
fun ConversationSkeleton(
    index: Int = 0,
    modifier: Modifier = Modifier,
    pulseAlpha: State<Float>? = null
) {
    val theme = LocalFlowTheme.current
    val placeholderBg = if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.07f)
    val titleWidth = SKELETON_TITLE_WIDTHS[index % SKELETON_TITLE_WIDTHS.size]
    val snippetWidth = SKELETON_SNIPPET_WIDTHS[index % SKELETON_SNIPPET_WIDTHS.size]

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) theme.bg else Color.Transparent)
            .graphicsLayer { alpha = pulseAlpha?.value ?: 0.65f }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(placeholderBg)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(titleWidth)
                        .height(13.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(placeholderBg)
                )
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(placeholderBg)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .width(snippetWidth)
                    .height(11.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(placeholderBg)
            )
        }
    }
}

// -----------------------------------------------------------------------------
// 6. SettingsRow, SettingsHeader & StyledSwitch
// -----------------------------------------------------------------------------

enum class SettingsRowType {
    LINK,
    TOGGLE,
    VALUE
}

@Composable
fun SettingsRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconColor: Color? = null,
    type: SettingsRowType = SettingsRowType.LINK,
    value: String? = null,
    isEnabled: Boolean = false,
    onToggle: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    isDestructive: Boolean = false,
    badge: String? = null,
    badgeColor: Color? = null,
    showDivider: Boolean = true,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    hugeIcon: Int = 0,
    feedbackAction: HapticAction? = HapticAction.OPEN_SUBMENU,
    toggleFeedback: Boolean = true,
    enabled: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    activeCategory: Boolean = false,
    radioSelected: Boolean? = null
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val toggle: (Boolean) -> Unit = { checked ->
        if (toggleFeedback) feedback?.feedback(if (checked) HapticAction.TOGGLE_ON else HapticAction.TOGGLE_OFF)
        onToggle?.invoke(checked)
    }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isInteractive = enabled && type != SettingsRowType.TOGGLE && onClick != null

    val scale by animateFloatAsState(
        targetValue = if (isInteractive && isPressed) motion.pressScale(MotionScales.ROW_PRESS) else 1f,
        animationSpec = motion.spatial(MotionSprings.interactive()),
        label = "settingsRowScale"
    )

    val isDarkStyled = theme.style != SurfaceStyle.SOLID && theme.style != SurfaceStyle.RETRO && theme.isDark
    val dividerColor = when {
        isDarkStyled -> Color.White.copy(alpha = 0.08f)
        theme.style != SurfaceStyle.SOLID && theme.style != SurfaceStyle.RETRO -> Color.Black.copy(alpha = 0.06f)
        else -> theme.border
    }
    val titleColor = when {
        isDestructive -> theme.dangerColor
        isDarkStyled -> Color.White
        else -> theme.textPrimary
    }
    val subtitleColor = if (isDarkStyled) Color.White.copy(alpha = 0.65f) else theme.textSecondary
    val chevronColor = if (isDarkStyled) Color.White.copy(alpha = 0.35f) else theme.textMuted

    val effectiveIconColor = if (theme.isMonochrome) {
        if (theme.isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
    } else {
        iconColor ?: theme.accent
    }
    val effectiveBadgeBg = if (theme.isMonochrome) {
        if (theme.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    } else {
        (badgeColor ?: Color(0xFF10B981)).copy(alpha = 0.15f)
    }
    val effectiveBadgeText = if (theme.isMonochrome) {
        if (theme.isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
    } else {
        badgeColor ?: Color(0xFF10B981)
    }
    val activate: () -> Unit = {
        if (type == SettingsRowType.TOGGLE) {
            toggle(!isEnabled)
        } else if (onClick != null) {
            feedbackAction?.let { feedback?.feedback(it) }
            onClick()
        }
    }
    val rowInteraction = if (radioSelected == null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled && (if (type == SettingsRowType.TOGGLE) onToggle != null else onClick != null),
            onClick = activate
        )
    } else {
        Modifier.selectable(
            selected = radioSelected,
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled && onClick != null,
            role = Role.RadioButton,
            onClick = activate
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.55f
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (activeCategory) Modifier.background(theme.accent.copy(alpha = 0.10f)) else Modifier)
                .then(rowInteraction)
                .padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null) {
                Box(Modifier.padding(end = 16.dp)) { leadingContent() }
            } else if (icon != null || hugeIcon != 0) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = effectiveIconColor,
                    modifier = Modifier
                        .padding(end = 16.dp)
                        .size(22.dp),
                    hugeIcon = hugeIcon
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = scaledSp(15f),
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                )
                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        color = subtitleColor,
                        fontSize = scaledSp(13f),
                        lineHeight = scaledSp(18f)
                    )
                }
            }

            if (!badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(effectiveBadgeBg)
                        .padding(horizontal = 10.dp, vertical = 3.5.dp)
                ) {
                    Text(
                        text = badge,
                        color = effectiveBadgeText,
                        fontSize = scaledSp(12f),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (trailingContent != null) {
                trailingContent()
            } else when (type) {
                SettingsRowType.TOGGLE -> {
                    Spacer(Modifier.width(8.dp))
                    StyledSwitch(
                        checked = isEnabled,
                        enabled = enabled,
                        feedbackEnabled = false,
                        onCheckedChange = toggle
                    )
                }
                SettingsRowType.VALUE -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = value.orEmpty(),
                            color = subtitleColor,
                            fontSize = scaledSp(13f),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 140.dp)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = chevronColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                SettingsRowType.LINK -> {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = chevronColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                color = dividerColor,
                thickness = 0.5.dp
            )
        }
    }
}

internal val SettingsHeaderContentHeight = 56.dp

@Composable
internal fun settingsHeaderRowHeight(titleMaxLines: Int, useChatDimensions: Boolean): Dp {
    val minHeight = if (useChatDimensions) ChatHeaderRowHeight else SettingsHeaderContentHeight
    if (titleMaxLines == 1) return minHeight
    val lineHeight = scaledSp(24f)
    return with(LocalDensity.current) {
        maxOf(minHeight, (lineHeight * titleMaxLines.toFloat()).toDp() + 8.dp)
    }
}

@Composable
fun SettingsHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    rightAction: (@Composable RowScope.() -> Unit)? = null,
    drawBackground: Boolean = true,
    useChatDimensions: Boolean = false,
    titleMaxLines: Int = 1,
    titleSize: Float = 20f,
    chatBottomPadding: Dp = ChatHeaderBottomPadding
) {
    val theme = LocalFlowTheme.current
    val interactionFeedback = LocalInteractionFeedback.current
    val contentColor = if (!useChatDimensions && theme.style != SurfaceStyle.SOLID && theme.style != SurfaceStyle.RETRO && theme.isDark) {
        Color.White
    } else {
        theme.textPrimary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (drawBackground && (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO)) {
                    theme.opaqueHeaderBackground
                } else {
                    Color.Transparent
                }
            )
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .then(
                if (useChatDimensions) {
                    Modifier.padding(top = ChatHeaderTopPadding, bottom = chatBottomPadding)
                } else Modifier
            )
            .height(settingsHeaderRowHeight(titleMaxLines, useChatDimensions))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                interactionFeedback?.feedback(HapticAction.BACK_NAVIGATION)
                onBack()
            }
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                contentDescription = stringResource(R.string.back),
                tint = contentColor
            )
        }

        Text(
            text = title,
            color = contentColor,
            fontSize = scaledSp(titleSize),
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
            maxLines = titleMaxLines,
            lineHeight = if (titleMaxLines > 1) scaledSp(24f) else TextUnit.Unspecified,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
        )

        if (rightAction != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = rightAction
            )
        } else {
            Spacer(modifier = Modifier.width(38.dp))
        }
    }
}

@Composable
fun StyledSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    feedbackEnabled: Boolean = true
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val interactionFeedback = LocalInteractionFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val offTrackColor = if (theme.isMonochrome) {
        if (theme.isDark) Color(0xFF27272A) else Color(0xFFE4E4E7)
    } else {
        if (theme.isDark) Color(0xFF39393D) else Color(0xFFE9E9EA)
    }
    val onTrackColor = if (theme.isMonochrome) {
        if (theme.isDark) Color.White else Color(0xFF0B0B0C)
    } else {
        theme.accent
    }
    val offThumbColor = if (theme.isMonochrome) {
        if (theme.isDark) Color(0xFFA1A1AA) else Color.White
    } else {
        Color.White
    }
    val onThumbColor = when {
        theme.isMonochrome -> if (theme.isDark) Color(0xFF0B0B0C) else Color.White
        theme.isRetro || theme.isMaterialYou -> theme.accentText
        else -> Color.White
    }

    val trackColor by animateColorAsState(
        targetValue = if (checked) onTrackColor else offTrackColor,
        animationSpec = motion.fastEffects(),
        label = "switchTrack"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) onThumbColor else offThumbColor,
        animationSpec = motion.fastEffects(),
        label = "switchThumbColor"
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (enabled && isPressed) motion.pressScale(MotionScales.CARD_PRESS) else 1f,
        animationSpec = motion.spatial(if (isPressed) motion.fastEffects() else MotionSprings.interactive()),
        label = "switchThumbScale"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = motion.spatial(MotionSprings.switchToggle()),
        label = "switchThumbOffset"
    )
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f

    Box(
        modifier = modifier
            .size(width = 51.dp, height = 31.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(16.dp))
            .drawBehind { drawRect(trackColor) }
            .toggleable(
                value = checked,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) { newValue ->
                if (feedbackEnabled) interactionFeedback?.feedback(
                    if (newValue) HapticAction.TOGGLE_ON else HapticAction.TOGGLE_OFF
                )
                onCheckedChange(newValue)
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(27.dp)
                .graphicsLayer {
                    translationX = thumbOffset.toPx() * direction
                    scaleX = thumbScale
                    scaleY = thumbScale
                }
                .shadow(2.dp, RoundedCornerShape(13.5.dp), clip = false)
                .clip(RoundedCornerShape(13.5.dp))
                .drawBehind { drawRect(thumbColor) }
        )
    }
}
