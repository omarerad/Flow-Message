package com.flowmessage.ui.screens.settings

import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import com.flowmessage.ui.theme.catalogGlassSurface


import com.flowmessage.data.model.HapticAction
import com.flowmessage.ui.components.LocalInteractionFeedback

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.components.AdaptiveGlassHeader
import com.flowmessage.ui.components.ChatHeaderBottomPadding
import com.flowmessage.ui.components.ChatHeaderTopPadding
import com.flowmessage.ui.components.MaterialVariant
import com.flowmessage.ui.components.SettingsHeader
import com.flowmessage.ui.components.ThemedMaterial
import com.flowmessage.ui.components.fadeTimelineUnderAdaptiveGlass
import com.flowmessage.ui.components.headerHazeSource
import com.flowmessage.ui.components.settingsHeaderRowHeight
import com.flowmessage.ui.theme.glassModalForeground
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.accentForeground
import com.flowmessage.ui.theme.glassAwareScrimAlpha
import com.flowmessage.ui.theme.LocalHazeState
import com.flowmessage.ui.theme.clearModalBackdropRegion
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.LocalLiquidGlassStyle
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.OverlaySheet
import com.flowmessage.ui.theme.OverlayScrim
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.flowmessage.ui.theme.MotionSprings
import com.flowmessage.ui.theme.scaledSp

object SettingsDimensions {
    val ScreenHorizontalPadding = 16.dp
    val SectionTitleBottomPadding = 10.dp
    val BetweenSectionsSpacing = 24.dp
    val BetweenCardsSpacing = 10.dp
    val SectionCardRadius = 18.dp
    val BannerCardRadius = 16.dp
    val ModalOptionCardRadius = 14.dp
    val ThemeStyleBannerMinHeight = 104.dp
    val CompactBannerHeight = 104.dp
    val ModalOptionMinHeight = 68.dp
    val ModalListItemSpacing = 8.dp
    val ModalHorizontalPadding = 20.dp
}

/** Add the supplied top padding inside the scroll viewport so rows can move under the header. */
@Composable
internal fun SettingsPageLayout(
    title: String,
    onBack: () -> Unit,
    titleMaxLines: Int = 1,
    rightAction: (@Composable RowScope.() -> Unit)? = null,
    showHeader: Boolean = true,
    headerBottomPadding: Dp = ChatHeaderBottomPadding,
    content: @Composable (headerPadding: Dp) -> Unit
) {
    val backdropKey = remember { Any() }
    val statusBars = WindowInsets.statusBars.only(WindowInsetsSides.Top)
    val headerPadding = if (showHeader) {
        statusBars.asPaddingValues().calculateTopPadding() +
            ChatHeaderTopPadding + settingsHeaderRowHeight(titleMaxLines, useChatDimensions = true) +
            headerBottomPadding
    } else 0.dp
    val backdropSource = if (showHeader) {
        Modifier.fadeTimelineUnderAdaptiveGlass(headerPadding)
            .headerHazeSource(key = backdropKey)
    } else Modifier
    Box(Modifier.fillMaxSize()) {
        // Keep the viewport edge above the fade so scrolling rows can pass through it smoothly.
        Box(
            Modifier.fillMaxSize()
                .clipToBounds()
                .then(backdropSource)
                .then(if (showHeader) Modifier.consumeWindowInsets(statusBars) else Modifier)
        ) {
            content(headerPadding)
        }
        if (showHeader) {
            AdaptiveGlassHeader(
                timelineSource = backdropKey,
                modifier = Modifier.fillMaxWidth().height(headerPadding)
            )
            SettingsHeader(
                title = title,
                onBack = onBack,
                rightAction = rightAction,
                drawBackground = false,
                useChatDimensions = true,
                titleMaxLines = titleMaxLines,
                titleSize = 18f,
                chatBottomPadding = headerBottomPadding
            )
        }
    }
}

@Composable
fun SettingsSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    includeBottomPadding: Boolean = true
) {
    val theme = LocalFlowTheme.current
    Row(
        modifier = modifier.padding(
            start = 22.dp,
            end = 22.dp,
            bottom = if (includeBottomPadding) SettingsDimensions.SectionTitleBottomPadding else 0.dp
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (iconTint == Color.Unspecified) theme.textSecondary else iconTint,
                modifier = Modifier.padding(end = 6.dp).size(15.dp))
        }
        Text(
            text = title,
            color = theme.textSecondary,
            fontSize = scaledSp(13.5f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(SettingsDimensions.SectionCardRadius),
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalFlowTheme.current
    val glass = catalogGlassSurface(shape = shape, scrollContainer = true)
    val cardBg = theme.collectionColors?.card ?: if (theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO) {
        if (theme.isDark) Color.White.copy(alpha = 0.045f) else Color.Black.copy(alpha = 0.03f)
    } else if (theme.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.Black.copy(alpha = 0.045f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .then(glass ?: Modifier.clip(shape).background(cardBg))
            .padding(contentPadding)
    ) {
        content()
    }
}

@Composable
fun SettingsSectionCard(
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsSectionTitle(title = title, icon = icon, iconTint = iconTint)
        SettingsGroupCard(contentPadding = contentPadding, content = content)
    }
}

@Composable
fun SettingsBannerCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bannerColor: Color? = null,
    bannerTextColor: Color? = null,
    bannerSecondaryTextColor: Color? = null,
    hugeIcon: Int = 0,
    trailingIconTint: Color = Color.White.copy(alpha = 0.85f),
    fadePreview: Boolean = true,
    switchChecked: Boolean? = null,
    previewContent: @Composable () -> Unit
) {
    val theme = LocalFlowTheme.current
    val shape = RoundedCornerShape(SettingsDimensions.BannerCardRadius)
    val baseSolidColor = bannerColor ?: theme.surfaceSolid
    val primaryText = bannerTextColor ?: theme.textPrimary
    val secondaryText = bannerSecondaryTextColor ?: theme.textSecondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SettingsDimensions.ThemeStyleBannerMinHeight)
            .clip(shape)
            .background(baseSolidColor)
            .clickable(onClick = onClick)
    ) {
        // Preview artwork fills full banner behind the left-to-right gradient (no vertical seam)
        Box(
            modifier = Modifier.matchParentSize(),
            contentAlignment = Alignment.CenterEnd
        ) {
            previewContent()
        }

        // Left-to-right gradient: solid theme color on left -> softly reveals artwork on right
        if (fadePreview) Box(
            modifier = Modifier
                .matchParentSize()
                .background(settingsBannerFade(baseSolidColor))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = if (switchChecked == null) 96.dp else SettingsDimensions.ModalListItemSpacing)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(contentDescription = null, tint = primaryText,
                        modifier = Modifier.padding(end = 7.dp).size(17.dp), hugeIcon = hugeIcon)
                    Text(
                        text = title,
                        color = primaryText,
                        fontSize = scaledSp(17f),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = secondaryText,
                    fontSize = scaledSp(12.5f),
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (switchChecked != null) com.flowmessage.ui.components.StyledSwitch(switchChecked, { onClick() })
            else Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = trailingIconTint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

internal fun settingsBannerFade(baseColor: Color) = Brush.horizontalGradient(
    0.0f to baseColor,
    0.34f to baseColor,
    0.66f to baseColor.copy(alpha = 0.40f),
    1.0f to Color.Transparent
)

private val selectionCardHorizontalPadding = 16.dp
private val selectionCardVerticalPadding = 12.dp
private val selectionCardLeadingGap = 12.dp
private val selectionCardTextEndPadding = 4.dp
private val selectionCardDescriptionGap = 3.dp
private val selectionCardIndicatorSize = 20.dp
private val selectionCardTitleSize = 15.sp
private val selectionCardDescriptionSize = 12.sp
private val selectionCardDescriptionLineHeight = 16.sp

@Composable
internal fun rememberSelectionCardHeight(
    width: Dp,
    labels: List<Pair<String, String>>,
    leadingIconSize: Dp?,
    titleMaxLines: Int,
    descriptionMaxLines: Int
): Dp {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val textStyle = LocalTextStyle.current
    return remember(width, labels, leadingIconSize, titleMaxLines, descriptionMaxLines, density, textMeasurer, textStyle) {
        with(density) {
            val leadingSize = (leadingIconSize ?: selectionCardIndicatorSize).roundToPx()
            val textWidth = width.roundToPx() - 2 * selectionCardHorizontalPadding.roundToPx() -
                leadingSize - selectionCardLeadingGap.roundToPx() - selectionCardTextEndPadding.roundToPx()
            val constraints = Constraints(maxWidth = textWidth.coerceAtLeast(0))
            val titleStyle = textStyle.copy(fontSize = selectionCardTitleSize, fontWeight = FontWeight.Bold)
            val descriptionStyle = textStyle.copy(
                fontSize = selectionCardDescriptionSize,
                lineHeight = selectionCardDescriptionLineHeight
            )
            val tallestText = labels.maxOfOrNull { (title, description) ->
                val titleHeight = textMeasurer.measure(title, titleStyle, TextOverflow.Ellipsis,
                    maxLines = titleMaxLines, constraints = constraints).size.height
                if (description.isBlank()) titleHeight else {
                    val descriptionHeight = textMeasurer.measure(description, descriptionStyle, TextOverflow.Ellipsis,
                        maxLines = descriptionMaxLines, constraints = constraints).size.height
                    titleHeight + selectionCardDescriptionGap.roundToPx() + descriptionHeight
                }
            } ?: 0
            val height = maxOf(tallestText, leadingSize) + 2 * selectionCardVerticalPadding.roundToPx()
            maxOf(SettingsDimensions.ModalOptionMinHeight, height.toDp())
        }
    }
}

@Composable
internal fun modalOptionBackground(readableGlass: Boolean = false): Color {
    val theme = LocalFlowTheme.current
    return when {
        readableGlass && LocalGlassTier.current != GlassTier.OFF &&
            LocalLiquidGlassStyle.current == LiquidGlassStyle.CLEAR ->
            lerp(theme.surfaceSolid, theme.textPrimary, 0.05f).copy(alpha = 0.82f)
        theme.style == SurfaceStyle.SOLID || theme.style == SurfaceStyle.RETRO ->
            if (theme.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f)
        theme.isDark -> Color.White.copy(alpha = 0.09f)
        else -> Color.Black.copy(alpha = 0.05f)
    }
}

@Composable
internal fun SettingsModalActionCard(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    onClick: () -> Unit
) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SettingsDimensions.ModalOptionMinHeight)
            .clip(RoundedCornerShape(SettingsDimensions.ModalOptionCardRadius))
            .background(modalOptionBackground())
            .clickable(role = Role.Button) {
                feedback?.feedback(HapticAction.BUTTON_TAP)
                onClick()
            }
            .padding(horizontal = selectionCardHorizontalPadding, vertical = selectionCardVerticalPadding),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (description == null) {
                Text(title, color = theme.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            } else {
                Text(
                    title,
                    color = theme.textPrimary,
                    fontSize = selectionCardTitleSize,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(selectionCardDescriptionGap))
                Text(
                    description,
                    color = theme.textSecondary,
                    fontSize = selectionCardDescriptionSize,
                    lineHeight = selectionCardDescriptionLineHeight,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun SettingsSelectionCard(
    title: String,
    description: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    swatches: List<Color> = emptyList(),
    bannerColor: Color? = null,
    bannerTextColor: Color? = null,
    bannerSecondaryTextColor: Color? = null,
    descriptionFontFamily: FontFamily? = null,
    hasPreview: Boolean = false,
    unselectedBackground: Color? = null,
    showSelectedBorder: Boolean = false,
    minHeight: Dp = SettingsDimensions.ModalOptionMinHeight,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
    titleMaxLines: Int = 1,
    descriptionMaxLines: Int = 2,
    badge: String? = null,
    actionButton: Boolean = false,
    previewContent: @Composable BoxScope.() -> Unit = {}
) {
    val theme = LocalFlowTheme.current
    val feedback = LocalInteractionFeedback.current
    val select = {
        feedback?.feedback(if (actionButton) HapticAction.BUTTON_TAP else HapticAction.RADIO_SELECTION)
        onClick()
    }
    val cardShape = RoundedCornerShape(SettingsDimensions.ModalOptionCardRadius)
    val neutralCardBg = modalOptionBackground(readableGlass = showSelectedBorder)
    val baseSolidBg = when {
        bannerColor != null && isSelected -> lerp(bannerColor, theme.accent, 0.08f)
        bannerColor != null -> bannerColor
        isSelected -> lerp(theme.surfaceSolid, theme.accent, 0.14f)
        else -> unselectedBackground ?: neutralCardBg
    }
    val primaryText = bannerTextColor ?: theme.textPrimary
    val secondaryText = bannerSecondaryTextColor ?: theme.textSecondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(cardShape)
            .background(baseSolidBg)
            .then(
                if (showSelectedBorder && isSelected) Modifier.border(1.dp, theme.accent, cardShape)
                else Modifier
            )
            .then(
                if (actionButton) {
                    Modifier.clickable(role = Role.Button, onClick = select)
                } else if (showSelectedBorder) {
                    Modifier.selectable(selected = isSelected, role = Role.RadioButton, onClick = select)
                } else {
                    Modifier.clickable(onClick = select)
                }
            )
    ) {
        if (hasPreview) {
            Box(
                modifier = Modifier.matchParentSize(),
                contentAlignment = Alignment.CenterEnd
            ) {
                previewContent()
            }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(settingsBannerFade(baseSolidBg))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
                .padding(horizontal = selectionCardHorizontalPadding, vertical = selectionCardVerticalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingContent != null) leadingContent() else SettingsSelectionIndicator(isSelected, secondaryText)

            Spacer(modifier = Modifier.width(selectionCardLeadingGap))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = when {
                        trailingContent != null -> 12.dp
                        hasPreview -> 104.dp
                        else -> selectionCardTextEndPadding
                    })
            ) {
                Text(
                    text = title,
                    color = primaryText,
                    fontSize = selectionCardTitleSize,
                    fontWeight = FontWeight.Bold,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
                if (description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(selectionCardDescriptionGap))
                    Text(
                        text = description,
                        color = secondaryText,
                        fontFamily = descriptionFontFamily,
                        fontSize = selectionCardDescriptionSize,
                        lineHeight = selectionCardDescriptionLineHeight,
                        maxLines = descriptionMaxLines,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (badge != null) {
                    Text(
                        text = badge,
                        color = theme.accentForeground,
                        fontSize = scaledSp(10f),
                        modifier = Modifier.padding(top = 4.dp)
                            .background(theme.accent.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                if (swatches.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        swatches.forEach { swatch ->
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(0.75.dp, theme.border, CircleShape)
                            )
                        }
                    }
                }
            }

            if (trailingContent != null) {
                trailingContent()
            }
        }
    }
}

@Composable
internal fun SettingsSelectionIndicator(isSelected: Boolean, secondaryText: Color) {
    val theme = LocalFlowTheme.current
    if (isSelected) {
        Box(
            modifier = Modifier
                .size(selectionCardIndicatorSize)
                .clip(CircleShape)
                .background(theme.accent),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(theme.accentText)
            )
        }
    } else {
        Box(
            modifier = Modifier
                .size(selectionCardIndicatorSize)
                .clip(CircleShape)
                .border(1.5.dp, secondaryText.copy(alpha = 0.7f), CircleShape)
        )
    }
}

@Composable
fun SettingsSelectionModal(
    visible: Boolean,
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    maxSheetHeight: Dp = 680.dp,
    onDismiss: () -> Unit,
    topContent: (@Composable ColumnScope.() -> Unit)? = null,
    avoidKeyboard: Boolean = false,
    onNavigateBack: (() -> Unit)? = null,
    fixedHeight: Boolean = false,
    dismissOnHandleDrag: Boolean = false,
    readableSurface: Boolean = false,
    drawShadow: Boolean = true,
    bottomContent: (@Composable () -> Unit)? = null,
    onHidden: (() -> Unit)? = null,
    respectStatusBar: Boolean = false,
    isolateBackdrop: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val theme = LocalFlowTheme.current
    val scrimAlpha = glassAwareScrimAlpha(0.48f)
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible
    val overlayTransition = rememberTransition(transitionState)
    val hidden = transitionState.isIdle && !transitionState.targetState
    if (onHidden != null) LaunchedEffect(hidden) { if (hidden) onHidden() }
    if (hidden) return

    BackHandler(enabled = transitionState.targetState, onBack = onNavigateBack ?: onDismiss)

    val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(92f),
        contentAlignment = Alignment.BottomCenter
    ) {
        overlayTransition.OverlayScrim(Color.Black.copy(alpha = scrimAlpha), onDismiss, sheet = true)

        overlayTransition.OverlaySheet(
            modifier = Modifier
                .then(if (respectStatusBar) Modifier.padding(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()) else Modifier)
                .then(if (avoidKeyboard) Modifier.imePadding() else Modifier)
        ) {
            var dragOffset by remember { mutableFloatStateOf(0f) }
            var settleDrag by remember { mutableStateOf<Job?>(null) }
            val scope = rememberCoroutineScope()
            val motion = LocalMotionConfig.current
            val dismissDistance = with(LocalDensity.current) { 56.dp.toPx() }
            LaunchedEffect(visible) {
                settleDrag?.cancel()
                if (visible) dragOffset = 0f
            }
            val haze = LocalHazeState.current
            val backdrop = if (isolateBackdrop && haze != null) {
                clearModalBackdropRegion(sheetShape, haze)
            } else Modifier
            ThemedMaterial(
                variant = MaterialVariant.MODAL,
                glassSheet = true,
                drawShadow = drawShadow,
                shape = sheetShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationY = dragOffset }
                    .then(backdrop)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (readableSurface) Modifier.background((theme.collectionColors?.modal ?: theme.surfaceSolid).copy(alpha = 1f), sheetShape) else Modifier)
                        .then(
                            if (fixedHeight) Modifier.height(maxSheetHeight)
                            else Modifier.heightIn(max = maxSheetHeight)
                        )
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (dismissOnHandleDrag) Modifier.draggable(
                                    state = rememberDraggableState { delta ->
                                        dragOffset = (dragOffset + delta).coerceAtLeast(0f)
                                    },
                                    orientation = Orientation.Vertical,
                                    enabled = visible,
                                    onDragStarted = { settleDrag?.cancel() },
                                    onDragStopped = {
                                        if (visible) {
                                            if (dragOffset >= dismissDistance) {
                                                onDismiss()
                                            } else {
                                                settleDrag = scope.launch {
                                                    animate(
                                                        initialValue = dragOffset,
                                                        targetValue = 0f,
                                                        animationSpec = motion.spatial(MotionSprings.settle())
                                                    ) { value, _ -> dragOffset = value }
                                                }
                                            }
                                        }
                                    }
                                ) else Modifier
                            )
                            .padding(top = 12.dp, bottom = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(theme.textMuted.copy(alpha = 0.45f))
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = SettingsDimensions.ModalHorizontalPadding,
                                end = SettingsDimensions.ModalHorizontalPadding,
                                top = 4.dp,
                                bottom = 16.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onNavigateBack != null) {
                            IconButton(onClick = onNavigateBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.NavigateBefore,
                                    contentDescription = stringResource(R.string.back),
                                    tint = glassModalForeground(theme.textPrimary)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = title,
                                color = glassModalForeground(theme.textPrimary),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (subtitle.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = subtitle,
                                    color = glassModalForeground(theme.textSecondary),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }

                    if (topContent != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SettingsDimensions.ModalHorizontalPadding)
                                .padding(bottom = 16.dp)
                        ) {
                            topContent()
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().then(
                            if (fixedHeight || bottomContent != null) Modifier.weight(1f, fill = fixedHeight)
                            else Modifier
                        )
                    ) {
                        content()
                    }
                    bottomContent?.invoke()
                }
            }
        }
    }
}
