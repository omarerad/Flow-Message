package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FormatLineSpacing
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.IconButton
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.components.bubbleSpacingOffset
import com.flowmessage.ui.components.presetRadius
import com.flowmessage.ui.components.supportsBubbleTails
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.expandEnter
import com.flowmessage.ui.theme.expandExit
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.ChatBubbleAppearance
import com.flowmessage.data.model.ChatBubbleShape
import com.flowmessage.data.model.ChatBubbleSpacing
import com.flowmessage.data.model.Message
import com.flowmessage.data.model.MessageSender
import com.flowmessage.data.model.MessageStatus
import com.flowmessage.ui.components.ActionConfirmDialog
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.components.MessageBubble
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.components.SettingsRowType
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.bubbleColors
import com.flowmessage.ui.components.bubbleShape
import com.flowmessage.ui.components.rememberBubbleAvatarColor
import com.flowmessage.ui.components.supportsBubbleOpacity
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp

private enum class BubbleColorField(val labelRes: Int, val sent: Boolean, val text: Boolean) {
    SENT_BACKGROUND(R.string.bubble_color_sent_background, true, false),
    SENT_TEXT(R.string.bubble_color_sent_text, true, true),
    RECEIVED_BACKGROUND(R.string.bubble_color_received_background, false, false),
    RECEIVED_TEXT(R.string.bubble_color_received_text, false, true);

    fun read(appearance: ChatBubbleAppearance): String? = when (this) {
        SENT_BACKGROUND -> appearance.sentBackground
        SENT_TEXT -> appearance.sentText
        RECEIVED_BACKGROUND -> appearance.receivedBackground
        RECEIVED_TEXT -> appearance.receivedText
    }

    fun set(appearance: ChatBubbleAppearance, hex: String?): ChatBubbleAppearance = when (this) {
        SENT_BACKGROUND -> appearance.copy(sentBackground = hex)
        SENT_TEXT -> appearance.copy(sentText = hex)
        RECEIVED_BACKGROUND -> appearance.copy(receivedBackground = hex)
        RECEIVED_TEXT -> appearance.copy(receivedText = hex)
    }
}

private const val PREVIEW_NAME = "Amira Brooks"

@Composable
internal fun ChatBubbleSettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appearance = settings.chatBubbleAppearance
    val theme = LocalFlowTheme.current
    val avatarColor = rememberBubbleAvatarColor(
        appearance.useAvatarColors, PREVIEW_NAME, null, null, null,
        settings.contactAvatarStyle, settings.assignContactPhotos
    )
    var colorField by rememberSaveable { mutableStateOf<BubbleColorField?>(null) }
    var pickerVisible by rememberSaveable { mutableStateOf(false) }
    var showShape by rememberSaveable { mutableStateOf(false) }
    var showSpacing by rememberSaveable { mutableStateOf(false) }
    var previewExpanded by rememberSaveable { mutableStateOf(true) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    fun change(transform: (ChatBubbleAppearance) -> ChatBubbleAppearance) {
        viewModel.updateSettings { it.copy(chatBubbleAppearance = transform(it.chatBubbleAppearance)) }
    }

    SettingsPageLayout(title = stringResource(R.string.appearance_chat_bubble_style), onBack = onBack) { headerPadding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = headerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding().padding(bottom = SettingsDimensions.BetweenSectionsSpacing),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
        ) {
            Column {
                PreviewSectionHeading(previewExpanded, { previewExpanded = !previewExpanded }) {
                    TextButton(onClick = { confirmReset = true }, enabled = appearance != ChatBubbleAppearance()) {
                        Text(stringResource(R.string.appearance_reset_all))
                    }
                }
                SettingsExpansion(previewExpanded) {
                    BubbleConversationPreview(settings, avatarColor, Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding))
                }
            }
            SettingsSectionCard(title = stringResource(R.string.appearance_colors), contentPadding = PaddingValues()) {
                SettingsRow(
                    title = stringResource(R.string.appearance_avatar_colors),
                    subtitle = stringResource(R.string.appearance_avatar_colors_summary),
                    icon = Icons.Outlined.Person, type = SettingsRowType.TOGGLE,
                    isEnabled = appearance.useAvatarColors,
                    onToggle = { enabled -> change { it.copy(useAvatarColors = enabled) } }
                )
                if (appearance.useAvatarColors) {
                    Text(
                        stringResource(R.string.bubble_manual_colors_saved),
                        color = theme.textSecondary, fontSize = scaledSp(13f),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
                BubbleColorField.entries.forEach { field ->
                    val colors = appearance.bubbleColors(theme, field.sent, avatarColor)
                    ColorSettingRow(
                        title = stringResource(field.labelRes),
                        value = if (appearance.useAvatarColors) stringResource(R.string.bubble_contact_avatar) else field.read(appearance) ?: stringResource(field.automaticLabelRes),
                        color = if (field.text) colors.text else colors.background,
                        enabled = !appearance.useAvatarColors,
                        showDivider = field != BubbleColorField.entries.last() || theme.supportsBubbleOpacity,
                        onClick = {
                            colorField = field
                            pickerVisible = true
                        }
                    )
                    if (field.text && colors.textAdjusted) {
                        Text(
                            stringResource(R.string.bubble_low_contrast),
                            color = theme.warningColor, fontSize = scaledSp(12f),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                    }
                }
                if (theme.supportsBubbleOpacity) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SliderHeading(stringResource(R.string.appearance_bubble_opacity))
                        SettingsStepSlider(
                            label = stringResource(R.string.appearance_bubble_opacity), value = appearance.opacity.coerceIn(65, 100),
                            range = 65..100, unit = "%", onValueChange = { opacity -> change { it.copy(opacity = opacity) } }
                        )
                        if (appearance.opacity != 100) {
                            TextButton(onClick = { change { it.copy(opacity = 100) } }) { Text(stringResource(R.string.appearance_reset_opacity)) }
                        }
                    }
                }
            }
            Column {
                SettingsSectionTitle(stringResource(R.string.bubble_shape_title))
                SettingsBannerCard(
                    title = stringResource(appearance.shape.labelRes), subtitle = stringResource(appearance.shape.descriptionRes),
                    onClick = { showShape = true },
                    modifier = Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding),
                    trailingIconTint = theme.textSecondary, fadePreview = false
                ) { BubbleOptionPreview(appearance, avatarColor, Modifier.padding(end = 40.dp)) }
                SettingsGroupCard(
                    modifier = Modifier.padding(top = SettingsDimensions.BetweenCardsSpacing),
                    contentPadding = PaddingValues()
                ) {
                    val radiusSupported = appearance.shape != ChatBubbleShape.CAPSULE
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SliderHeading(stringResource(R.string.appearance_corner_radius))
                        if (!radiusSupported) {
                            Text(
                                stringResource(R.string.bubble_capsule_radius),
                                color = theme.textSecondary, fontSize = scaledSp(13f)
                            )
                        }
                        SettingsStepSlider(
                            label = stringResource(R.string.appearance_corner_radius),
                            value = (appearance.cornerRadius ?: appearance.shape.presetRadius).coerceIn(2, 30),
                            range = 2..30, unit = " dp", enabled = radiusSupported,
                            onValueChange = { radius -> change { it.copy(cornerRadius = radius) } }
                        )
                        if (appearance.cornerRadius != null) {
                            TextButton(onClick = { change { it.copy(cornerRadius = null) } }) { Text(stringResource(R.string.appearance_preset_radius)) }
                        }
                    }
                    SettingsRow(
                        title = stringResource(R.string.appearance_bubble_tails),
                        subtitle = if (appearance.shape.supportsBubbleTails) stringResource(R.string.bubble_show_tails)
                            else stringResource(R.string.bubble_no_tails, stringResource(appearance.shape.labelRes)),
                        icon = Icons.Outlined.ShortText, type = SettingsRowType.TOGGLE, isEnabled = appearance.tails,
                        enabled = appearance.shape.supportsBubbleTails,
                        onToggle = { tails -> change { it.copy(tails = tails) } }, showDivider = false
                    )
                }
            }
            SettingsSectionCard(title = stringResource(R.string.layout), contentPadding = PaddingValues()) {
                SettingsRow(
                    title = stringResource(R.string.appearance_group_messages),
                    subtitle = stringResource(R.string.appearance_group_messages_summary),
                    icon = Icons.Outlined.ShortText, type = SettingsRowType.TOGGLE, isEnabled = appearance.grouping,
                    onToggle = { grouping -> change { it.copy(grouping = grouping) } }
                )
                SettingsRow(
                    title = stringResource(R.string.appearance_bubble_spacing), subtitle = stringResource(R.string.appearance_bubble_spacing_summary),
                    icon = Icons.Outlined.FormatLineSpacing, value = stringResource(appearance.spacing.labelRes),
                    type = SettingsRowType.VALUE,
                    onClick = { showSpacing = true }, showDivider = false
                )
            }
        }
    }

    colorField?.let { field ->
        val colors = appearance.bubbleColors(theme, field.sent, avatarColor)
        val preview = if (field.text) colors.text else colors.background
        val hex = field.read(appearance)
        AccentColorPickerDialog(
            visible = pickerVisible, currentHex = hex ?: themeHex(preview),
            onSelectAccent = { _, value ->
                change { field.set(it, value) }
                pickerVisible = false
            },
            onDismiss = { pickerVisible = false }, colorTitle = stringResource(field.labelRes),
            automaticLabel = stringResource(field.automaticLabelRes), isAutomatic = hex == null,
            onSelectAutomatic = {
                change { field.set(it, null) }
                pickerVisible = false
            }
        )
    }
    BubbleOptionsModal(
        showShape, stringResource(R.string.bubble_shape_title), stringResource(R.string.bubble_shape_summary),
        ChatBubbleShape.entries, appearance.shape, { stringResource(it.labelRes) }, { stringResource(it.descriptionRes) },
        onDismiss = { showShape = false },
        onSelect = { shape -> change { it.copy(shape = shape, cornerRadius = null) } }
    ) { shape ->
        BubbleOptionPreview(appearance.copy(shape = shape, cornerRadius = null), avatarColor)
    }
    BubbleOptionsModal(
        showSpacing, stringResource(R.string.appearance_bubble_spacing), stringResource(R.string.bubble_spacing_summary),
        ChatBubbleSpacing.entries, appearance.spacing, { stringResource(it.labelRes) }, {
            when (it) {
                ChatBubbleSpacing.COMPACT -> stringResource(R.string.bubble_spacing_compact_description)
                ChatBubbleSpacing.DEFAULT -> stringResource(R.string.bubble_spacing_default_description)
                ChatBubbleSpacing.SPACIOUS -> stringResource(R.string.bubble_spacing_spacious_description)
            }
        },
        onDismiss = { showSpacing = false },
        onSelect = { spacing -> change { it.copy(spacing = spacing) } }
    ) { spacing ->
        BubbleOptionPreview(appearance.copy(spacing = spacing), avatarColor, showSpacing = true)
    }
    ActionConfirmDialog(
        visible = confirmReset,
        title = stringResource(R.string.appearance_reset_bubbles_prompt),
        description = stringResource(R.string.appearance_reset_bubbles_summary),
        confirmLabel = stringResource(R.string.common_reset),
        isDestructive = false,
        onConfirm = {
            change { ChatBubbleAppearance() }
            confirmReset = false
        },
        onDismiss = { confirmReset = false }
    )
}

@Composable
internal fun BubbleConversationPreview(
    settings: AppSettings,
    avatarColor: Color?,
    modifier: Modifier = Modifier,
    composer: (@Composable () -> Unit)? = null
) {
    val theme = LocalFlowTheme.current
    val coffee = stringResource(R.string.bubble_preview_coffee)
    val park = stringResource(R.string.bubble_preview_park)
    val agree = stringResource(R.string.bubble_preview_agree)
    val ten = stringResource(R.string.bubble_preview_ten)
    val messages = remember(coffee, park, agree, ten) {
        val now = System.currentTimeMillis()
        listOf(
            Message("sample-1", MessageSender.THEM, coffee, "", now - 180_000),
            Message("sample-2", MessageSender.THEM, park, "", now - 120_000),
            Message("sample-3", MessageSender.ME, agree, "", now - 60_000, status = MessageStatus.SENT),
            Message("sample-4", MessageSender.ME, ten, "", now, status = MessageStatus.DELIVERED)
        )
    }
    val frame = RoundedCornerShape(SettingsDimensions.SectionCardRadius)
    Column(
        modifier.fillMaxWidth().clip(frame)
            .background(if (theme.isWallpaperActive) Color.Transparent else theme.bg)
            .padding(bottom = 6.dp)
    ) {
        ThemedMaterial(Modifier.fillMaxWidth(), allowLiquidGlass = true, glassBackdropWallpaperOnly = true) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ContactAvatar(name = PREVIEW_NAME, size = 30.dp)
                Text(PREVIEW_NAME, color = theme.textPrimary, fontSize = scaledSp(15f), fontWeight = FontWeight.SemiBold)
            }
        }
        messages.forEachIndexed { index, message ->
            MessageBubble(
                message = message, dateFormat = settings.dateFormat, use24HourTime = settings.use24HourTime,
                smartMessaging = false, showLinkPreviews = false, deliveryReportsEnabled = true,
                isSameSenderAsPrev = messages.getOrNull(index - 1)?.sender == message.sender,
                hasFollowingMessageFromSameSender = messages.getOrNull(index + 1)?.sender == message.sender,
                appearance = settings.chatBubbleAppearance, avatarColor = avatarColor, interactive = false,
                bubbleTextSizeSp = settings.bubbleTextSizeSp,
                compactPreview = true
            )
        }
        Text(
            stringResource(R.string.chat_message_delivered), color = theme.textMuted, fontSize = scaledSp(11f),
            modifier = Modifier.align(Alignment.End).padding(horizontal = 16.dp)
        )
        composer?.invoke()
    }
}

private val BubbleColorField.automaticLabelRes: Int
    get() = if (text) R.string.bubble_automatic_contrast else R.string.bubble_theme_default

@Composable
internal fun ColorSettingRow(
    title: String,
    value: String,
    color: Color,
    showDivider: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val theme = LocalFlowTheme.current
    val shape = RoundedCornerShape(6.dp)
    SettingsRow(
        title = title, subtitle = value, showDivider = showDivider, enabled = enabled, onClick = onClick,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        leadingContent = {
            Box(Modifier.size(22.dp).background(color, shape).border(1.dp, theme.border, shape))
        }
    )
}

@Composable
internal fun PreviewSectionHeading(
    expanded: Boolean,
    onToggle: () -> Unit,
    actions: @Composable () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(end = SettingsDimensions.ScreenHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsSectionTitle(stringResource(R.string.appearance_live_preview), Modifier.weight(1f), includeBottomPadding = false)
        actions()
        IconButton(onClick = onToggle) {
            AppIcon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) stringResource(R.string.bubble_collapse_preview) else stringResource(R.string.bubble_expand_preview),
                tint = LocalFlowTheme.current.textSecondary
            )
        }
    }
}

@Composable
internal fun SettingsExpansion(visible: Boolean, content: @Composable () -> Unit) {
    val motion = LocalMotionConfig.current
    AnimatedVisibility(visible, enter = motion.expandEnter(), exit = motion.expandExit()) { content() }
}

@Composable
private fun SliderHeading(text: String) {
    Text(text, color = LocalFlowTheme.current.textPrimary, fontSize = scaledSp(15f), fontWeight = FontWeight.SemiBold)
}

private val ChatBubbleShape.descriptionRes: Int
    get() = when (this) {
        ChatBubbleShape.DEFAULT -> R.string.bubble_shape_default_description
        ChatBubbleShape.CLASSIC -> R.string.bubble_shape_classic_description
        ChatBubbleShape.ROUNDED -> R.string.bubble_shape_rounded_description
        ChatBubbleShape.SOFT -> R.string.bubble_shape_soft_description
        ChatBubbleShape.CAPSULE -> R.string.bubble_shape_capsule_description
        ChatBubbleShape.MINIMAL -> R.string.bubble_shape_minimal_description
        ChatBubbleShape.ASYMMETRIC -> R.string.bubble_shape_asymmetric_description
    }

@Composable
private fun <T> BubbleOptionsModal(
    visible: Boolean,
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    description: @Composable (T) -> String,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
    preview: @Composable (T) -> Unit
) {
    SettingsSelectionModal(visible, title, subtitle, onDismiss = onDismiss) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)
        ) {
            items(options) { option ->
                SettingsSelectionCard(
                    title = label(option), description = description(option), isSelected = option == selected,
                    showSelectedBorder = true, minHeight = SettingsDimensions.ThemeStyleBannerMinHeight,
                    onClick = {
                        onSelect(option)
                        onDismiss()
                    },
                    trailingContent = { preview(option) }
                )
            }
        }
    }
}

@Composable
private fun BubbleOptionPreview(
    appearance: ChatBubbleAppearance,
    avatarColor: Color?,
    modifier: Modifier = Modifier,
    showSpacing: Boolean = false
) {
    val theme = LocalFlowTheme.current
    val received = appearance.bubbleColors(theme, sent = false, avatarColor = avatarColor)
    val sent = appearance.bubbleColors(theme, sent = true, avatarColor = avatarColor)
    val receivedShape = appearance.bubbleShape(sent = false, grouped = false)
    val sentShape = appearance.bubbleShape(sent = true, grouped = false)
    if (showSpacing) {
        val gap = (5 + 2 * appearance.spacing.bubbleSpacingOffset).dp
        Column(
            modifier.size(width = 88.dp, height = 78.dp),
            verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically)
        ) {
            Box(Modifier.size(55.dp, 17.dp).background(received.background, receivedShape))
            Box(Modifier.align(Alignment.End).size(52.dp, 17.dp).background(sent.background, sentShape))
            Box(Modifier.size(60.dp, 17.dp).background(received.background, receivedShape))
        }
    } else {
        Box(modifier.size(width = 88.dp, height = 78.dp)) {
            Box(
                Modifier.align(Alignment.TopStart).size(50.dp)
                    .background(received.background, receivedShape)
                    .border(1.dp, received.text.copy(alpha = 0.24f), receivedShape)
            )
            Box(
                Modifier.align(Alignment.BottomEnd).size(50.dp)
                    .background(sent.background, sentShape)
                    .border(1.dp, sent.text.copy(alpha = 0.24f), sentShape)
            )
        }
    }
}
