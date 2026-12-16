package com.flowmessage.ui.screens.home

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HideSource
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.R
import com.flowmessage.data.model.AppSettings
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.InboxMessageMatch
import com.flowmessage.data.model.InboxMessageType
import com.flowmessage.data.model.SimCardInfo
import com.flowmessage.data.model.SwipeAction
import com.flowmessage.ui.components.ConversationRow
import com.flowmessage.ui.components.ConversationRowHorizontalInset
import com.flowmessage.ui.components.LocalPrivacyState
import com.flowmessage.ui.icons.AppIcon as Icon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.scaledSp
import com.flowmessage.util.DateFormatter

internal enum class HomeSearchFilter(
    @param:StringRes val label: Int,
    val icon: ImageVector,
    val messageType: InboxMessageType? = null
) {
    UNREAD(R.string.search_filter_unread, Icons.Outlined.MarkChatUnread),
    KNOWN(R.string.search_filter_known, Icons.Outlined.AccountCircle),
    UNKNOWN(R.string.search_filter_unknown, Icons.Outlined.HideSource),
    IMAGES(R.string.search_filter_images, Icons.Outlined.Image, InboxMessageType.IMAGE),
    VIDEOS(R.string.search_filter_videos, Icons.Outlined.Videocam, InboxMessageType.VIDEO),
    PLACES(R.string.search_filter_places, Icons.Outlined.Place, InboxMessageType.PLACE),
    LINKS(R.string.search_filter_links, Icons.Outlined.Link, InboxMessageType.LINK)
}

internal data class HomeSearchRequest(
    val query: String,
    val filter: HomeSearchFilter?,
    val subscriptionId: Int?
)

internal data class HomeSearchResult(val conversation: Conversation, val message: InboxMessageMatch?)

internal data class HomeSearchResults(
    val items: List<HomeSearchResult>,
    val failed: Boolean = false
)

private data class SearchOption(
    val label: String,
    val icon: ImageVector,
    val filter: HomeSearchFilter? = null,
    val subscriptionId: Int? = null
)

private val SearchFieldHeight = 44.dp
private val SearchTopPadding = 8.dp

@Composable
internal fun HomeSearchLauncher(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalFlowTheme.current
    Row(
        modifier = modifier.searchSurface()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SearchGlyph()
        Text(
            stringResource(R.string.search_messages),
            color = theme.textSecondary,
            fontSize = scaledSp(14f),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeSearchOverlay(
    visible: Boolean,
    progress: State<Float>,
    launchFieldTopPx: Float?,
    viewModel: HomeViewModel,
    settings: AppSettings,
    onClose: () -> Unit,
    onResult: (HomeSearchResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalFlowTheme.current
    val motion = LocalMotionConfig.current
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.getTop(density)
    val fieldTop = statusBarTop + with(density) { SearchTopPadding.toPx() }
    val travel = if (motion.allowsMovement) (launchFieldTopPx ?: fieldTop) - fieldTop else 0f
    val keyboard = LocalSoftwareKeyboardController.current
    val keyboardVisible = WindowInsets.isImeVisible
    val focusRequester = remember { FocusRequester() }
    val close by rememberUpdatedState(onClose)
    var sawKeyboard by remember { mutableStateOf(false) }
    var submittedWithKeyboard by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<HomeSearchFilter?>(null) }
    var subId by rememberSaveable { mutableStateOf<Int?>(null) }
    val sims by produceState(emptyList<SimCardInfo>(), viewModel) { value = viewModel.searchSimCards() }
    val options = buildList {
        HomeSearchFilter.entries.forEach { scope ->
            add(SearchOption(stringResource(scope.label), scope.icon, filter = scope))
        }
        sims.forEach { sim ->
            add(SearchOption(sim.carrierName, Icons.Outlined.SimCard, subscriptionId = sim.subId))
        }
    }
    val activeOption = options.firstOrNull { option ->
        (filter != null && option.filter == filter) || (subId != null && option.subscriptionId == subId)
    }
    val request = HomeSearchRequest(query.trim(), filter, subId)
    val idle = request.query.isEmpty() && filter == null && subId == null
    val applyOption: (SearchOption) -> Unit = {
        filter = it.filter
        subId = it.subscriptionId
    }
    val clearScope = {
        filter = null
        subId = null
    }

    LaunchedEffect(visible) {
        if (visible) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    LaunchedEffect(visible, keyboardVisible) {
        if (visible) {
            if (keyboardVisible) {
                sawKeyboard = true
                submittedWithKeyboard = false
            } else if (sawKeyboard) {
                // Android can dismiss the IME before delivering Back to the app.
                sawKeyboard = false
                if (!submittedWithKeyboard) close()
            }
        }
    }

    Box(
        modifier.fillMaxSize().pointerInput(visible) {
            detectTapGestures(onTap = { if (visible) close() })
        }
    ) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = (progress.value * 2.6f).coerceAtMost(1f) }
            .background(theme.bg.copy(alpha = 1f)))

        Column(
            Modifier.fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(top = SearchTopPadding + SearchFieldHeight + 12.dp)
                .graphicsLayer {
                    alpha = ((progress.value - 0.42f) / 0.58f).coerceIn(0f, 1f)
                    if (motion.allowsMovement) translationY = 10.dp.toPx() * (1f - alpha)
                }
        ) {
            if (idle) {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = ConversationRowHorizontalInset, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(options.chunked(2)) { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { option ->
                                SearchPill(option, onClick = { applyOption(option) }, modifier = Modifier.weight(1f))
                            }
                            if (pair.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                if (filter == null && subId == null) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(horizontal = ConversationRowHorizontalInset, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        options.forEach { option -> SearchPill(option, onClick = { applyOption(option) }) }
                    }
                }
                key(request) { SearchResults(viewModel, request, settings, onResult) }
            }
        }

        val hint = stringResource(R.string.search_messages)
        Box(
            Modifier.fillMaxWidth().statusBarsPadding().padding(
                start = ConversationRowHorizontalInset,
                end = ConversationRowHorizontalInset,
                top = SearchTopPadding
            ).graphicsLayer { translationY = travel * (1f - progress.value) }
        ) {
            Row(
                Modifier.searchSurface().graphicsLayer {
                    alpha = if (visible) 1f else ((progress.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                }.pointerInput(focusRequester, keyboard) {
                    detectTapGestures(onTap = {
                        focusRequester.requestFocus()
                        keyboard?.show()
                    })
                }.padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = activeOption,
                    contentAlignment = Alignment.CenterStart,
                    transitionSpec = {
                        (fadeIn(motion.effects(180)) togetherWith fadeOut(motion.effects(120)))
                            .using(SizeTransform { _, _ -> motion.spatial(motion.effects(190)) })
                    },
                    modifier = Modifier.padding(end = 8.dp),
                    label = "searchLeadingFilter"
                ) { option ->
                    if (option == null) SearchGlyph() else {
                        Text(
                            option.label,
                            color = theme.accentText,
                            fontSize = scaledSp(13f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 126.dp)
                                .clip(CircleShape).background(theme.accent)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = stringResource(R.string.search_remove_filter),
                                    onClick = clearScope
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = theme.textPrimary,
                        fontSize = scaledSp(14f),
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(theme.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        submittedWithKeyboard = true
                        keyboard?.hide()
                    }),
                    modifier = Modifier.weight(1f).fillMaxHeight().focusRequester(focusRequester)
                        .semantics { contentDescription = hint },
                    decorationBox = { innerField ->
                        Box(
                            Modifier.fillMaxSize().padding(end = 16.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (query.isEmpty() && activeOption == null) {
                                Text(
                                    hint,
                                    color = theme.textSecondary,
                                    fontSize = scaledSp(14f),
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clearAndSetSemantics {}
                                )
                            }
                            innerField()
                        }
                    }
                )
                if (query.isNotEmpty() || filter != null || subId != null) {
                    IconButton(
                        onClick = { if (query.isNotEmpty()) query = "" else clearScope() },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.search_clear),
                            tint = theme.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (!visible) {
                HomeSearchLauncher(
                    enabled = false,
                    onClick = {},
                    modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
                        alpha = 1f - ((progress.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    }
                )
            }
        }
    }
}

@Composable
private fun SearchGlyph() {
    Icon(Icons.Outlined.Search, null, Modifier.size(18.dp), tint = LocalFlowTheme.current.textSecondary)
}

@Composable
private fun Modifier.searchSurface(): Modifier {
    val theme = LocalFlowTheme.current
    return fillMaxWidth()
        .height(SearchFieldHeight)
        .clip(CircleShape)
        .background(theme.searchBg)
        .border(1.dp, theme.border, CircleShape)
}

@Composable
private fun SearchPill(option: SearchOption, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val theme = LocalFlowTheme.current
    Row(
        modifier.height(48.dp).clip(CircleShape).background(theme.surfaceSolid)
            .border(1.dp, theme.border, CircleShape)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(option.icon, null, Modifier.size(18.dp), tint = theme.accent)
        Text(
            option.label,
            color = theme.textPrimary,
            fontSize = scaledSp(14f),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchResults(
    viewModel: HomeViewModel,
    request: HomeSearchRequest,
    settings: AppSettings,
    onResult: (HomeSearchResult) -> Unit
) {
    val theme = LocalFlowTheme.current
    val privacy = LocalPrivacyState.current
    val flow = remember(viewModel, request) { viewModel.searchInbox(request) }
    val results by flow.collectAsStateWithLifecycle(initialValue = null)
    val current = results
    val items = remember(current, privacy) {
        current?.items.orEmpty().filter { result ->
            !privacy.options.hideSearch ||
                !privacy.isChatLocked(result.conversation.id, result.conversation.phoneNumber)
        }
    }
    if (current == null || items.isEmpty()) {
        Box(Modifier.fillMaxWidth().padding(top = 30.dp), contentAlignment = Alignment.Center) {
            if (current == null) {
                CircularProgressIndicator(Modifier.size(24.dp), color = theme.accent, strokeWidth = 2.dp)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(if (current.failed) R.string.search_failed else R.string.home_empty_search),
                        color = theme.textPrimary,
                        fontSize = scaledSp(14f)
                    )
                    if (!current.failed && request.query.isNotEmpty()) {
                        Text(
                            stringResource(R.string.home_empty_try_search),
                            color = theme.textSecondary,
                            fontSize = scaledSp(13f)
                        )
                    }
                }
            }
        }
        return
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 12.dp)) {
        items(items, key = { it.conversation.id }) { result ->
            val conversation = result.conversation
            val match = result.message
            val preview = remember(conversation, match, settings.use24HourTime) {
                if (match == null) conversation else conversation.copy(
                    lastMessage = match.text,
                    lastMessageMediaType = match.mediaType,
                    timestamp = when {
                        match.timestamp <= 0L -> ""
                        DateUtils.isToday(match.timestamp) -> DateFormatter.formatTime(match.timestamp, settings.use24HourTime)
                        else -> DateUtils.getRelativeTimeSpanString(match.timestamp).toString()
                    },
                    lastMessageTimestamp = match.timestamp
                )
            }
            ConversationRow(
                conversation = preview,
                showProfilePhotos = settings.showProfilePhotos,
                smartMessaging = settings.smartMessaging,
                use24HourTime = settings.use24HourTime,
                leftSwipeAction = SwipeAction.NONE,
                rightSwipeAction = SwipeAction.NONE,
                conversationSwipeEnabled = false,
                onClick = { onResult(result) },
                onLongPress = {},
                onExecuteSwipeAction = { _, _ -> }
            )
        }
    }
}
