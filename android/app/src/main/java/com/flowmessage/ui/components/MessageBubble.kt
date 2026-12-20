package com.flowmessage.ui.components

import com.flowmessage.data.model.BubbleTextSize
import com.flowmessage.data.model.ChatBubbleAppearance
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected

import androidx.compose.material.icons.outlined.Notifications

import com.flowmessage.ui.theme.contentSwap
import com.flowmessage.translation.original
import com.flowmessage.translation.languageName
import com.flowmessage.ui.screens.chat.ChatTranslation
import com.flowmessage.ui.screens.chat.TranslationBadge
import com.flowmessage.ui.theme.LocalMotionConfig
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.flowmessage.ui.navigation.LocalAdaptivePaneWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.flowmessage.R
import com.flowmessage.data.model.DateFormatOption
import com.flowmessage.data.model.LinkPreviewData
import com.flowmessage.data.model.HapticAction
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.data.model.MmsAttachment
import com.flowmessage.data.model.MmsRetrievalStatus
import com.flowmessage.data.model.ScheduledMessageStatus
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.system.SharedLocation
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalHazeState
import com.flowmessage.ui.theme.MotionScales
import com.flowmessage.ui.theme.MotionSprings
import com.flowmessage.ui.theme.accentForeground
import com.flowmessage.ui.theme.readableOnSurfaces
import com.flowmessage.ui.theme.resolveGlassBlurRadius
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.ui.theme.usesDerivedPaletteContrast
import com.flowmessage.ui.theme.WALLPAPER_BACKDROP
import com.flowmessage.util.DateFormatter
import com.flowmessage.util.findMessageEmailAddresses
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.delay

private val MessageEmailLinkStyles = TextLinkStyles(style = SpanStyle(textDecoration = TextDecoration.Underline))

@OptIn(ExperimentalFoundationApi::class, ExperimentalHazeApi::class)
@Composable
internal fun MessageBubble(
    message: Message,
    translation: ChatTranslation? = null,
    dateFormat: DateFormatOption,
    use24HourTime: Boolean,
    smartMessaging: Boolean,
    showLinkPreviews: Boolean,
    deliveryReportsEnabled: Boolean,
    simSlot: Int = 1,
    isSelected: Boolean = false,
    isBatchSelected: Boolean = false,
    isFavorite: Boolean = false,
    hasPreviousMessage: Boolean = false,
    isSameSenderAsPrev: Boolean = false,
    emailLinksEnabled: Boolean = true,
    linkPreview: LinkPreviewData? = null,
    onClick: (Rect?) -> Unit = {},
    onLongPress: (Rect?) -> Unit = {},
    onCopyOtp: (String) -> Unit = {},
    onOpenUrl: ((String) -> Unit)? = null,
    onOpenMediaViewer: (List<MmsAttachment>, Int) -> Unit = { _, _ -> },
    onRetryMmsDownload: (String) -> Unit = {},
    onFailedOptions: ((Rect?) -> Unit)? = null,
    onUseFailedContactText: (() -> Unit)? = null,
    onShowError: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    onOpenReminder: (() -> Unit)? = null,
    appearance: ChatBubbleAppearance = ChatBubbleAppearance(),
    bubbleTextSizeSp: Int,
    avatarColor: Color? = null,
    hasFollowingMessageFromSameSender: Boolean = false,
    interactive: Boolean = true,
    compactPreview: Boolean = false,
    linkPreviewClicksEnabled: Boolean = true,
    coachTarget: Modifier = Modifier,
    sendFlight: SendFlight? = null,
    hasPendingLinkPreview: Boolean = false,
    allowLinkPreviewUpdates: Boolean = true,
    timeOnly: String? = null
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val interactionFeedback = LocalInteractionFeedback.current
    var copiedOtp by remember(message.id) { mutableStateOf(false) }
    LaunchedEffect(copiedOtp) {
        if (copiedOtp) {
            delay(2000L)
            copiedOtp = false
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) motion.pressScale(MotionScales.CARD_PRESS) else 1f,
        animationSpec = motion.spatial(MotionSprings.interactive()),
        label = "bubblePressScale"
    )
    val bubbleCoordsHolder = remember {
        object {
            var coords: LayoutCoordinates? = null
        }
    }

    val isMe = message.sender == MessageSender.ME
    val sharedLocation = remember(message.text) { SharedLocation.fromMessage(message.text) }
    val context = LocalContext.current
    val showLinkError by rememberUpdatedState(onShowError)
    val emailUnavailable = stringResource(R.string.chat_email_unavailable)
    val mapUnavailable = stringResource(R.string.chat_map_unavailable)
    fun annotatedBody(body: String): AnnotatedString {
        val addresses = if (emailLinksEnabled) findMessageEmailAddresses(body).iterator() else null
        if (addresses == null || !addresses.hasNext()) return AnnotatedString(body)

        return buildAnnotatedString {
            append(body)
            for (match in addresses) {
                val address = match.value
                val link = LinkAnnotation.Clickable(address, MessageEmailLinkStyles) {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(address, "@")}"))
                        .putExtra(Intent.EXTRA_EMAIL, arrayOf(address))
                    runCatching { context.startActivity(intent) }
                        .onFailure { showLinkError(emailUnavailable) }
                }
                addLink(link, match.range.first, match.range.last + 1)
            }
        }
    }
    val messageText = remember(message.text, emailLinksEnabled, context, emailUnavailable) { annotatedBody(message.text) }
    val openUri = LocalUriHandler.current
    val paneWidth = LocalAdaptivePaneWidth.current
    val bubbleLimit = if (paneWidth >= 420.dp) (paneWidth * 0.74f).coerceAtMost(520.dp) else 276.dp
    val isOtpCard = message.isOtp && smartMessaging && !message.otpCode.isNullOrBlank() &&
        translation?.session?.get(message.original()) == null
    val msgSim = message.simSlot ?: simSlot
    val timeDateText = timeOnly ?: remember(message.id, message.dateTimestamp, message.dateLabel, message.timestamp, dateFormat, use24HourTime) {
        DateFormatter.formatMessageDateHeader(message, dateFormat, use24HourTime)
    }

    val grouped = appearance.grouping && isSameSenderAsPrev
    val spacing = appearance.spacing.bubbleSpacingOffset
    // The preceding bubble contributes 4 dp and the SIM badge is inset about 1 dp.
    val topMargin = (spacing + when {
        compactPreview && grouped -> 3
        compactPreview || !hasPreviousMessage -> 8
        else -> 20
    }).dp
    val sendMetadata = if (sendFlight == null) Modifier else Modifier.graphicsLayer {
        alpha = sendFlight.metadataAlpha.value
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = topMargin, bottom = (4 + spacing).dp),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
    ) {
        // Date & SIM header
        if (!compactPreview) Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(sendMetadata)
                .padding(horizontal = 4.dp)
                .padding(bottom = 8.dp),
            horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val headerColor = if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
                theme.textMuted
            } else {
                if (theme.isDark) Color(0xFFCBD5E1) else Color(0xFF475569)
            }
            Text(
                text = timeDateText.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]),
                color = headerColor,
                fontFamily = if (theme.isRetro) androidx.compose.ui.text.font.FontFamily.Monospace else null,
                fontSize = scaledSp(10.5f),
                lineHeight = scaledSp(13f),
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
            if (onOpenReminder != null) {
                Icon(Icons.Outlined.Notifications, stringResource(R.string.chat_manage_reminder), tint = headerColor,
                    modifier = Modifier.clickable(onClick = onOpenReminder).padding(5.dp).size(13.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            val simTagBg = when {
                theme.isRetro && theme.retroPalette != null -> theme.retroPalette.simBadgeBackground
                theme.isMaterialYou -> androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer
                theme.isMonochrome -> if (theme.isDark) Color(0xFF27272A) else Color(0xFFE4E4E7)
                theme.isDark -> Color(0xFF1E293B)
                else -> Color(0xFFE2E8F0)
            }
            val simTagTextColor = when {
                theme.isRetro && theme.retroPalette != null -> theme.retroPalette.simBadgeText
                theme.isMaterialYou -> androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer
                theme.isMonochrome -> if (theme.isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
                theme.isDark -> Color(0xFFCBD5E1)
                else -> Color(0xFF475569)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(simTagBg)
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = stringResource(R.string.chat_sim_number, msgSim),
                    color = simTagTextColor,
                    fontSize = 8.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        if (isOtpCard) {
            val otpCode = message.otpCode.orEmpty()
            val otpShape = RoundedCornerShape(24.dp)
            Column(
                modifier = Modifier
                    .then(if (paneWidth >= 420.dp) Modifier.widthIn(max = bubbleLimit).fillMaxWidth() else Modifier.fillMaxWidth(0.88f))
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                        alpha = sendFlight?.bubbleAlpha ?: 1f
                    }
                    .clip(otpShape)
                    .then(coachTarget)
                    .background(theme.surface)
                    .then(if (isBatchSelected) Modifier.background(theme.textPrimary.copy(alpha = 0.17f)) else Modifier)
                    .semantics { selected = isBatchSelected }
                    .border(
                        width = 1.dp,
                        color = if (isSelected) theme.accent else theme.border,
                        shape = otpShape
                    )
                    .onGloballyPositioned {
                        bubbleCoordsHolder.coords = it
                        sendFlight?.destination?.coordinates = it
                    }
                    .combinedClickable(
                        enabled = interactive,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onClick(bubbleCoordsHolder.coords?.takeIf { it.isAttached }?.boundsInWindow()) },
                        hapticFeedbackEnabled = false,
                        onLongClick = {
                            interactionFeedback?.feedback(HapticAction.LONG_PRESS_MESSAGE)
                            val bounds = bubbleCoordsHolder.coords?.takeIf { it.isAttached }?.boundsInWindow()
                            onLongPress(bounds)
                        }
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val warningBg = if (theme.isMonochrome) {
                        if (theme.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
                    } else {
                        Color.Transparent
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(warningBg),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(
                                    if (theme.isMonochrome) {
                                        if (theme.isDark) Color(0xFF27272A) else Color(0xFFE4E4E7)
                                    } else {
                                        Color(0xFFFEE2E2)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = if (theme.isMonochrome) {
                                    if (theme.isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
                                } else {
                                    Color(0xFFDC2626)
                                },
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = message.otpWarning?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chat_fraud_warning),
                            color = when {
                                theme.isMonochrome -> theme.textSecondary
                                theme.isDark -> Color(0xFFFCA5A5)
                                else -> Color(0xFF1E293B)
                            },
                            fontSize = scaledSp(12f),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = stringResource(R.string.chat_favorite),
                            tint = if (theme.isMonochrome) {
                                if (theme.isDark) Color(0xFFA1A1AA) else Color(0xFF71717A)
                            } else {
                                Color(0xFFF59E0B)
                            },
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Column {
                    Text(
                        text = stringResource(R.string.home_otp_verification),
                        color = theme.textSecondary,
                        fontSize = scaledSp(11f),
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = otpCode,
                        color = theme.textPrimary,
                        fontSize = scaledSp(28f),
                        fontWeight = FontWeight.Black,
                        letterSpacing = 4.sp
                    )
                }

                Text(
                    text = messageText,
                    color = theme.textSecondary,
                    fontSize = scaledSp(12.5f),
                    lineHeight = scaledSp(20f)
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(theme.accent)
                        .clickable(enabled = interactive) {
                            com.flowmessage.system.OtpClipboard.copy(context, otpCode) {
                                onCopyOtp(otpCode)
                            }
                            interactionFeedback?.feedback(HapticAction.MESSAGE_COPIED)
                            copiedOtp = true
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = copiedOtp,
                        transitionSpec = { motion.contentSwap() },
                        label = "copyOtpBtn"
                    ) { isCopied ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isCopied) Icons.Filled.Check else Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                tint = theme.accentText,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isCopied) "Code Copied!" else stringResource(R.string.chat_copy_code),
                                color = theme.accentText,
                                fontSize = scaledSp(12f),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        } else {
            val continues = appearance.grouping && hasFollowingMessageFromSameSender
            val bubbleShape = remember(appearance.shape, appearance.cornerRadius, appearance.tails, isMe, grouped, continues) {
                appearance.bubbleShape(isMe, grouped, continues)
            }
            val colors = remember(appearance, theme, isMe, avatarColor) {
                appearance.bubbleColors(theme, isMe, avatarColor)
            }
            val hazeState = LocalHazeState.current
            val isGlassBubble = !isMe && theme.style.hasBlurredSurfaces()
            val systemWallpaper = theme.wallpaperRenderMode.usesSystemWallpaper
            val glassBlurRadius = resolveGlassBlurRadius(theme.style, theme.isWallpaperActive)
            val canBlurBubble = isGlassBubble &&
                !systemWallpaper &&
                hazeState != null &&
                hazeState.blurEnabled &&
                glassBlurRadius > 0.dp
            // Apply the highlight in one frame while the anchored menu is animating.
            val borderColor = when {
                isSelected && theme.usesDerivedPaletteContrast -> readableOnSurfaces(
                    theme.collectionColors?.selectedBorder ?: theme.accent,
                    listOf(colors.background),
                    3f
                )
                isSelected && isMe && theme.isMonochrome -> if (theme.isDark) Color.Black else Color.White
                isSelected && isMe -> Color.White
                isSelected -> theme.collectionColors?.selectedBorder ?: theme.accent
                theme.isRetro || isGlassBubble -> theme.border
                else -> Color.Transparent
            }
            val borderWidth = when {
                isSelected -> 1.5.dp
                theme.isRetro -> 1.dp
                isGlassBubble -> 0.75.dp
                else -> 0.dp
            }
            val attachedPreview = linkPreview?.takeIf { showLinkPreviews && sharedLocation == null }
            val hasMmsBlock = message.isMms && (
                message.attachments.isNotEmpty() ||
                    !message.subject.isNullOrBlank() ||
                    message.mmsRetrievalStatus == MmsRetrievalStatus.PENDING ||
                    message.mmsRetrievalStatus == MmsRetrievalStatus.DOWNLOADING ||
                    message.mmsRetrievalStatus == MmsRetrievalStatus.FAILED ||
                    message.groupRecipients.size > 1
                )
            val canMorph = sendFlight?.source != null && !hasMmsBlock && !hasPendingLinkPreview &&
                attachedPreview == null && sharedLocation == null && !isFavorite && message.text.isNotBlank() &&
                messageText.getLinkAnnotations(0, messageText.length).isEmpty()
            if (sendFlight != null) SideEffect {
                sendFlight.destination.surface = if (canMorph) {
                    SendSurface(colors.background, bubbleShape, borderColor, borderWidth)
                } else null
            }
            val bodyPadding = Modifier.padding(
                horizontal = 16.dp,
                vertical = ((if (compactPreview) 8 else 11) + spacing).dp
            )
            val options = onFailedOptions.takeIf {
                interactive && isMe && !compactPreview && !isBatchSelected &&
                    !message.isScheduled && message.status == MessageStatus.FAILED
            }
            val openMessage = {
                (options ?: onClick)(bubbleCoordsHolder.coords?.takeIf { it.isAttached }?.boundsInWindow())
            }
            val longPressMessage = {
                interactionFeedback?.feedback(HapticAction.LONG_PRESS_MESSAGE)
                onLongPress(bubbleCoordsHolder.coords?.takeIf { it.isAttached }?.boundsInWindow())
            }

            Column(
                modifier = Modifier.widthIn(min = 44.dp, max = bubbleLimit),
                horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
            ) {
                Column(
                    modifier = Modifier
                        .onGloballyPositioned {
                            bubbleCoordsHolder.coords = it
                            sendFlight?.destination?.coordinates = it
                        }
                        .graphicsLayer {
                            scaleX = pressScale
                            scaleY = pressScale
                            alpha = sendFlight?.bubbleAlpha ?: 1f
                        }
                        .clip(bubbleShape)
                        .then(coachTarget)
                        .then(
                            if (canBlurBubble) {
                                val noise = if (theme.style == SurfaceStyle.FROSTED_BLUR) 0.055f else 0.015f
                                Modifier.hazeEffect(
                                    state = hazeState!!,
                                    style = HazeStyle(
                                        backgroundColor = Color.Transparent,
                                        tint = HazeTint(colors.background),
                                        blurRadius = glassBlurRadius,
                                        noiseFactor = noise
                                    )
                                ) {
                                    canDrawArea = { it.key == WALLPAPER_BACKDROP }
                                }
                            } else {
                                Modifier.background(colors.background)
                            }
                        )
                        .then(if (isBatchSelected) Modifier.background(colors.text.copy(alpha = 0.20f)) else Modifier)
                        .semantics { selected = isBatchSelected }
                        .then(
                            if (borderWidth > 0.dp) {
                                Modifier.border(borderWidth, borderColor, bubbleShape)
                            } else {
                                Modifier
                            }
                        )
                        .combinedClickable(
                            enabled = interactive,
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = openMessage,
                            hapticFeedbackEnabled = false,
                            onLongClick = longPressMessage
                        )
                        .then(if (attachedPreview == null) bodyPadding else Modifier)
                ) {
                    val messageBody: @Composable () -> Unit = {
                        if (hasMmsBlock) {
                            MmsMessageContent(
                                message = message,
                                isMe = isMe,
                                onOpenImageViewer = onOpenMediaViewer,
                                onRetryMmsDownload = onRetryMmsDownload,
                                onOpenExternalFailed = onShowError,
                                bubbleTextOverride = colors.text.takeIf { colors.isCustomized }
                            )
                            if (message.text.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        }

                        val translated = translation?.session?.get(message.original())
                        val bodySize = bubbleTextSizeSp.coerceIn(BubbleTextSize.range).toFloat()
                        val messageStyle = LocalTextStyle.current.copy(
                            textDirection = TextDirection.Content,
                            fontSize = scaledSp(bodySize),
                            fontWeight = FontWeight.Medium,
                            lineHeight = scaledSp(bodySize * 1.4f),
                            letterSpacing = 0.1.sp
                        )
                        val originalBody: @Composable () -> Unit = {
                            if (sharedLocation != null) {
                                val color = colors.text.takeIf { isMe || colors.isCustomized } ?: theme.textPrimary
                                Column(
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val url = sharedLocation.mapsUrl()
                                            runCatching { onOpenUrl?.invoke(url) ?: openUri.openUri(url) }
                                                .onFailure { onShowError(mapUnavailable) }
                                        }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Outlined.LocationOn, null, tint = color, modifier = Modifier.size(20.dp))
                                        Text(stringResource(R.string.chat_shared_location), color = color, fontWeight = FontWeight.SemiBold, fontSize = scaledSp(14f))
                                    }
                                    Text(sharedLocation.coordinates, color = color, fontSize = scaledSp(13f), modifier = Modifier.padding(top = 3.dp))
                                    Text(stringResource(R.string.chat_open_maps), color = color, fontWeight = FontWeight.Medium, fontSize = scaledSp(12f), modifier = Modifier.padding(top = 7.dp))
                                }
                            } else if (message.text.isNotBlank() || !hasMmsBlock) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = messageText,
                                        style = messageStyle,
                                        color = colors.text,
                                        modifier = Modifier.weight(1f, fill = false)
                                            .then(if (canMorph) Modifier.onGloballyPositioned {
                                                sendFlight?.destination?.textCoordinates = it
                                            } else Modifier),
                                        onTextLayout = { if (canMorph) sendFlight?.destination?.text = it }
                                    )
                                    if (isFavorite) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Filled.Star,
                                            contentDescription = stringResource(R.string.chat_favorite),
                                            tint = if (theme.isMonochrome) {
                                                if (theme.isDark) Color(0xFFA1A1AA) else Color(0xFF71717A)
                                            } else {
                                                Color(0xFFFBBF24)
                                            },
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            } else if (isFavorite) {
                                Row(
                                    modifier = Modifier.padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = stringResource(R.string.chat_favorite),
                                        tint = if (theme.isMonochrome) {
                                            if (theme.isDark) Color(0xFFA1A1AA) else Color(0xFF71717A)
                                        } else {
                                            Color(0xFFFBBF24)
                                        },
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                        if (translation == null || canMorph) originalBody() else {
                            AnimatedContent(targetState = translated, transitionSpec = { motion.contentSwap() },
                                label = "translation") { result ->
                                if (result == null) originalBody() else Column {
                                    if (result.original || translation.prefs.both)
                                        Text(messageText, style = messageStyle, color = colors.text)
                                    if (translation.prefs.both)
                                        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 8.dp),
                                            color = colors.text.copy(alpha = 0.18f), thickness = 0.5.dp)
                                    if (!result.original || translation.prefs.both) {
                                        Text(remember(result.text, emailLinksEnabled, context, emailUnavailable) {
                                            annotatedBody(result.text)
                                        }, style = messageStyle, color = colors.text)
                                        Spacer(Modifier.height(12.dp))
                                        TranslationBadge(
                                            modifier = Modifier.widthIn(max = 132.dp),
                                            lightText = colors.text.luminance() > 0.5f
                                        )
                                    }
                                    FlowRow(
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        itemVerticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!result.original || translation.prefs.both) {
                                            Row(Modifier.clickable { translation.open(message.original(), R.string.tr_from) },
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                com.flowmessage.ui.icons.AppIcon(contentDescription = null,
                                                    modifier = Modifier.size(14.dp), tint = colors.text.copy(alpha = 0.82f),
                                                    hugeIcon = R.drawable.hi_language_circle)
                                                Text(stringResource(R.string.tr_translated, languageName(result.source)),
                                                    color = colors.text.copy(alpha = 0.82f), fontSize = scaledSp(12f))
                                            }
                                        }
                                        if (!translation.prefs.both) {
                                            Row(verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                if (!result.original) {
                                                    Box(Modifier.size(3.dp).background(colors.text.copy(alpha = 0.6f), CircleShape))
                                                }
                                                Text(stringResource(if (result.original) R.string.tr_restore else R.string.tr_show),
                                                    color = if (result.original || colors.background == theme.accent) colors.text else theme.accent,
                                                    fontSize = scaledSp(12f), fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.clickable { translation.session.toggle(message.original()) })
                                            }
                                        }
                                        if (isFavorite) Icon(Icons.Filled.Star, stringResource(R.string.chat_favorite),
                                            tint = colors.text, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                    }

                    val content: @Composable () -> Unit = {
                        if (attachedPreview == null) {
                            messageBody()
                        } else {
                            Column(modifier = bodyPadding, content = { messageBody() })
                            MessageLinkPreview(
                                preview = attachedPreview,
                                bubbleColor = colors.background,
                                allowArtworkUpdates = allowLinkPreviewUpdates,
                                selectionTint = colors.text.copy(alpha = if (isBatchSelected) 0.20f else 0f),
                                interactionSource = interactionSource,
                                onOpenUrl = onOpenUrl,
                                onLongPress = longPressMessage.takeIf { interactive },
                                onSelect = openMessage.takeUnless { linkPreviewClicksEnabled }
                            )
                        }
                    }
                    if (options == null) content() else Box {
                        Column { content() }
                        // Keep nested links and attachments from intercepting the bubble gestures.
                        Box(Modifier.matchParentSize().pointerInput(Unit) {})
                    }
                }

                // Outgoing delivery / scheduled receipt
                if (isMe && !compactPreview) {
                    Column(modifier = sendMetadata, horizontalAlignment = Alignment.End) {
                        MessageDeliveryFooter(
                            onCheckOptions = openMessage.takeIf { options != null },
                            message = message,
                            use24HourTime = use24HourTime,
                            deliveryReportsEnabled = deliveryReportsEnabled
                        )
                        if (message.status == MessageStatus.FAILED && onUseFailedContactText != null) {
                            TextButton(onClick = onUseFailedContactText) { Text(stringResource(R.string.add_as_text)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageDeliveryFooter(
    onCheckOptions: (() -> Unit)?,
    message: Message,
    use24HourTime: Boolean,
    deliveryReportsEnabled: Boolean
) {
    val theme = LocalFlowTheme.current

    when {
        message.isScheduled || message.status == MessageStatus.SCHEDULED -> {
            val color = when {
                theme.usesDerivedPaletteContrast -> theme.accentForeground
                theme.isMonochrome -> theme.textSecondary
                else -> Color(0xFF38BDF8)
            }
            val label = when {
                message.scheduledStatus == ScheduledMessageStatus.SENDING -> stringResource(R.string.chat_message_sending)
                message.scheduledTime != null ->
                    stringResource(R.string.chat_message_scheduled_for, DateFormatter.formatTime(message.scheduledTime, use24HourTime))
                else -> stringResource(R.string.chat_message_scheduled)
            }
            StatusRow(icon = Icons.Outlined.Schedule, label = label, color = color)
        }
        message.status == MessageStatus.SENDING -> {
            StatusRow(icon = Icons.Outlined.Schedule, label = stringResource(R.string.chat_message_sending), color = theme.textMuted)
        }
        message.status == MessageStatus.FAILED || message.status == MessageStatus.MISSED -> {
            val color = if (theme.isMonochrome || theme.usesDerivedPaletteContrast) theme.dangerColor else Color(0xFFEF4444)
            val label = if (message.status == MessageStatus.MISSED) stringResource(R.string.chat_message_missed) else stringResource(R.string.chat_message_failed)
            if (message.status == MessageStatus.FAILED && onCheckOptions != null) {
                Row(
                    Modifier.clip(CircleShape)
                        .clickable(role = Role.Button, onClickLabel = stringResource(R.string.check_options), onClick = onCheckOptions)
                        .padding(horizontal = 5.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Outlined.MoreHoriz, contentDescription = null, tint = color,
                        modifier = Modifier.size(20.dp).background(color.copy(alpha = 0.12f), CircleShape).padding(3.dp))
                    Text(stringResource(R.string.check_options), color = color, fontSize = scaledSp(11f), fontWeight = FontWeight.SemiBold)
                }
            } else StatusRow(icon = Icons.Outlined.ErrorOutline, label = label, color = color)
        }
        deliveryReportsEnabled && message.status != null -> {
            when (message.status) {
                MessageStatus.DELIVERED, MessageStatus.READ -> {
                    val color = when {
                        theme.usesDerivedPaletteContrast -> theme.successColor
                        theme.isMonochrome -> theme.textPrimary
                        else -> Color(0xFF10B981)
                    }
                    StatusRow(icon = Icons.Filled.DoneAll, label = stringResource(R.string.chat_message_delivered), color = color)
                }
                else -> {
                    StatusRow(icon = Icons.Filled.Check, label = stringResource(R.string.chat_message_sent), color = theme.textMuted)
                }
            }
        }
    }
}

@Composable
private fun StatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color
) {
    Row(
        modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            color = color,
            fontSize = scaledSp(10f),
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun LinkPreviewCard(
    preview: LinkPreviewData,
    modifier: Modifier = Modifier,
    onOpenUrl: ((String) -> Unit)? = null
) {
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    var imageFailed by remember(preview.image) { mutableStateOf(false) }

    val cardBg = if (theme.isDark) Color.Black.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.05f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(cardBg)
            .border(1.dp, theme.border, RoundedCornerShape(12.dp))
            .clickable { openLinkPreview(context, preview.url, onOpenUrl) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0x1F969696)),
            contentAlignment = Alignment.Center
        ) {
            if (!preview.image.isNullOrBlank() && !imageFailed) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(preview.image)
                        .crossfade(true)
                        .build(),
                    contentDescription = preview.title,
                    contentScale = ContentScale.Crop,
                    onError = { imageFailed = true },
                    modifier = Modifier.size(44.dp)
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = null,
                    tint = theme.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = preview.title,
                color = theme.textPrimary,
                fontSize = scaledSp(13f),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (preview.description.isNotBlank()) {
                Text(
                    text = preview.description,
                    color = theme.textSecondary,
                    fontSize = scaledSp(11f),
                    lineHeight = scaledSp(15f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = preview.siteName?.takeIf { it.isNotBlank() } ?: preview.domain.ifBlank { preview.url },
                    color = theme.textMuted,
                    fontSize = scaledSp(10f),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = theme.textMuted,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}
