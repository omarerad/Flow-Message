package com.flowmessage.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.R
import com.flowmessage.system.BlockAddress
import com.flowmessage.system.SystemBlocklistAccess
import com.flowmessage.ui.components.FlowSearchBar
import com.flowmessage.ui.components.ItemSelectionHeader
import com.flowmessage.ui.components.ThemedModalOverlay
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.LocalMotionConfig
import com.flowmessage.ui.theme.MotionSprings
import com.flowmessage.ui.theme.readableAccentText
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val SenderRowContentType = "senderRow"
internal val SenderPagePadding = SettingsDimensions.ScreenHorizontalPadding
internal val SenderControlsBottomPadding = 14.dp
internal val SenderListRowMinHeight = 72.dp
internal val SenderListRowPadding = PaddingValues(horizontal = SenderPagePadding, vertical = 10.dp)

@Composable
internal fun BlockedNumbersList(
    onBack: () -> Unit,
    viewModel: BlockingViewModel = hiltViewModel(),
    localSettings: @Composable () -> Unit
) {
    val resources = LocalResources.current
    val theme = LocalFlowTheme.current
    val motion = LocalMotionConfig.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val toast = rememberToastState()
    val settings by viewModel.settings.collectAsState()
    val system by viewModel.system.collectAsState()
    var method by rememberSaveable { mutableStateOf(BlockMethod.LOCAL) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    ObserveSystemBlocklist(viewModel)
    BackHandler(selected.isNotEmpty() && !adding && pending.isEmpty()) { selected = arrayListOf() }

    val local = method == BlockMethod.LOCAL
    val available = local || system.access == SystemBlocklistAccess.AVAILABLE
    val entries = remember(local, settings.blockedEntries, system.numbers) {
        if (local) settings.blockedEntries.map { BlockCandidate(it.id, it.number, it.name) }
        else system.numbers.map { BlockCandidate(it.id.toString(), it.original) }
    }
    val entryIds = remember(entries) { entries.mapTo(hashSetOf()) { it.id } }
    val selectedIds = remember(selected, entries, available) {
        if (available && selected.isNotEmpty()) selected.toSet().intersect(entryIds)
        else emptySet()
    }
    val contacts = rememberSenderContacts(
        viewModel,
        active = settings.blockedEntries.isNotEmpty() || system.numbers.isNotEmpty(),
        refreshKey = adding
    )
    val rows = key(method) { rememberSenderRows(entries, contacts, query, viewModel) }
    val selecting = selectedIds.isNotEmpty()

    fun message(text: String, success: Boolean) {
        toast.show(text, type = if (success) ToastType.INFO else ToastType.ERROR)
    }

    fun toggle(id: String) {
        viewModel.tick()
        focus.clearFocus()
        selected = ArrayList(if (id in selectedIds) selectedIds - id else selectedIds + id)
    }

    Box(Modifier.fillMaxSize()) {
        SettingsPageLayout(
            title = stringResource(R.string.blocked_numbers), onBack = onBack, headerBottomPadding = 16.dp
        ) { headerPadding ->
            val localScroll = rememberLazyListState()
            val systemScroll = rememberLazyListState()
            val listState = if (local) localScroll else systemScroll
            val emptyKey = "${method.name}:empty"
            fun rowKey(id: String) = "${method.name}:$id"

            Box(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding().imePadding().clipToBounds()
            ) {
                if (available) {
                    SenderGroupSurface(
                        listState = listState,
                        firstKey = rows.firstOrNull()?.let { rowKey(it.id) } ?: emptyKey,
                        lastKey = rows.lastOrNull()?.let { rowKey(it.id) } ?: emptyKey,
                        modifier = Modifier.matchParentSize()
                    )
                }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        top = headerPadding + SettingsDimensions.ModalListItemSpacing,
                        bottom = SettingsDimensions.BetweenSectionsSpacing
                    )
                ) {
                    item(key = "number-controls") {
                        Column(
                            Modifier.padding(horizontal = SenderPagePadding).padding(bottom = SenderControlsBottomPadding)
                        ) {
                            MethodTabs(method, animateSelection = true) { tab ->
                                if (!busy && tab != method) {
                                    viewModel.tick()
                                    focus.clearFocus()
                                    selected = arrayListOf()
                                    method = tab
                                }
                            }
                            SenderDescription(
                                stringResource(if (local) R.string.blocking_local_list_desc else R.string.blocking_system_list_desc),
                                Modifier.padding(top = 12.dp, bottom = 16.dp)
                                    .animateContentSize(motion.spatial(MotionSprings.interactive()))
                            )
                            SenderSectionHeading(
                                title = if (available) stringResource(
                                    if (local) R.string.block_senders_count else R.string.blocking_system_count,
                                    entries.size
                                ) else stringResource(R.string.blocking_system_heading),
                                addEnabled = !busy && !selecting,
                                onAdd = { focus.clearFocus(); viewModel.click(); adding = true }
                            )
                            SenderSearch(
                                query, { query = it },
                                modifier = Modifier.padding(top = SettingsDimensions.ModalListItemSpacing),
                                enabled = available && !busy
                            )
                        }
                        if (selecting) {
                            val visibleIds = rows.map { it.id }
                            ItemSelectionHeader(
                                count = selectedIds.size,
                                allSelected = visibleIds.isNotEmpty() && visibleIds.all(selectedIds::contains),
                                onClear = { viewModel.tick(); selected = arrayListOf() },
                                onSelectAll = { viewModel.tick(); selected = ArrayList(selectedIds + visibleIds) },
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalPadding = 0.dp,
                                countLabel = stringResource(R.string.blocking_selected, selectedIds.size),
                                clearLabel = stringResource(R.string.blocking_deselect_all),
                                selectAllLabel = stringResource(R.string.blocking_select_all),
                                deselectAllLabel = stringResource(R.string.blocking_deselect_all),
                                compactSelectAll = true
                            ) {
                                TextButton(
                                    onClick = { focus.clearFocus(); pending = ArrayList(selectedIds) },
                                    enabled = !busy
                                ) { Text(stringResource(R.string.blocking_unblock), color = theme.accent) }
                            }
                        }
                    }

                    if (!available) {
                        item(key = "system-access") {
                            SettingsGroupCard {
                                SystemBlocklistNotice(system.access, viewModel, ::message)
                            }
                        }
                    } else if (rows.isEmpty()) {
                        item(key = emptyKey, contentType = SenderRowContentType) {
                            SenderEmptyState(stringResource(when {
                                query.isNotBlank() -> R.string.blocking_no_matches
                                local -> R.string.blocking_empty_local
                                else -> R.string.blocking_empty_system
                            }))
                        }
                    } else {
                        itemsIndexed(rows, key = { _, row -> rowKey(row.id) }, contentType = { _, _ -> SenderRowContentType }) { index, row ->
                            Column(Modifier.padding(horizontal = SenderPagePadding)) {
                                BlockingRow(
                                    name = row.name, number = row.number, photo = row.photo,
                                    selected = row.id in selectedIds, enabled = !busy,
                                    onClick = {
                                        if (selecting) toggle(row.id)
                                        else { focus.clearFocus(); pending = arrayListOf(row.id) }
                                    },
                                    onLongClick = { toggle(row.id) },
                                    modifier = Modifier.heightIn(min = SenderListRowMinHeight),
                                    compact = true,
                                    compactPadding = SenderListRowPadding
                                ) {
                                    if (!selecting) {
                                        val label = stringResource(R.string.blocking_unblock_named, row.number)
                                        TextButton(
                                            onClick = { focus.clearFocus(); pending = arrayListOf(row.id) },
                                            enabled = !busy,
                                            modifier = Modifier.semantics { contentDescription = label }
                                        ) {
                                            Text(stringResource(R.string.blocking_unblock), color = theme.accent,
                                                modifier = Modifier.clearAndSetSemantics {})
                                        }
                                    }
                                }
                                if (index < rows.lastIndex) SenderRowDivider(horizontalPadding = SenderPagePadding)
                            }
                        }
                    }
                    if (local && !selecting) item(key = "local-settings") { localSettings() }
                }
            }
        }

        var sheetSession by rememberSaveable { mutableIntStateOf(0) }
        key(sheetSession) {
            BlockingSheet(adding, method, onDismiss = { adding = false }, onMessage = ::message, viewModel = viewModel)
        }
        LaunchedEffect(adding) {
            if (!adding) {
                kotlinx.coroutines.delay(400)
                sheetSession++
            }
        }
        ThemedModalOverlay(
            visible = pending.isNotEmpty(), dismissEnabled = !busy, onDismiss = { pending = arrayListOf() }
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.blocking_unblock), color = theme.textPrimary, fontSize = scaledSp(19f))
                BlockText(stringResource(R.string.blocking_unblock_prompt, pending.size, stringResource(method.tabLabel())))
                if (busy) BlockText(stringResource(R.string.blocking_busy))
                BlockingButton(stringResource(R.string.blocking_unblock), !busy && pending.isNotEmpty()) {
                    val ids = pending.toSet()
                    val destination = method
                    viewModel.click()
                    busy = true
                    scope.launch {
                        try {
                            val result = viewModel.remove(destination, ids)
                            message(resources.getString(R.string.blocking_result, result.succeeded,
                                result.alreadyApplied, result.failed), result.failed == 0)
                            selected = arrayListOf()
                            pending = arrayListOf()
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        }
        ToastHost(toast, Modifier.navigationBarsPadding())
    }
}

@Composable
internal fun SenderSectionHeading(title: String, addEnabled: Boolean = true, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        SenderSectionTitle(title, Modifier.weight(1f))
        val theme = LocalFlowTheme.current
        Button(
            onClick = onAdd,
            enabled = addEnabled,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.readableAccentText)
        ) {
            AppIcon(Icons.Outlined.Add, null, tint = androidx.compose.material3.LocalContentColor.current, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.blocking_add_short), fontSize = scaledSp(13f))
        }
    }
}

@Composable
internal fun SenderSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, modifier.semantics { heading() }, color = LocalFlowTheme.current.textPrimary,
        fontSize = scaledSp(16f), fontWeight = FontWeight.SemiBold)
}

@Composable
internal fun SenderDescription(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = LocalFlowTheme.current.textSecondary,
        fontSize = scaledSp(13f), lineHeight = scaledSp(18f))
}

@Composable
internal fun SenderSearch(query: String, onQuery: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    FlowSearchBar(
        value = query,
        onValueChange = onQuery,
        modifier = modifier,
        enabled = enabled,
        placeholder = stringResource(R.string.blocking_search),
        minimumHeight = 48.dp,
        showFocusBorder = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
    )
}

@Composable
internal fun SenderEmptyState(text: String) {
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 32.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center) { SenderDescription(text) }
}

@Composable
internal fun SenderRowDivider(horizontalPadding: androidx.compose.ui.unit.Dp = 12.dp) {
    HorizontalDivider(Modifier.padding(horizontal = horizontalPadding), thickness = 0.5.dp, color = LocalFlowTheme.current.border)
}

/** One card follows the visible sender rows while the page stays a single lazy scroll container. */
@Composable
internal fun SenderGroupSurface(listState: LazyListState, firstKey: String, lastKey: String, modifier: Modifier) {
    val radius = SettingsDimensions.SectionCardRadius
    Layout(
        modifier = modifier,
        content = { SettingsGroupCard(contentPadding = PaddingValues(0.dp), shape = RoundedCornerShape(radius)) {} }
    ) { measurables, constraints ->
        val info = listState.layoutInfo
        val rows = info.visibleItemsInfo.filter { it.contentType == SenderRowContentType }
        val first = rows.firstOrNull()
        val last = rows.lastOrNull()
        val viewportStart = info.viewportStartOffset
        val viewportEnd = info.viewportEndOffset
        val extension = radius.roundToPx() + 1
        if (first == null || last == null) {
            layout(constraints.maxWidth, constraints.maxHeight) {}
        } else {
            val start = if (first.key == firstKey) first.offset else minOf(first.offset, viewportStart - extension)
            val end = if (last.key == lastKey) last.offset + last.size
            else maxOf(last.offset + last.size, viewportEnd + extension)
            val card = measurables.single().measure(Constraints.fixed(constraints.maxWidth, (end - start).coerceAtLeast(0)))
            layout(constraints.maxWidth, constraints.maxHeight) { card.placeRelative(0, start - viewportStart) }
        }
    }
}

@Composable
internal fun rememberSenderContacts(viewModel: BlockingViewModel, active: Boolean, refreshKey: Boolean): Map<String, BlockCandidate> {
    val granted = viewModel.contactsGranted() && active
    val contacts by produceState(emptyMap(), granted, refreshKey) {
        value = if (!granted) emptyMap() else withContext(Dispatchers.IO) {
            viewModel.contacts().associateBy { viewModel.localKey(it.number) }
        }
    }
    return if (granted) contacts else emptyMap()
}

@Composable
internal fun rememberSenderRows(
    entries: List<BlockCandidate>, contacts: Map<String, BlockCandidate>, query: String, viewModel: BlockingViewModel
): List<BlockCandidate> {
    val rows by produceState(if (query.isBlank()) entries else emptyList(), entries, contacts, query) {
        value = withContext(Dispatchers.Default) {
            entries.map { entry ->
                val contact = contacts[viewModel.localKey(entry.number)]
                entry.copy(name = contact?.name ?: entry.name, photo = contact?.photo)
            }.filter { BlockAddress.matchesSearch(it.number, it.name, query.trim(), viewModel.region) }
        }
    }
    return rows
}
