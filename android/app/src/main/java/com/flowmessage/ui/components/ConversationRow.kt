package com.flowmessage.ui.components

import android.content.res.Resources
import androidx.compose.ui.platform.LocalResources

import androidx.compose.ui.res.stringResource

import androidx.compose.material.icons.outlined.Lock

import com.flowmessage.ui.theme.contentExit
import com.flowmessage.ui.theme.contentEnter
import com.flowmessage.ui.theme.revealExit
import com.flowmessage.ui.theme.revealEnter
import com.flowmessage.ui.theme.LocalMotionConfig
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Videocam
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import com.flowmessage.R
import com.flowmessage.data.model.HapticAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.flowmessage.data.model.ContactAvatarStyle
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.data.model.SwipeAction as FlowSwipeAction
import com.flowmessage.ui.avatar.OfflineAvatarCache
import com.flowmessage.ui.theme.LocalAssignContactPhotos
import com.flowmessage.ui.theme.LocalContactAvatarStyle
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.accentForeground
import com.flowmessage.ui.theme.MotionScales
import com.flowmessage.ui.theme.MotionSprings
import com.flowmessage.ui.theme.parseColorHex
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.DateFormatter
import me.saket.swipe.SwipeAction
import me.saket.swipe.SwipeableActionsBox
import me.saket.swipe.rememberSwipeableActionsState
import kotlin.math.abs

private data class MutedAvatarPalette(
    val softBg: Color,
    val softTint: Color,
    val primary: Color,
    val secondary: Color
)

private val MUTED_AVATAR_PALETTES = listOf(
    MutedAvatarPalette(Color(0xFF9EBDB5), Color(0xFFDDEAE6), Color(0xFF4F7A70), Color(0xFF7CA59B)),
    MutedAvatarPalette(Color(0xFFA9A2CF), Color(0xFFE4E1F2), Color(0xFF665D99), Color(0xFF8B84B8)),
    MutedAvatarPalette(Color(0xFFD0A085), Color(0xFFF2E2D8), Color(0xFFA3644B), Color(0xFFC4866B)),
    MutedAvatarPalette(Color(0xFF96B5CD), Color(0xFFDCE8F2), Color(0xFF4C7291), Color(0xFF759AB7)),
    MutedAvatarPalette(Color(0xFFC4A2B5), Color(0xFFEEE0E8), Color(0xFF8C5B76), Color(0xFFAE809A)),
    MutedAvatarPalette(Color(0xFFAAB895), Color(0xFFE4EBD9), Color(0xFF64784D), Color(0xFF8A9E71))
)

private val MONO_MUTED_PALETTE = MutedAvatarPalette(
    softBg = Color(0xFFD4D4D8),
    softTint = Color(0xFFE4E4E7),
    primary = Color(0xFF52525B),
    secondary = Color(0xFF71717A)
)

private fun resolveMutedAvatarPalette(seedHash: Int, isMonochrome: Boolean): MutedAvatarPalette {
    return if (isMonochrome) MONO_MUTED_PALETTE
    else MUTED_AVATAR_PALETTES[seedHash % MUTED_AVATAR_PALETTES.size]
}

internal fun abstractAvatarColor(key: String): Color {
    val seedHash = abs(key.hashCode().toLong()).rem(Int.MAX_VALUE).toInt()
    return resolveMutedAvatarPalette(seedHash, false).primary
}

private val AVATAR_PALETTE = listOf(
    Color(0xFF2563EB),
    Color(0xFF7C3AED),
    Color(0xFFDB2777),
    Color(0xFF059669),
    Color(0xFFD97706),
    Color(0xFF0891B2),
    Color(0xFF4F46E5),
    Color(0xFFE11D48),
    Color(0xFF0D9488)
)

private val MONO_AVATAR_DARK = listOf(
    Color(0xFF27272A),
    Color(0xFF3F3F46),
    Color(0xFF52525B),
    Color(0xFF18181B),
    Color(0xFF333338)
)

private val MONO_AVATAR_LIGHT = listOf(
    Color(0xFFE4E4E7),
    Color(0xFFD4D4D8),
    Color(0xFFE5E5E5),
    Color(0xFFD1D5DB),
    Color(0xFFE2E8F0)
)

private val INITIAL_LETTER_REGEX = Regex("""\p{L}\p{M}*""")
private val NAME_SEPARATOR_REGEX = Regex("""[\s\p{Z}]+""")

fun getAvatarColor(key: String?, isMonochrome: Boolean = false, isDark: Boolean = false): Color {
    val palette = if (isMonochrome) {
        if (isDark) MONO_AVATAR_DARK else MONO_AVATAR_LIGHT
    } else {
        AVATAR_PALETTE
    }
    if (key.isNullOrEmpty()) return palette[0]
    var hash = 0
    for (ch in key) {
        hash = ch.code + ((hash shl 5) - hash)
    }
    val index = abs(hash) % palette.size
    return palette[index]
}

internal fun getContactInitials(name: String?): String? {
    val cleanName = name?.trim().orEmpty()
    if (cleanName.equals("unknown", ignoreCase = true)) return null
    val wordInitials = cleanName.split(NAME_SEPARATOR_REGEX).mapNotNull(INITIAL_LETTER_REGEX::find)
    val first = wordInitials.firstOrNull() ?: return null
    val initials = if (wordInitials.size == 1) {
        first.value + first.next()?.value.orEmpty()
    } else {
        first.value + wordInitials.last().value
    }
    return initials.uppercase(java.util.Locale.getDefault())
}

@Composable
fun ContactAvatar(
    name: String?,
    address: String? = null,
    photoUri: String? = null,
    avatarBg: String? = null,
    size: Dp = 44.dp,
    hasOtp: Boolean = false,
    isSmartMessaging: Boolean = false,
    styleOverride: ContactAvatarStyle? = null,
    modifier: Modifier = Modifier
) {
    val theme = LocalFlowTheme.current
    val avatarStyle = styleOverride ?: LocalContactAvatarStyle.current
    val assignGenerated = styleOverride != null || LocalAssignContactPhotos.current
    val context = LocalContext.current
    var imageFailed by remember(photoUri) { mutableStateOf(false) }

    val seedKey = remember(name, address) { (name?.takeIf { it.isNotBlank() } ?: address).orEmpty() }
    val seedHash = remember(seedKey) { abs(seedKey.hashCode()) }
    val initials = remember(name) { getContactInitials(name) }

    val shouldUseGenerated = avatarStyle.isGeneratedIllustrationStyle &&
        assignGenerated &&
        (photoUri.isNullOrBlank() || imageFailed) &&
        !(hasOtp && isSmartMessaging)

    val initialGenerated = remember(shouldUseGenerated, address, name, avatarStyle, theme.isMonochrome) {
        if (!shouldUseGenerated) null
        else {
            OfflineAvatarCache.getCachedAvatar(address, name, avatarStyle, theme.isMonochrome)
        }
    }
    val photoRequest = remember(context, photoUri) {
        photoUri?.let { ImageRequest.Builder(context).data(it).crossfade(true).build() }
    }
    val generatedBitmap by produceState(
        initialValue = initialGenerated,
        shouldUseGenerated,
        address,
        name,
        avatarStyle,
        theme.isMonochrome
    ) {
        value = if (shouldUseGenerated) {
            OfflineAvatarCache.getOrGenerate(
                context = context,
                address = address,
                name = name,
                style = avatarStyle,
                isMonochrome = theme.isMonochrome
            )
        } else {
            null
        }
    }
    val bgColor = remember(avatarBg, name, address, theme.isMonochrome, theme.isDark) {
        when {
            theme.isMonochrome -> getAvatarColor(name ?: address, isMonochrome = true, isDark = theme.isDark)
            !avatarBg.isNullOrBlank() -> parseColorHex(avatarBg, getAvatarColor(name ?: address))
            else -> getAvatarColor(name ?: address, isMonochrome = false, isDark = theme.isDark)
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            !photoUri.isNullOrBlank() && !imageFailed -> {
                Box(
                    modifier = Modifier
                        .size(size)
                        .background(theme.hoverBg)
                ) {
                    AsyncImage(
                        model = photoRequest,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        onError = { imageFailed = true },
                        modifier = Modifier.size(size)
                    )
                }
            }

            hasOtp && isSmartMessaging -> {
                val otpBg = if (theme.isMonochrome) {
                    if (theme.isDark) Color(0xFF27272A) else Color(0xFFE4E4E7)
                } else {
                    if (theme.isDark) Color(0xFF064E3B) else Color(0xFFD1FAE5)
                }
                val otpTint = if (theme.isMonochrome) {
                    if (theme.isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
                } else {
                    if (theme.isDark) Color(0xFF34D399) else Color(0xFF059669)
                }
                Box(
                    modifier = Modifier
                        .size(size)
                        .background(otpBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = stringResource(R.string.home_otp_verification),
                        tint = otpTint,
                        modifier = Modifier.size(size * 0.46f)
                    )
                }
            }

            avatarStyle == ContactAvatarStyle.ABSTRACT -> {
                val palette = remember(seedHash, theme.isMonochrome) {
                    resolveMutedAvatarPalette(seedHash, theme.isMonochrome)
                }
                Canvas(modifier = Modifier.size(size)) {
                    val w = this.size.width
                    val h = this.size.height
                    drawRect(color = palette.softBg)
                    // Large organic lower wave/arc
                    drawCircle(
                        color = palette.primary.copy(alpha = 0.85f),
                        radius = w * 0.48f,
                        center = Offset(w * (0.34f + (seedHash % 3) * 0.14f), h * 0.88f)
                    )
                    // Secondary overlapping geometric circle
                    drawCircle(
                        color = palette.secondary.copy(alpha = 0.52f),
                        radius = w * 0.28f,
                        center = Offset(w * (0.72f - (seedHash % 2) * 0.40f), h * 0.30f)
                    )
                    // Subtle highlight dot
                    drawCircle(
                        color = Color.White.copy(alpha = 0.42f),
                        radius = w * 0.13f,
                        center = Offset(w * 0.72f, h * 0.26f)
                    )
                }
            }

            avatarStyle == ContactAvatarStyle.ILLUSTRATED -> {
                val palette = remember(seedHash, theme.isMonochrome) {
                    resolveMutedAvatarPalette(seedHash, theme.isMonochrome)
                }
                val skinTones = remember(theme.isMonochrome) {
                    if (theme.isMonochrome) {
                        listOf(Color(0xFFD4D4D8), Color(0xFFA1A1AA), Color(0xFFE4E4E7))
                    } else {
                        listOf(Color(0xFFE0B490), Color(0xFFF0CFA9), Color(0xFFB5805B), Color(0xFFD5A179))
                    }
                }
                val hairColors = remember(theme.isMonochrome) {
                    if (theme.isMonochrome) {
                        listOf(Color(0xFF27272A), Color(0xFF3F3F46))
                    } else {
                        listOf(Color(0xFF27272A), Color(0xFF3B2F2F), Color(0xFF4A3728), Color(0xFF1E293B))
                    }
                }
                val skin = skinTones[seedHash % skinTones.size]
                val hair = hairColors[(seedHash / 3) % hairColors.size]
                val hairVariant = (seedHash / 5) % 3

                Canvas(modifier = Modifier.size(size)) {
                    val w = this.size.width
                    val h = this.size.height
                    drawRect(color = palette.softTint)
                    // Shoulders / shirt
                    drawCircle(
                        color = palette.primary,
                        radius = w * 0.36f,
                        center = Offset(w * 0.50f, h * 0.96f)
                    )
                    // Back hair for variant 1
                    if (hairVariant == 1) {
                        drawCircle(
                            color = hair,
                            radius = w * 0.25f,
                            center = Offset(w * 0.50f, h * 0.45f)
                        )
                    }
                    // Face
                    drawCircle(
                        color = skin,
                        radius = w * 0.21f,
                        center = Offset(w * 0.50f, h * 0.48f)
                    )
                    // Hair crown
                    val hairArc = Path().apply {
                        addArc(
                            oval = Rect(
                                left = w * 0.28f,
                                top = h * 0.24f,
                                right = w * 0.72f,
                                bottom = h * 0.64f
                            ),
                            startAngleDegrees = 185f,
                            sweepAngleDegrees = 170f
                        )
                        if (hairVariant == 0) {
                            lineTo(w * 0.52f, h * 0.38f)
                        }
                        close()
                    }
                    drawPath(hairArc, color = hair)
                    // Eyes
                    val eyeColor = Color(0xFF1E293B)
                    drawCircle(color = eyeColor, radius = w * 0.024f, center = Offset(w * 0.42f, h * 0.49f))
                    drawCircle(color = eyeColor, radius = w * 0.024f, center = Offset(w * 0.58f, h * 0.49f))
                    // Smile
                    drawArc(
                        color = eyeColor,
                        startAngle = 20f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(w * 0.43f, h * 0.52f),
                        size = Size(w * 0.14f, h * 0.08f),
                        style = Stroke(width = w * 0.026f, cap = StrokeCap.Round)
                    )
                }
            }

            avatarStyle == ContactAvatarStyle.MINIMAL -> {
                val palette = remember(seedHash, theme.isMonochrome) {
                    resolveMutedAvatarPalette(seedHash, theme.isMonochrome)
                }
                Canvas(modifier = Modifier.size(size)) {
                    val w = this.size.width
                    val h = this.size.height
                    drawRect(color = palette.softTint)
                    // Head
                    drawCircle(
                        color = palette.primary.copy(alpha = 0.85f),
                        radius = w * 0.17f,
                        center = Offset(w * 0.50f, h * 0.38f)
                    )
                    // Shoulders
                    drawCircle(
                        color = palette.primary.copy(alpha = 0.85f),
                        radius = w * 0.33f,
                        center = Offset(w * 0.50f, h * 0.92f)
                    )
                }
            }

            avatarStyle.isGeneratedIllustrationStyle && generatedBitmap != null -> {
                Image(
                    bitmap = generatedBitmap!!,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(size)
                )
            }

            !initials.isNullOrBlank() -> {
                val textSizeSp = (size.value * if (initials.length > 1) 0.38f else 0.44f).sp
                Box(
                    modifier = Modifier
                        .size(size)
                        .background(bgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        color = if (theme.isMonochrome) {
                            if (theme.isDark) Color.White else Color(0xFF18181B)
                        } else {
                            Color.White
                        },
                        fontSize = textSizeSp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }
            }

            else -> {
                val defaultBg = if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
                val iconTint = if (theme.isMonochrome) {
                    if (theme.isDark) Color(0xFFA1A1AA) else Color(0xFF71717A)
                } else {
                    if (theme.isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
                }
                Box(
                    modifier = Modifier
                        .size(size)
                        .background(defaultBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(size * 0.46f)
                    )
                }
            }
        }
    }
}

internal val ConversationRowHorizontalInset = 24.dp
private val ConversationSwipeThreshold = 72.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ConversationRow(
    conversation: Conversation,
    showProfilePhotos: Boolean,
    smartMessaging: Boolean,
    use24HourTime: Boolean,
    leftSwipeAction: FlowSwipeAction,
    rightSwipeAction: FlowSwipeAction,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    isContextMenuOpen: Boolean = false,
    onClick: () -> Unit,
    onLongPress: (Rect?) -> Unit,
    onToggleSelect: () -> Unit = {},
    onExecuteSwipeAction: (FlowSwipeAction, Conversation) -> Unit,
    modifier: Modifier = Modifier,
    useUnreadDot: Boolean = false,
    conversationSwipeEnabled: Boolean = true,
    activeConversation: Boolean = false,
    onAvatarClick: (() -> Unit)? = null
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val privacy = LocalPrivacyState.current
    val locked = privacy.isChatLocked(conversation.id, conversation.phoneNumber)
    val hidePreview = locked && privacy.options.hideChatPreviews
    val haptic = LocalHapticFeedback.current
    val interactionFeedback = LocalInteractionFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) motion.pressScale(MotionScales.ROW_PRESS) else 1f,
        animationSpec = motion.spatial(MotionSprings.interactive()),
        label = "rowScale"
    )
    val rowCoordsHolder = remember {
        object {
            var coords: LayoutCoordinates? = null
        }
    }

    val hasOtp = remember(conversation.id, conversation.messages.size) {
        conversation.messages.isNotEmpty() && conversation.messages.any { it.isOtp }
    }

    val swipeEnabled = conversationSwipeEnabled && !isSelectionMode && !isContextMenuOpen && !isSelected
    val currentConversation by rememberUpdatedState(conversation)
    val executeSwipe by rememberUpdatedState(onExecuteSwipeAction)

    val resources = LocalResources.current
    val startActions = remember(resources, swipeEnabled, leftSwipeAction, interactionFeedback, theme.isMonochrome, theme.isDark) {
        if (!swipeEnabled || leftSwipeAction == FlowSwipeAction.NONE) {
            emptyList()
        } else {
            listOf(
                buildSaketSwipeAction(
                    resources = resources,
                    action = leftSwipeAction,
                    isMonochrome = theme.isMonochrome,
                    isDark = theme.isDark,
                    onTrigger = {
                        interactionFeedback?.feedback(HapticAction.SWIPE_CONVERSATION)
                        executeSwipe(leftSwipeAction, currentConversation)
                    }
                )
            )
        }
    }

    val endActions = remember(resources, swipeEnabled, rightSwipeAction, interactionFeedback, theme.isMonochrome, theme.isDark) {
        if (!swipeEnabled || rightSwipeAction == FlowSwipeAction.NONE) {
            emptyList()
        } else {
            listOf(
                buildSaketSwipeAction(
                    resources = resources,
                    action = rightSwipeAction,
                    isMonochrome = theme.isMonochrome,
                    isDark = theme.isDark,
                    onTrigger = {
                        interactionFeedback?.feedback(HapticAction.SWIPE_CONVERSATION)
                        executeSwipe(rightSwipeAction, currentConversation)
                    }
                )
            )
        }
    }

    val rowBg = if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        theme.bg
    } else {
        Color.Transparent
    }
    val hasUnread = conversation.unreadCount > 0
    val unreadDescription = if (useUnreadDot && hasUnread) {
        pluralStringResource(
            R.plurals.unread_message_count,
            conversation.unreadCount,
            conversation.unreadCount
        )
    } else {
        null
    }
    val unreadDotSize = 7.dp
    val unreadDotGap = 6.dp

    val content: @Composable () -> Unit = {
        SelectionRow(
            selected = isSelected,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(rowBg)
                .then(if (activeConversation) Modifier.background(theme.accent.copy(alpha = 0.10f))
                    .semantics { selected = true } else Modifier)
                .onGloballyPositioned { coords ->
                    rowCoordsHolder.coords = coords
                }
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = if (isSelectionMode) onToggleSelect else onClick,
                    hapticFeedbackEnabled = false,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val bounds = rowCoordsHolder.coords?.takeIf { it.isAttached }?.boundsInWindow()
                        onLongPress(bounds)
                    }
                )
                .then(
                    if (unreadDescription != null) Modifier.semantics { stateDescription = unreadDescription }
                    else Modifier
                ),
            contentPadding = PaddingValues(
                start = ConversationRowHorizontalInset - if (useUnreadDot) unreadDotSize + unreadDotGap else 0.dp,
                end = ConversationRowHorizontalInset,
                top = 15.dp,
                bottom = 15.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (useUnreadDot) {
                Spacer(
                    Modifier
                        .padding(end = unreadDotGap)
                        .size(unreadDotSize)
                        .background(
                            if (hasUnread) {
                                theme.collectionColors?.unread
                                    ?: theme.retroPalette?.takeIf { it.definition.baseSurface != null }?.unreadIndicator
                                    ?: theme.accent
                            } else Color.Transparent,
                            CircleShape
                        )
                )
            }

            AnimatedVisibility(
                visible = isSelectionMode,
                enter = motion.revealEnter(),
                exit = motion.revealExit()
            ) {
                Box(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) theme.accent else Color.Transparent)
                        .border(
                            width = 1.5.dp,
                            color = if (isSelected) theme.accent else theme.textSecondary,
                            shape = RoundedCornerShape(6.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSelected,
                        enter = motion.contentEnter(scale = 0.94f),
                        exit = motion.contentExit()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = stringResource(R.string.privacy_lock_selected),
                            tint = theme.accentText,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            if (showProfilePhotos && !isSelectionMode) {
                Box(
                    modifier = Modifier
                        .padding(end = 16.dp)
                        .size(44.dp)
                        .then(if (onAvatarClick == null || locked || conversation.isGroup) Modifier else
                            Modifier.combinedClickable(
                                onClick = onAvatarClick,
                                hapticFeedbackEnabled = false,
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onLongPress(rowCoordsHolder.coords?.takeIf { it.isAttached }?.boundsInWindow())
                                }
                            )
                        )
                ) {
                    ContactAvatar(
                        name = conversation.title,
                        address = conversation.subtitle ?: conversation.phoneNumber,
                        photoUri = conversation.photoUri,
                        avatarBg = conversation.avatarBg,
                        size = 44.dp,
                        hasOtp = hasOtp,
                        isSmartMessaging = smartMessaging
                    )

                    if (conversation.isPinned) {
                        val pinBg = if (theme.isMonochrome) {
                            if (theme.isDark) Color(0xFF3F3F46) else Color(0xFF71717A)
                        } else {
                            Color(0xFF14B8A6)
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 2.dp, y = (-2).dp)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(pinBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PushPin,
                                contentDescription = stringResource(R.string.conversation_pinned),
                                tint = Color.White,
                                modifier = Modifier
                                    .size(10.dp)
                                    .rotate(45f)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = conversation.title,
                            color = theme.textPrimary,
                            fontSize = scaledSp(15f),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )

                        if (locked) {
                            Icon(Icons.Outlined.Lock, "Locked chat", tint = theme.textSecondary, modifier = Modifier.size(14.dp))
                        }
                        if (hasUnread && !useUnreadDot) {
                            UnreadCountBadge(
                                count = conversation.unreadCount,
                                size = 19.dp,
                                fontSize = 10.5.sp
                            )
                        }

                        if (conversation.isMuted) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = stringResource(R.string.conversation_muted),
                                tint = theme.textMuted,
                                modifier = Modifier.size(13.dp)
                            )
                        }

                        if (conversation.isFavorite) {
                            val starColor = if (theme.isMonochrome) {
                                if (theme.isDark) Color(0xFFA1A1AA) else Color(0xFF71717A)
                            } else {
                                Color(0xFFF59E0B)
                            }
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = stringResource(R.string.chat_favorite),
                                tint = starColor,
                                modifier = Modifier.size(13.dp)
                            )
                        }

                        if (hasOtp && smartMessaging) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(theme.accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.home_otp_verification),
                                    color = theme.accentForeground,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    val formattedTime = remember(conversation.timestamp, use24HourTime) {
                        DateFormatter.reformatTimeString(conversation.timestamp, use24HourTime)
                    }
                    Text(
                        text = formattedTime,
                        color = theme.textMuted,
                        fontSize = scaledSp(11f),
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                val mediaSnippetIcon = when (conversation.lastMessageMediaType.takeUnless { hidePreview }) {
                    "image" -> Icons.Outlined.Image
                    "video" -> Icons.Outlined.Videocam
                    "audio" -> Icons.Outlined.AudioFile
                    "file", "pending" -> Icons.Outlined.AttachFile
                    else -> null
                }
                val snippetColor by animateColorAsState(
                    targetValue = if (conversation.unreadCount > 0) theme.textPrimary else theme.textSecondary,
                    animationSpec = motion.fastEffects(),
                    label = "unreadSnippet"
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (mediaSnippetIcon != null) {
                        Icon(
                            imageVector = mediaSnippetIcon,
                            contentDescription = null,
                            tint = snippetColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (hidePreview) "Locked conversation." else conversation.lastMessage.ifBlank { "No messages" },
                        color = snippetColor,
                        fontSize = scaledSp(13f),
                        fontWeight = if (conversation.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = scaledSp(18f),
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
    if (conversationSwipeEnabled) {
        val swipeState = key(conversation.id) { rememberSwipeableActionsState() }
        val thresholdPx = with(LocalDensity.current) { ConversationSwipeThreshold.toPx() }
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        if (startActions.isNotEmpty() || endActions.isNotEmpty()) {
            LaunchedEffect(swipeState, thresholdPx, isRtl, startActions, endActions, interactionFeedback) {
                var wasCrossed = false
                snapshotFlow {
                    val offset = swipeState.offset.value
                    val towardsEnd = (offset > 0) != isRtl
                    val hasAction = if (towardsEnd) startActions.isNotEmpty() else endActions.isNotEmpty()
                    when {
                        swipeState.isResettingOnRelease -> null
                        else -> hasAction && abs(offset) > thresholdPx
                    }
                }.collect { crossed ->
                    if (crossed != null && crossed != wasCrossed) {
                        interactionFeedback?.conversationSwipeThresholdChanged(crossed)
                    }
                    wasCrossed = crossed == true
                }
            }
        }
        val swipeHaptics = remember(haptic, interactionFeedback) {
            object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                    if (interactionFeedback != null && hapticFeedbackType == HapticFeedbackType.LongPress) {
                        // Saket supplies its own threshold pulse. Dynamic Pulse handles both crossings above.
                        interactionFeedback.feedback(HapticAction.LONG_PRESS, afterConversationSwipe = true)
                    } else {
                        haptic.performHapticFeedback(hapticFeedbackType)
                    }
                }
            }
        }
        CompositionLocalProvider(LocalHapticFeedback provides swipeHaptics) {
            SwipeableActionsBox(
                modifier = modifier.fillMaxWidth(),
                state = swipeState,
                startActions = startActions,
                endActions = endActions,
                swipeThreshold = ConversationSwipeThreshold,
                backgroundUntilSwipeThreshold = Color.Transparent
            ) {
                CompositionLocalProvider(LocalHapticFeedback provides haptic) { content() }
            }
        }
    } else {
        Box(modifier.fillMaxWidth()) { content() }
    }
}

private data class SwipeVisualSpec(
    val shortLabel: String,
    val icon: ImageVector,
    val color: Color
)

private fun swipeVisualSpec(resources: Resources, action: FlowSwipeAction): SwipeVisualSpec = when (action) {
    FlowSwipeAction.CALL -> SwipeVisualSpec(resources.getString(R.string.widget_call), Icons.Outlined.Call, Color(0xFF10B981))
    FlowSwipeAction.SMS -> SwipeVisualSpec("SMS", Icons.Outlined.Sms, Color(0xFF3B82F6))
    FlowSwipeAction.BLOCK -> SwipeVisualSpec(resources.getString(R.string.blocking_block), Icons.Outlined.Block, Color(0xFFEF4444))
    FlowSwipeAction.FAVORITE -> SwipeVisualSpec(resources.getString(R.string.chat_favorite), Icons.Outlined.StarBorder, Color(0xFFF59E0B))
    FlowSwipeAction.VIEW_CONTACT -> SwipeVisualSpec(resources.getString(R.string.contacts), Icons.Outlined.PersonSearch, Color(0xFF6366F1))
    FlowSwipeAction.WHATSAPP -> SwipeVisualSpec("WhatsApp", Icons.Outlined.ChatBubbleOutline, Color(0xFF16A34A))
    FlowSwipeAction.MARK_AS_READ -> SwipeVisualSpec(resources.getString(R.string.widget_mark_read_short), Icons.Outlined.DoneAll, Color(0xFF0EA5E9))
    FlowSwipeAction.ARCHIVE -> SwipeVisualSpec(resources.getString(R.string.archive), Icons.Outlined.Archive, Color(0xFFA855F7))
    FlowSwipeAction.PIN -> SwipeVisualSpec("Pin", Icons.Outlined.PushPin, Color(0xFF14B8A6))
    FlowSwipeAction.MUTE -> SwipeVisualSpec(resources.getString(R.string.notification_mute), Icons.Outlined.NotificationsOff, Color(0xFF64748B))
    FlowSwipeAction.DELETE -> SwipeVisualSpec(resources.getString(R.string.delete), Icons.Outlined.DeleteOutline, Color(0xFFDC2626))
    FlowSwipeAction.NONE -> SwipeVisualSpec("", Icons.Outlined.Remove, Color.Transparent)
}

private fun buildSaketSwipeAction(
    resources: Resources,
    action: FlowSwipeAction,
    isMonochrome: Boolean,
    isDark: Boolean,
    onTrigger: () -> Unit
): SwipeAction {
    val visual = swipeVisualSpec(resources, action)
    val bg = if (isMonochrome) {
        if (action == FlowSwipeAction.DELETE || action == FlowSwipeAction.BLOCK) {
            if (isDark) Color(0xFF27272A) else Color(0xFF3F3F46)
        } else {
            if (isDark) Color(0xFF3F3F46) else Color(0xFF52525B)
        }
    } else {
        visual.color
    }

    return SwipeAction(
        onSwipe = onTrigger,
        background = bg,
        isUndo = false,
        icon = {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = visual.shortLabel,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = visual.shortLabel,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}
