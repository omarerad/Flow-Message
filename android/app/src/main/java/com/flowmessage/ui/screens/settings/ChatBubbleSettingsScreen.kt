package com.flowmessage.ui.screens.settings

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

private enum class BubbleColorField(val label: String, val sent: Boolean, val text: Boolean) {
    SENT_BACKGROUND("Sent bubble color", true, false),
    SENT_TEXT("Sent text color", true, true),
    RECEIVED_BACKGROUND("Received bubble color", false, false),
    RECEIVED_TEXT("Received text color", false, true);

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

    SettingsPageLayout(title = "Chat bubble style", onBack = onBack) { headerPadding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = headerPadding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .navigationBarsPadding().padding(bottom = SettingsDimensions.BetweenSectionsSpacing),
            verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenSectionsSpacing)
        ) {
            Column {
                PreviewSectionHeading(previewExpanded, { previewExpanded = !previewExpanded }) {
                    TextButton(onClick = { confirmReset = true }, enabled = appearance != ChatBubbleAppearance()) {
                        Text("Reset all")
                    }
                }
                SettingsExpansion(previewExpanded) {
                    BubbleConversationPreview(settings, avatarColor, Modifier.padding(horizontal = SettingsDimensions.ScreenHorizontalPadding))
                }
            }
            SettingsSectionCard(title = "Colors", contentPadding = PaddingValues()) {
                SettingsRow(
                    title = "Use contact avatar colors",
                    subtitle = "Adapt message bubble colors to the contact’s avatar.",
                    icon = Icons.Outlined.Person, type = SettingsRowType.TOGGLE,
                    isEnabled = appearance.useAvatarColors,
                    onToggle = { enabled -> change { it.copy(useAvatarColors = enabled) } }
                )
                if (appearance.useAvatarColors) {
                    Text(
                        "Manual colors are saved while avatar colors are active.",
                        color = theme.textSecondary, fontSize = scaledSp(13f),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                }
                BubbleColorField.entries.forEach { field ->
                    val colors = appearance.bubbleColors(theme, field.sent, avatarColor)
                    ColorSettingRow(
                        title = field.label,
                        value = if (appearance.useAvatarColors) "Contact avatar" else field.read(appearance) ?: field.automaticLabel,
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
                            "This text color has low contrast. Using automatic contrast.",
                            color = theme.warningColor, fontSize = scaledSp(12f),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                    }
                }
                if (theme.supportsBubbleOpacity) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SliderHeading("Bubble opacity")
                        SettingsStepSlider(
                            label = "Bubble opacity", value = appearance.opacity.coerceIn(65, 100),
                            range = 65..100, unit = "%", onValueChange = { opacity -> change { it.copy(opacity = opacity) } }
                        )
                        if (appearance.opacity != 100) {
                            TextButton(onClick = { change { it.copy(opacity = 100) } }) { Text("Reset opacity") }
                        }
                    }
                }
            }
            Column {
                SettingsSectionTitle("Bubble shape")
                SettingsBannerCard(
                    title = appearance.shape.label, subtitle = appearance.shape.description,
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
                        SliderHeading("Corner radius")
                        if (!radiusSupported) {
                            Text(
                                "Use the preset radius for fully rounded capsule ends.",
                                color = theme.textSecondary, fontSize = scaledSp(13f)
                            )
                        }
                        SettingsStepSlider(
                            label = "Corner radius",
                            value = (appearance.cornerRadius ?: appearance.shape.presetRadius).coerceIn(2, 30),
                            range = 2..30, unit = " dp", enabled = radiusSupported,
                            onValueChange = { radius -> change { it.copy(cornerRadius = radius) } }
                        )
                        if (appearance.cornerRadius != null) {
                            TextButton(onClick = { change { it.copy(cornerRadius = null) } }) { Text("Use preset radius") }
                        }
                    }
                    SettingsRow(
                        title = "Message bubble tails",
                        subtitle = if (appearance.shape.supportsBubbleTails) "Show speech-bubble tails on supported shapes."
                            else "${appearance.shape.label} does not support tails.",
                        icon = Icons.Outlined.ShortText, type = SettingsRowType.TOGGLE, isEnabled = appearance.tails,
                        enabled = appearance.shape.supportsBubbleTails,
                        onToggle = { tails -> change { it.copy(tails = tails) } }, showDivider = false
                    )
                }
            }
            SettingsSectionCard(title = "Layout", contentPadding = PaddingValues()) {
                SettingsRow(
                    title = "Group consecutive messages",
                    subtitle = "Keep messages from the same sender closer together.",
                    icon = Icons.Outlined.ShortText, type = SettingsRowType.TOGGLE, isEnabled = appearance.grouping,
                    onToggle = { grouping -> change { it.copy(grouping = grouping) } }
                )
                SettingsRow(
                    title = "Bubble spacing", subtitle = "Adjust the space between messages.",
                    icon = Icons.Outlined.FormatLineSpacing, value = appearance.spacing.label,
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
            onDismiss = { pickerVisible = false }, colorTitle = field.label,
            automaticLabel = field.automaticLabel, isAutomatic = hex == null,
            onSelectAutomatic = {
                change { field.set(it, null) }
                pickerVisible = false
            }
        )
    }
    BubbleOptionsModal(
        showShape, "Bubble shape", "Choose the appearance of your message bubbles.",
        ChatBubbleShape.entries, appearance.shape, { it.label }, { it.description },
        onDismiss = { showShape = false },
        onSelect = { shape -> change { it.copy(shape = shape, cornerRadius = null) } }
    ) { shape ->
        BubbleOptionPreview(appearance.copy(shape = shape, cornerRadius = null), avatarColor)
    }
    BubbleOptionsModal(
        showSpacing, "Bubble spacing", "Choose how much space appears between messages.",
        ChatBubbleSpacing.entries, appearance.spacing, { it.label }, {
            when (it) {
                ChatBubbleSpacing.COMPACT -> "Keep messages closer together."
                ChatBubbleSpacing.DEFAULT -> "Balanced message spacing."
                ChatBubbleSpacing.SPACIOUS -> "More room between messages."
            }
        },
        onDismiss = { showSpacing = false },
        onSelect = { spacing -> change { it.copy(spacing = spacing) } }
    ) { spacing ->
        BubbleOptionPreview(appearance.copy(spacing = spacing), avatarColor, showSpacing = true)
    }
    ActionConfirmDialog(
        visible = confirmReset,
        title = "Reset chat bubbles?",
        description = "Restore the default colors, shape and spacing.",
        confirmLabel = "Reset",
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
    val messages = remember {
        val now = System.currentTimeMillis()
        listOf(
            Message("sample-1", MessageSender.THEM, "Still up for coffee?", "", now - 180_000),
            Message("sample-2", MessageSender.THEM, "I found a place near the park.", "", now - 120_000),
            Message("sample-3", MessageSender.ME, "Sounds good!", "", now - 60_000, status = MessageStatus.SENT),
            Message("sample-4", MessageSender.ME, "See you at ten.", "", now, status = MessageStatus.DELIVERED)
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
                compactPreview = true
            )
        }
        Text(
            "Delivered", color = theme.textMuted, fontSize = scaledSp(11f),
            modifier = Modifier.align(Alignment.End).padding(horizontal = 16.dp)
        )
        composer?.invoke()
    }
}

private val BubbleColorField.automaticLabel: String
    get() = if (text) "Automatic contrast" else "Theme default"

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
        SettingsSectionTitle("Live preview", Modifier.weight(1f), includeBottomPadding = false)
        actions()
        IconButton(onClick = onToggle) {
            AppIcon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Collapse live preview" else "Expand live preview",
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

private val ChatBubbleShape.description: String
    get() = when (this) {
        ChatBubbleShape.DEFAULT -> "FlowMessage’s original bubbles."
        ChatBubbleShape.CLASSIC -> "Traditional messaging bubbles."
        ChatBubbleShape.ROUNDED -> "Evenly rounded corners."
        ChatBubbleShape.SOFT -> "Extra-rounded corners."
        ChatBubbleShape.CAPSULE -> "Fully rounded ends."
        ChatBubbleShape.MINIMAL -> "Small, understated corners."
        ChatBubbleShape.ASYMMETRIC -> "One tighter lower corner."
    }

@Composable
private fun <T> BubbleOptionsModal(
    visible: Boolean,
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    description: (T) -> String,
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
