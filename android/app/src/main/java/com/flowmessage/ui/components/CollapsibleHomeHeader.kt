package com.flowmessage.ui.components

import androidx.compose.ui.res.stringResource
import com.flowmessage.data.model.HapticAction

import com.flowmessage.ui.theme.revealExit
import com.flowmessage.ui.theme.revealEnter
import com.flowmessage.ui.theme.contentSwap
import com.flowmessage.ui.theme.LocalMotionConfig
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Search
import com.flowmessage.ui.icons.AppIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.flowmessage.R
import com.flowmessage.data.model.HomeHeaderLayout
import com.flowmessage.data.model.HomeMessageFilter
import com.flowmessage.data.model.LiquidGlassStyle
import com.flowmessage.data.model.SurfaceStyle
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.GlassTier
import com.flowmessage.ui.theme.LocalGlassTier
import com.flowmessage.ui.theme.LocalLiquidGlassStyle
import com.flowmessage.ui.theme.liquidGlass
import com.flowmessage.ui.theme.MotionSprings
import com.flowmessage.ui.theme.onComposeSurface
import com.flowmessage.ui.theme.opaqueHeaderBackground
import com.flowmessage.ui.theme.readableAccentText
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val MANAGE_TABS_HOLD_MILLIS = 350L

val HEADER_COLLAPSED_HEIGHT: Dp = 56.dp
val REGULAR_HEADER_HEIGHT: Dp = 224.dp
val EXPANDED_HEADER_HEIGHT: Dp = 304.dp
val REGULAR_COLLAPSE_DISTANCE: Dp = REGULAR_HEADER_HEIGHT - HEADER_COLLAPSED_HEIGHT // 168.dp
val EXPANDED_COLLAPSE_DISTANCE: Dp = EXPANDED_HEADER_HEIGHT - HEADER_COLLAPSED_HEIGHT // 248.dp

/**
 * Derives a smooth 0f..1f header collapse progress from a LazyListState.
 */
@Composable
fun rememberHomeHeaderCollapseProgress(
    listState: LazyListState,
    headerLayout: HomeHeaderLayout
): State<Float> {
    val density = LocalDensity.current
    val collapseDistancePx = with(density) {
        (if (headerLayout == HomeHeaderLayout.EXPANDED) EXPANDED_COLLAPSE_DISTANCE else REGULAR_COLLAPSE_DISTANCE).toPx()
    }
    return remember(listState, collapseDistancePx) {
        derivedStateOf {
            if (collapseDistancePx <= 0f) return@derivedStateOf 0f
            val offsetPx = if (listState.firstVisibleItemIndex > 0) {
                collapseDistancePx
            } else {
                listState.firstVisibleItemScrollOffset.toFloat()
            }
            (offsetPx / collapseDistancePx).coerceIn(0f, 1f)
        }
    }
}

@Composable
fun CollapsibleHomeHeader(
    headerLayout: HomeHeaderLayout,
    collapseProgress: State<Float>,
    unreadCount: Int,
    isSelectionMode: Boolean,
    selectedCount: Int,
    searchLauncher: @Composable (enabled: Boolean) -> Unit,
    activeFilter: HomeMessageFilter,
    tabs: List<HomeMessageFilter>,
    onSelectFilter: (HomeMessageFilter) -> Unit,
    onManageTabs: () -> Unit,
    onCancelSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onArchiveSelected: (() -> Unit)? = null,
    onBlockSelected: (() -> Unit)? = null,
    onMarkReadSelected: () -> Unit,
    onMarkAllAsRead: () -> Unit,
    onOpenOverflow: (Rect?) -> Unit,
    onMarkAllAsReadLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    manageTabsTarget: (HomeMessageFilter) -> Modifier = { Modifier }
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val interactionFeedback = LocalInteractionFeedback.current
    val density = LocalDensity.current
    val tabsScrollState = rememberScrollState()
    val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    if (isSelectionMode) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .zIndex(10f)
        ) {
            HeaderGradientBackdrop(
                modifier = Modifier.fillMaxWidth().height(statusBarTopDp + HEADER_COLLAPSED_HEIGHT + 26.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(HEADER_COLLAPSED_HEIGHT)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCancelSelection) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.cancel_selection),
                        tint = theme.textPrimary
                    )
                }
                Text(
                    text = "$selectedCount selected",
                    color = theme.textPrimary,
                    fontSize = scaledSp(16f),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = onSelectAll) {
                    Icon(
                        imageVector = Icons.Outlined.CheckBox,
                        contentDescription = stringResource(R.string.select_all),
                        tint = theme.textPrimary
                    )
                }
                IconButton(onClick = onMarkReadSelected) {
                    Icon(
                        imageVector = Icons.Outlined.DoneAll,
                        contentDescription = stringResource(R.string.read_selected),
                        tint = theme.textPrimary
                    )
                }
                if (onArchiveSelected != null) {
                    IconButton(onClick = onArchiveSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Archive,
                            contentDescription = stringResource(R.string.archive_selected),
                            tint = theme.textPrimary
                        )
                    }
                }
                if (onBlockSelected != null) {
                    IconButton(onClick = onBlockSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Block,
                            contentDescription = stringResource(R.string.blocking_block),
                            tint = theme.textPrimary
                        )
                    }
                }
                IconButton(onClick = onDeleteSelected) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.delete_selected),
                        tint = theme.dangerColor
                    )
                }
            }
        }
        return
    }

    val p = collapseProgress.value
    val isExpandedLayout = headerLayout == HomeHeaderLayout.EXPANDED
    val initialHeightDp = if (isExpandedLayout) EXPANDED_HEADER_HEIGHT else REGULAR_HEADER_HEIGHT
    val largeTitleTopDp = if (isExpandedLayout) 148.dp else 72.dp
    val titleTravelDp = if (isExpandedLayout) 131.dp else 55.dp
    val searchBarTopDp = if (isExpandedLayout) 202.dp else 124.dp

    val topInsetPx = with(density) { statusBarTopDp.toPx() }
    val currentHeightDp = androidx.compose.ui.unit.lerp(initialHeightDp, HEADER_COLLAPSED_HEIGHT, p)
    val titleTravelPx = with(density) { titleTravelDp.toPx() }
    val titleTranslateYPx = -titleTravelPx * p
    val titleScale = 1f - (1f - 0.53f) * p

    val searchProgress = (p / 0.35f).coerceIn(0f, 1f)
    val clearSearch = LocalGlassTier.current == GlassTier.REFRACTION &&
        LocalLiquidGlassStyle.current == LiquidGlassStyle.CLEAR
    // Let the first row pass under the lens before search leaves the header.
    val searchAlpha = if (clearSearch) 1f - ((p - 0.74f) / 0.24f).coerceIn(0f, 1f) else 1f - searchProgress
    val searchTranslateYPx = with(density) { (-20).dp.toPx() * searchProgress }
    val searchCollapseFraction = ((p - 0.35f) / 0.20f).coerceIn(0f, 1f)
    val filterWrapper = 88.dp * (1f - searchCollapseFraction)
    val searchWrapperHeightDp = if (clearSearch && searchAlpha > 0f) maxOf(44.dp, filterWrapper) else filterWrapper
    val contentHeight = if (clearSearch && searchAlpha > 0f) {
        maxOf(currentHeightDp, searchBarTopDp + 44.dp)
    } else currentHeightDp

    var overflowBounds by remember { mutableStateOf<Rect?>(null) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(10f)
    ) {
        AdaptiveGlassHeader(
            timelineSource = HOME_TIMELINE_BACKDROP,
            modifier = Modifier
                .fillMaxWidth()
                .height(statusBarTopDp + HEADER_COLLAPSED_HEIGHT + HomeHeaderGlassFadeHeight),
            intensity = homeHeaderGlassStrength(p)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(contentHeight)
                .clipToBounds()
        ) {
        // Top Bar (56dp): right-aligned action icons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HEADER_COLLAPSED_HEIGHT)
                .padding(horizontal = 12.dp)
                .zIndex(20f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        role = Role.Button,
                        onLongClickLabel = "Show action hint",
                        onLongClick = onMarkAllAsReadLongPress,
                        onClick = onMarkAllAsRead
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.DoneAll,
                    contentDescription = stringResource(R.string.read_all),
                    tint = theme.textPrimary,
                    modifier = Modifier.size(21.dp),
                    hugeIcon = R.drawable.ic_home_mark_all_read
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .onGloballyPositioned { coords -> overflowBounds = coords.boundsInWindow() }
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        interactionFeedback?.feedback(HapticAction.OPEN_DROPDOWN)
                        onOpenOverflow(overflowBounds)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.more_options),
                    tint = theme.textPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        // Collapsed-only "Messaging" -> "X Unread messages" (after 4s) -> "Messaging" (after 18s),
        // immediately and smoothly reverting to "Messaging" if scrolled back to top.
        var showUnreadTitle by remember { mutableStateOf(false) }
        val isCollapsedForUnread = p >= 0.85f
        val hasUnread = unreadCount > 0
        LaunchedEffect(isCollapsedForUnread, hasUnread) {
            if (!isCollapsedForUnread || !hasUnread) {
                showUnreadTitle = false
            } else {
                showUnreadTitle = false
                delay(2000L)
                showUnreadTitle = true
                delay(18000L)
                showUnreadTitle = false
            }
        }
        val showUnreadState = isCollapsedForUnread && showUnreadTitle && unreadCount > 0
        val countText = unreadCount.toString()

        Box(
            modifier = Modifier
                .padding(horizontal = ConversationRowHorizontalInset)
                .offset { IntOffset(0, with(density) { largeTitleTopDp.roundToPx() }) }
                .graphicsLayer {
                    translationY = titleTranslateYPx
                    scaleX = titleScale
                    scaleY = titleScale
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .zIndex(25f)
        ) {
            AnimatedContent(
                targetState = showUnreadState,
                transitionSpec = { motion.contentSwap() },
                label = "headerUnreadTitleSwap"
            ) { isUnread ->
                if (isUnread) {
                    val countSize = scaledSp(49f)
                    val labelSize = scaledSp(32f)
                    val unreadAnnotated = remember(countText, countSize, labelSize) {
                        buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    fontSize = countSize,
                                    fontWeight = FontWeight.Bold
                                )
                            ) {
                                append(countText)
                            }
                            withStyle(
                                SpanStyle(
                                    fontSize = labelSize,
                                    fontWeight = FontWeight.Normal
                                )
                            ) {
                                append(" unread")
                            }
                        }
                    }
                    Text(
                        text = unreadAnnotated,
                        modifier = Modifier.offset(y = (-2).dp),
                        color = theme.textPrimary,
                        letterSpacing = (-0.4).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = stringResource(R.string.app_name),
                        color = theme.textPrimary,
                        fontSize = scaledSp(34f),
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.6).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Search bar and conversation tabs
        if (searchWrapperHeightDp > 1.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ConversationRowHorizontalInset)
                    .offset { IntOffset(0, with(density) { searchBarTopDp.roundToPx() }) }
                    .height(searchWrapperHeightDp)
                    .graphicsLayer {
                        alpha = searchAlpha
                        translationY = searchTranslateYPx
                    }
                    .clipToBounds()
                    .zIndex(15f)
            ) {
                searchLauncher(searchAlpha > 0.1f && searchWrapperHeightDp >= 44.dp)

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .selectableGroup()
                        .horizontalFadingEdges(tabsScrollState)
                        .horizontalScroll(tabsScrollState),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for ((index, tab) in tabs.withIndex()) {
                        key(tab) {
                            FilterPill(
                                label = stringResource(tab.labelRes),
                                index = index,
                                selected = activeFilter == tab,
                                badgeCount = unreadCount.takeIf { tab == HomeMessageFilter.UNREAD && it > 0 },
                                onClick = { if (activeFilter != tab) onSelectFilter(tab) },
                                modifier = manageTabsTarget(tab),
                                onManageTabs = onManageTabs.takeIf {
                                    tab == HomeMessageFilter.ALL || tab == HomeMessageFilter.UNREAD
                                }
                            )
                        }
                    }
                }
            }
        }
        // Suppress unused warning for topInsetPx while keeping status bar awareness documented
        if (topInsetPx < 0f) Box(Modifier.size(0.dp))
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    index: Int,
    selected: Boolean,
    badgeCount: Int?,
    onClick: () -> Unit,
    onManageTabs: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val manageTabs by rememberUpdatedState(onManageTabs)
    val bringIntoView = remember { BringIntoViewRequester() }
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(selected, placed, index) {
        if (selected && placed) bringIntoView.bringIntoView()
    }
    val bgColor by animateColorAsState(
        targetValue = if (selected) theme.accent else theme.searchBg,
        animationSpec = motion.fastEffects(),
        label = "pillBg"
    )
    val accentText = theme.readableAccentText
    val textColor = onComposeSurface(
        background = bgColor.compositeOver(theme.opaqueHeaderBackground.copy(alpha = 1f)),
        preferred = if (selected) accentText else theme.textSecondary
    )
    val badgeBg by animateColorAsState(
        targetValue = if (selected) accentText else theme.accent,
        animationSpec = motion.fastEffects(),
        label = "badgeBg"
    )
    val pillScale by animateFloatAsState(
        targetValue = if (selected) 1f else motion.pressScale(0.98f),
        animationSpec = motion.spatial(MotionSprings.switchToggle()),
        label = "pillScale"
    )

    val manageTabsGesture = Modifier
        .semantics {
            customActions = listOf(CustomAccessibilityAction("Manage home tabs") {
                manageTabs?.invoke()
                true
            })
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val slop = viewConfiguration.touchSlop
                var moved = false
                val ended = withTimeoutOrNull(MANAGE_TABS_HOLD_MILLIS) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if ((change.position - down.position).getDistance() > slop ||
                            event.changes.any { it.id != down.id && it.pressed }
                        ) {
                            moved = change.pressed
                            if (!change.pressed) change.consume()
                            break
                        }
                        if (!change.pressed) break
                    }
                    true
                }
                if (ended == null) {
                    manageTabs?.invoke()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                } else if (moved) {
                    // Keep scrolling available while canceling the tap on release.
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.firstOrNull { it.id == down.id && !it.pressed }?.consume()
                    } while (event.changes.any { it.pressed })
                }
            }
        }

    Row(
        modifier = Modifier
            .height(34.dp)
            .graphicsLayer {
                scaleX = pillScale
                scaleY = pillScale
            }
            .clip(RoundedCornerShape(17.dp))
            .then(modifier)
            .background(bgColor)
            .bringIntoViewRequester(bringIntoView)
            .onPlaced { placed = true }
            .then(if (onManageTabs != null) manageTabsGesture else Modifier)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = scaledSp(13f),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            softWrap = false
        )
        if (badgeCount != null && badgeCount > 0) {
            Spacer(modifier = Modifier.width(6.dp))
            UnreadCountBadge(
                count = badgeCount,
                size = 20.dp,
                fontSize = scaledSp(11f),
                containerColor = badgeBg,
                contentColor = onComposeSurface(badgeBg, if (selected) theme.accent else accentText)
            )
        }
    }
}

@Composable
fun FlowSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.search_messages),
    enabled: Boolean = true,
    showFocusBorder: Boolean = true,
    blendWithBackground: Boolean = false,
    requestFocus: Boolean = false,
    minimumHeight: androidx.compose.ui.unit.Dp? = null,
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    wrapHint: Boolean = false,
    onFocusRequested: () -> Unit = {}
) {
    val motion = LocalMotionConfig.current
    val theme = LocalFlowTheme.current
    val interactionFeedback = LocalInteractionFeedback.current
    var isFocused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            focusRequester.requestFocus()
            keyboard?.show()
            onFocusRequested()
        }
    }

    val shape = RoundedCornerShape(22.dp)
    val border = if (showFocusBorder) {
        val color by animateColorAsState(
            targetValue = if (isFocused) theme.accent else Color.Transparent,
            animationSpec = motion.fastEffects(),
            label = "searchBorder"
        )
        Modifier.border(1.dp, color, shape)
    } else {
        Modifier
    }

    val usesModalGlass = theme.style == SurfaceStyle.SOLID && LocalGlassTier.current != GlassTier.OFF
    val textColor = theme.textPrimary
    val placeholderColor = if (blendWithBackground || LocalGlassTier.current != GlassTier.OFF) {
        theme.textSecondary
    } else {
        theme.textMuted
    }
    val iconColor = theme.textSecondary
    val fieldSurface = if (blendWithBackground) {
        Modifier
            .background(theme.searchBg)
            .border(0.75.dp, theme.textPrimary.copy(alpha = if (theme.isDark) 0.23f else 0.16f), shape)
    } else {
        Modifier.liquidGlass(
            tint = theme.surfaceSolid,
            shape = shape,
            wallpaperOnly = true,
            clearSourceMaxZ = 0f,
            disabledTint = if (usesModalGlass) theme.surfaceSolid else theme.searchBg,
            modal = usesModalGlass
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (minimumHeight == null) Modifier.height(44.dp) else Modifier.heightIn(min = minimumHeight))
            .then(if (wrapHint && enabled) Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null
            ) {
                focusRequester.requestFocus()
                keyboard?.show()
            } else Modifier)
            .clip(shape)
            .then(fieldSurface)
            .then(border)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .then(if (wrapHint) Modifier.padding(vertical = 8.dp) else Modifier.fillMaxHeight()),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = placeholderColor,
                    fontSize = scaledSp(14f),
                    fontWeight = FontWeight.Medium,
                    maxLines = if (wrapHint) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics {}
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                keyboardOptions = keyboardOptions,
                textStyle = TextStyle(
                    color = textColor,
                    fontSize = scaledSp(14f),
                    fontWeight = FontWeight.Medium
                ),
                cursorBrush = SolidColor(theme.accent),
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).semantics { contentDescription = placeholder }.then(
                    if (showFocusBorder) Modifier.onFocusChanged { isFocused = it.isFocused } else Modifier
                )
            )
        }

        AnimatedVisibility(
            visible = value.isNotEmpty(),
            enter = motion.revealEnter(),
            exit = motion.revealExit()
        ) {
            Box(
                modifier = Modifier
                    .size(if (minimumHeight == null) 24.dp else 40.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        interactionFeedback?.feedback(HapticAction.BUTTON_TAP)
                        onValueChange("")
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.search_clear),
                    tint = iconColor,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}
