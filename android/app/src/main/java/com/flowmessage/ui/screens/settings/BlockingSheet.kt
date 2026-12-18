package com.flowmessage.ui.screens.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.flowmessage.R
import com.flowmessage.data.model.Conversation
import com.flowmessage.data.model.SwipeAction
import com.flowmessage.system.BlockAddress
import com.flowmessage.system.BlockChanges
import com.flowmessage.system.SystemBlocklistAccess
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.components.ConversationRow
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.readableAccentText
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class BlockStep { SOURCE, MANUAL, CONTACTS, CONVERSATIONS, SENDER }

@Composable
internal fun ObserveSystemBlocklist(viewModel: BlockingViewModel, enabled: Boolean = true) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, viewModel, enabled) {
        var active = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && enabled && !active) {
                active = true
                viewModel.resume()
            } else if (event == Lifecycle.Event.ON_PAUSE && active) {
                active = false
                viewModel.pause()
            }
        }
        if (enabled) lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (active) viewModel.pause()
        }
    }
}

@StringRes
internal fun BlockMethod.tabLabel(): Int =
    if (this == BlockMethod.LOCAL) R.string.blocking_local_tab else R.string.blocking_system_tab

@Composable
internal fun SystemBlocklistNotice(
    access: SystemBlocklistAccess,
    viewModel: BlockingViewModel,
    onMessage: (String, Boolean) -> Unit
) {
    val roleUnavailable = stringResource(R.string.blocking_role_unavailable)
    val requestRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refresh()
    }
    when (access) {
        SystemBlocklistAccess.LOADING -> LinearProgressIndicator(Modifier.fillMaxWidth())
        SystemBlocklistAccess.SMS_ROLE_REQUIRED -> {
            BlockText(stringResource(R.string.blocking_sms_required))
            TextButton(onClick = {
                val intent = viewModel.roleIntent()
            if (intent == null) {
                viewModel.refresh()
                onMessage(roleUnavailable, false)
            }
                else runCatching { requestRole.launch(intent) }.onFailure {
                    onMessage(roleUnavailable, false)
                }
            }) { Text(stringResource(R.string.blocking_request_role), color = LocalFlowTheme.current.accent) }
        }
        SystemBlocklistAccess.UNAVAILABLE -> {
            BlockText(stringResource(R.string.blocking_system_unavailable))
        }
        SystemBlocklistAccess.AVAILABLE -> Unit
    }
}

@Composable
internal fun BlockingSheet(
    visible: Boolean,
    initialMethod: BlockMethod = BlockMethod.LOCAL,
    conversations: List<Conversation>? = null,
    singleConversation: Boolean = false,
    onDismiss: () -> Unit,
    onMessage: (String, Boolean) -> Unit,
    viewModel: BlockingViewModel = hiltViewModel()
) {
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val system by viewModel.system.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val conversation = conversations?.singleOrNull()?.takeIf { singleConversation }
    val initialStep = when {
        singleConversation -> BlockStep.SENDER
        conversations != null -> BlockStep.CONVERSATIONS
        else -> BlockStep.SOURCE
    }
    var step by rememberSaveable(initialStep) { mutableStateOf(initialStep) }
    var method by rememberSaveable(initialMethod) { mutableStateOf(initialMethod) }
    var input by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<BlockChanges?>(null) }
    var contactsGranted by remember { mutableStateOf(viewModel.contactsGranted()) }
    val contactPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        contactsGranted = it
    }
    val requestContacts = { contactPermission.launch(Manifest.permission.READ_CONTACTS) }
    ObserveSystemBlocklist(viewModel, visible)

    fun goTo(next: BlockStep) {
        viewModel.click()
        query = ""
        selected = arrayListOf()
        result = null
        step = next
        if (next == BlockStep.CONTACTS) contactsGranted = viewModel.contactsGranted()
    }

    fun close() {
        if (!busy) onDismiss()
    }

    val candidates by produceState<List<BlockCandidate>?>(
        initialValue = null, visible, step, contactsGranted, conversations
    ) {
        value = null
        if (visible) {
            value = when (step) {
                BlockStep.CONTACTS -> if (contactsGranted) viewModel.contacts() else emptyList()
                BlockStep.CONVERSATIONS, BlockStep.SENDER -> viewModel.conversations(conversations)
                else -> emptyList()
            }
        }
    }
    val list = candidates.orEmpty()
    LaunchedEffect(visible, initialStep, candidates) {
        if (visible && initialStep == BlockStep.CONVERSATIONS && candidates != null && selected.isEmpty()) {
            selected = ArrayList(list.filterNot { it.group }.map { it.id })
        }
    }
    val selectedIds = remember(selected) { selected.toHashSet() }
    val selectedRows = remember(list, selectedIds, step) {
        if (step == BlockStep.SENDER && conversation?.isGroup != true) list
        else list.filter { it.id in selectedIds }
    }
    val selectedNumbers = remember(selectedRows) { selectedRows.map { it.number } }
    val visibleChoices by produceState(emptyList<BlockCandidate>(), list, query) {
        value = if (query.isBlank()) list
        else withContext(Dispatchers.Default) {
            list.filter { BlockAddress.matchesSearch(it.number, it.name, query.trim(), viewModel.region) }
        }
    }
    val known = remember(method, settings.blockedEntries, system) { viewModel.blockedKeys(method, settings, system) }
    val sender = list.singleOrNull()?.number?.takeIf { conversation?.isGroup == false }
    val systemRows = remember(sender, system) {
        if (sender == null) emptyList() else system.numbers.filter { viewModel.matchesSystem(sender, it) }
    }
    val locallyBlocked = conversation?.let {
        it.isBlocked || (sender != null && viewModel.isListed(
            sender, viewModel.blockedKeys(BlockMethod.LOCAL, settings, system)
        ))
    } == true
    val checkedInput = input.takeIf { step == BlockStep.MANUAL }
    val validation by key(checkedInput, selectedNumbers, method, settings.blockedEntries, settings.exceptionEntries, system, visible) {
        produceState<BlockValidation?>(null) {
            if (visible) {
                if (checkedInput != null) delay(160)
                value = viewModel.validate(checkedInput, selectedNumbers, method, settings, system)
            }
        }
    }
    val ready = validation?.ready.orEmpty()
    val canUseMethod = method == BlockMethod.LOCAL || system.access == SystemBlocklistAccess.AVAILABLE
    val chooseNumbers = step == BlockStep.CONTACTS || step == BlockStep.CONVERSATIONS
    val title = when (step) {
        BlockStep.SOURCE -> R.string.blocking_add
        BlockStep.MANUAL -> R.string.blocking_manual
        BlockStep.CONTACTS -> R.string.blocking_contacts
        BlockStep.CONVERSATIONS -> if (conversation?.isGroup == true) R.string.blocking_participants else R.string.blocking_conversations
        BlockStep.SENDER -> R.string.blocking_edit_title
    }
    val localUnblockLabel = if (conversation?.isGroup == true) R.string.blocking_group_unblock else R.string.blocking_unblock_local
    val options = buildList {
        if (locallyBlocked) add(localUnblockLabel)
        if (systemRows.isNotEmpty()) add(R.string.blocking_unblock_system)
        if (locallyBlocked && systemRows.isNotEmpty()) add(R.string.blocking_unblock_both)
    }
    var action by rememberSaveable { mutableStateOf<Int?>(null) }
    val isSenderStep = step == BlockStep.SENDER
    val selectedAction = action?.takeIf {
        isSenderStep && (it in options || (it == R.string.blocking_group_local && !locallyBlocked))
    }
    val selectedMethod = if (isSenderStep && selectedAction != null) null else method
    val showConfirm = step != BlockStep.SOURCE && !(isSenderStep && conversation?.isGroup == true && selectedAction == null)

    fun apply() {
        if (busy) return
        viewModel.click()
        busy = true
        scope.launch {
            try {
                val changes = when (selectedAction) {
                    R.string.blocking_group_local -> viewModel.blockGroup(checkNotNull(conversation))
                    localUnblockLabel -> viewModel.unblockConversation(checkNotNull(conversation), true, emptyList())
                    R.string.blocking_unblock_system -> viewModel.unblockConversation(checkNotNull(conversation), false, systemRows)
                    R.string.blocking_unblock_both -> viewModel.unblockConversation(checkNotNull(conversation), true, systemRows)
                    else -> viewModel.add(method, ready, label.takeIf { checkedInput != null && validation?.entered == 1 })
                }
                val needsReview = validation?.let { it.invalid.isNotEmpty() || it.unsupported.isNotEmpty() } == true
                if (changes.failed > 0 || (selectedAction == null && needsReview)) result = changes
                else {
                    onMessage(resources.getString(R.string.blocking_result, changes.succeeded, changes.alreadyApplied, changes.failed), true)
                    onDismiss()
                }
            } finally {
                busy = false
            }
        }
    }

    SettingsSelectionModal(
        visible = visible,
        title = stringResource(title),
        subtitle = if (isSenderStep) conversation?.phoneNumber ?: conversation?.title.orEmpty() else "",
        onDismiss = ::close,
        avoidKeyboard = true,
        onNavigateBack = if (step != initialStep) ({ if (!busy) goTo(initialStep) }) else null,
        fixedHeight = chooseNumbers,
        topContent = if (chooseNumbers) ({
            SettingsTextField(query, { query = it }, stringResource(R.string.blocking_search), singleLine = true)
            val selectedCount = if (step == BlockStep.CONVERSATIONS) {
                selectedRows.mapNotNull { it.conversationId }.distinct().size
            } else selectedRows.size
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) {
                    BlockText(stringResource(
                        if (step == BlockStep.CONVERSATIONS) R.string.blocking_conversations_selected
                        else R.string.blocking_selected, selectedCount
                    ))
                }
                if (step == BlockStep.CONTACTS && visibleChoices.isNotEmpty()) {
                    val allShown = visibleChoices.all { it.id in selectedIds }
                    TextButton(enabled = !busy, onClick = {
                        viewModel.tick()
                        selected = if (allShown) ArrayList(selected - visibleChoices.map { it.id }.toSet())
                        else ArrayList((selected + visibleChoices.map { it.id }).distinct())
                    }) {
                        Text(stringResource(if (allShown) R.string.blocking_deselect_all else R.string.blocking_select_all),
                            color = LocalFlowTheme.current.accent)
                    }
                }
                if (selected.isNotEmpty() && (step != BlockStep.CONTACTS || visibleChoices.none { it.id in selectedIds })) {
                    TextButton(enabled = !busy, onClick = { selected = arrayListOf() }) {
                        Text(stringResource(R.string.blocking_deselect_all), color = LocalFlowTheme.current.accent)
                    }
                }
            }
        }) else null,
        bottomContent = if (showConfirm) ({
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                if (chooseNumbers) ValidationSummary(validation, selectedNumbers.isNotEmpty(), detailed = false)
                result?.let { BlockText(stringResource(R.string.blocking_result, it.succeeded, it.alreadyApplied, it.failed)) }
                val label = when {
                    busy -> stringResource(R.string.blocking_busy)
                    selectedAction != null -> stringResource(selectedAction)
                    ready.isNotEmpty() -> pluralStringResource(R.plurals.blocking_apply, ready.size, ready.size)
                    else -> stringResource(R.string.blocking_block)
                }
                BlockingButton(label, !busy && (selectedAction != null || (canUseMethod && ready.isNotEmpty())), ::apply)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }) else null
    ) {
        val contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
        if (chooseNumbers) {
            LazyColumn(contentPadding = contentPadding) {
                item {
                    MethodTabs(method) { if (!busy) { viewModel.tick(); method = it } }
                    if (method == BlockMethod.SYSTEM) {
                        BlockText(stringResource(R.string.blocking_system_delivery))
                        SystemBlocklistNotice(system.access, viewModel, onMessage)
                    }
                    if (step == BlockStep.CONVERSATIONS && list.any { it.group }) {
                        BlockText(stringResource(R.string.blocking_group_hint))
                    }
                }
                if (step == BlockStep.CONTACTS && !contactsGranted) {
                    item {
                        BlockText(stringResource(R.string.blocking_contact_permission))
                        BlockingButton(stringResource(R.string.blocking_allow_contacts), !busy, requestContacts)
                    }
                } else if (candidates == null) {
                    item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                } else if (visibleChoices.isEmpty()) {
                    item { BlockText(stringResource(R.string.blocking_no_matches)) }
                } else {
                    items(visibleChoices, key = { it.id }) { row ->
                        val checked = row.id in selectedIds
                        val listed = viewModel.isListed(row.number, known)
                        val toggle: () -> Unit = {
                            if (!busy) {
                                viewModel.tick()
                                selected = ArrayList(if (checked) selected - row.id else selected + row.id)
                                result = null
                            }
                        }
                        val original = row.conversation
                        val blockedLabel = if (listed) stringResource(R.string.blocking_already_label) else null
                        if (original != null) {
                            ConversationRow(
                                conversation = original.copy(
                                    phoneNumber = row.number, photoUri = row.photo, messages = emptyList(),
                                    subtitle = null, lastMessage = listOfNotNull(row.number, blockedLabel).joinToString(" · "),
                                    lastMessageMediaType = null, timestamp = "", lastMessageTimestamp = 0L,
                                    unreadCount = 0, isPinned = false, isMuted = false, isBlocked = listed
                                ),
                                showProfilePhotos = true,
                                smartMessaging = false,
                                use24HourTime = false,
                                leftSwipeAction = SwipeAction.NONE,
                                rightSwipeAction = SwipeAction.NONE,
                                isSelected = checked,
                                isSelectionMode = true,
                                onClick = toggle,
                                onLongPress = { toggle() },
                                onToggleSelect = toggle,
                                onExecuteSwipeAction = { _, _ -> },
                                conversationSwipeEnabled = false
                            )
                        } else BlockingRow(
                            name = row.name, number = row.number, photo = row.photo,
                            subtitle = blockedLabel, selected = checked, enabled = !busy, onClick = toggle,
                            trailing = { Checkbox(checked = checked, onCheckedChange = null) }
                        )
                    }
                }
                if (validation?.let { it.invalid.isNotEmpty() || it.unsupported.isNotEmpty() } == true) {
                    item { ValidationSummary(validation, show = true, counts = false) }
                }
            }
        } else {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (step) {
                    BlockStep.SOURCE -> {
                        MethodTabs(method) { viewModel.tick(); method = it }
                        if (method == BlockMethod.SYSTEM) {
                            BlockText(stringResource(R.string.blocking_system_delivery))
                            SystemBlocklistNotice(system.access, viewModel, onMessage)
                        }
                        listOf(
                            BlockStep.MANUAL to R.string.blocking_manual,
                            BlockStep.CONTACTS to R.string.blocking_contacts,
                            BlockStep.CONVERSATIONS to R.string.blocking_conversations
                        ).forEach { (destination, label) ->
                            SettingsSelectionCard(stringResource(label), "", false, {
                                goTo(destination)
                                if (destination == BlockStep.CONTACTS && !contactsGranted) requestContacts()
                            }, actionButton = true)
                        }
                    }
                    BlockStep.MANUAL -> {
                        MethodTabs(method) { if (!busy) { viewModel.tick(); method = it } }
                        if (method == BlockMethod.SYSTEM) {
                            BlockText(stringResource(R.string.blocking_system_delivery))
                            SystemBlocklistNotice(system.access, viewModel, onMessage)
                        }
                        SettingsTextField(
                            input, { input = it; result = null }, stringResource(R.string.blocking_input_label),
                            Modifier.fillMaxWidth(), minLines = 3, maxLines = 6, enabled = !busy,
                            placeholder = stringResource(R.string.blocking_input_hint)
                        )
                        ValidationSummary(validation, input.isNotBlank())
                        if (method == BlockMethod.LOCAL && validation?.entered == 1) {
                            SettingsTextField(
                                label, { label = it }, stringResource(R.string.block_sender_label),
                                Modifier.fillMaxWidth(), enabled = !busy, singleLine = true
                            )
                        }
                    }
                    BlockStep.SENDER -> {
                        if (locallyBlocked || systemRows.isNotEmpty()) {
                            BlockText(stringResource(when {
                                locallyBlocked && systemRows.isNotEmpty() -> R.string.blocking_both_status
                                locallyBlocked -> R.string.blocking_local_status
                                else -> R.string.blocking_system_status
                            }))
                        }
                        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (conversation?.isGroup == true) {
                                if (!locallyBlocked) SettingsSelectionCard(
                                    stringResource(R.string.blocking_group_local),
                                    stringResource(R.string.blocking_group_local_desc),
                                    selectedAction == R.string.blocking_group_local,
                                    { if (!busy) action = R.string.blocking_group_local }
                                )
                                SettingsSelectionCard(
                                    stringResource(R.string.blocking_participants),
                                    stringResource(R.string.blocking_group_hint), false,
                                    { if (!busy) goTo(BlockStep.CONVERSATIONS) }, actionButton = true
                                )
                            } else {
                                val defaultAction = options.firstOrNull()?.takeIf { selectedMethod == method &&
                                    ((method == BlockMethod.LOCAL && locallyBlocked) ||
                                        (method == BlockMethod.SYSTEM && systemRows.isNotEmpty())) }
                                LaunchedEffect(defaultAction) {
                                    if (action == null && defaultAction != null) action = defaultAction
                                }
                                if (!locallyBlocked) SettingsSelectionCard(
                                    stringResource(R.string.blocking_local_title),
                                    stringResource(R.string.blocking_local_desc),
                                    selectedMethod == BlockMethod.LOCAL, { if (!busy) { method = BlockMethod.LOCAL; action = null } },
                                    descriptionMaxLines = 4
                                )
                                if (systemRows.isEmpty()) SettingsSelectionCard(
                                    stringResource(R.string.blocking_system_title),
                                    stringResource(R.string.blocking_system_desc),
                                    selectedMethod == BlockMethod.SYSTEM, { if (!busy) { method = BlockMethod.SYSTEM; action = null } },
                                    descriptionMaxLines = 4
                                )
                            }
                            options.forEach { option ->
                                SettingsSelectionCard(stringResource(option), "", selectedAction == option,
                                    { if (!busy) action = option })
                            }
                        }
                        if (selectedMethod == BlockMethod.SYSTEM) {
                            BlockText(stringResource(R.string.blocking_system_delivery))
                            SystemBlocklistNotice(system.access, viewModel, onMessage)
                        }
                        if (candidates == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else if (conversation?.isGroup == false && sender == null) {
                            BlockText(pluralStringResource(R.plurals.blocking_unsupported_count, 1, 1))
                        } else ValidationSummary(validation, show = false)
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
internal fun MethodTabs(method: BlockMethod, animateSelection: Boolean = false, onSelect: (BlockMethod) -> Unit) {
    val theme = LocalFlowTheme.current
    SegmentedTabRow(Modifier.selectableGroup()) {
        BlockMethod.entries.forEach { tab ->
            SegmentedTabPill(stringResource(tab.tabLabel()), method == tab, { onSelect(tab) },
                Modifier.weight(1f).semantics { selected = method == tab },
                animateSelection = animateSelection,
                selectedTextColor = if (animateSelection) theme.readableAccentText else androidx.compose.ui.graphics.Color.White
            )
        }
    }
}

@Composable
private fun ValidationSummary(
    validation: BlockValidation?, show: Boolean, detailed: Boolean = true, counts: Boolean = true
) {
    if (validation == null) {
        if (show) LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    if (validation.overLimit) {
        BlockText(stringResource(R.string.blocking_limit, BLOCK_BATCH_LIMIT))
        return
    }
    if (show && counts && validation.entered > 0) {
        BlockText(stringResource(R.string.blocking_entry_count, validation.entered, validation.ready.size, validation.already))
    }
    if (counts && validation.duplicates > 0) {
        BlockText(pluralStringResource(R.plurals.blocking_duplicate_count, validation.duplicates, validation.duplicates))
    }
    listOf(
        R.plurals.blocking_invalid_count to validation.invalid,
        R.plurals.blocking_unsupported_count to validation.unsupported
    ).forEach { (label, entries) ->
        if (entries.isEmpty()) return@forEach
        BlockText(pluralStringResource(label, entries.size, entries.size))
        if (detailed) {
            var expanded by remember(entries) { mutableStateOf(false) }
            BlockText(entries.take(5).joinToString("\n") { it.take(120) })
            if (expanded) {
                LazyColumn(Modifier.heightIn(max = 144.dp)) {
                    items(entries.drop(5)) { entry -> BlockText(entry.take(120)) }
                }
            } else if (entries.size > 5) {
                TextButton(onClick = { expanded = true }) {
                    Text(stringResource(R.string.blocking_review_more, entries.size - 5), color = LocalFlowTheme.current.accent)
                }
            }
        }
    }
    if (detailed && validation.unsupported.isNotEmpty()) BlockText(stringResource(R.string.blocking_unsupported_hint))
}

@Composable
internal fun BlockText(text: String) {
    Text(text, color = LocalFlowTheme.current.textSecondary, fontSize = scaledSp(13f))
}

@Composable
internal fun BlockingButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val theme = LocalFlowTheme.current
    Button(onClick, Modifier.fillMaxWidth(), enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = theme.accent, contentColor = theme.accentText)) {
        Text(label)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BlockingRow(
    name: String?,
    number: String,
    photo: String?,
    subtitle: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)?,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    compactPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    trailing: @Composable () -> Unit
) {
    val theme = LocalFlowTheme.current
    Row(
        modifier.fillMaxWidth().then(
            if (onClick == null) Modifier else Modifier.semantics { this.selected = selected }.combinedClickable(
                enabled = enabled, role = if (onLongClick == null) Role.Checkbox else Role.Button,
                onClick = onClick, onLongClick = onLongClick
            )
        ).then(
            if (compact) Modifier.heightIn(min = 64.dp).padding(compactPadding)
            else Modifier.padding(vertical = 8.dp)
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ContactAvatar(name, number, photo, size = 40.dp)
        Column(Modifier.weight(1f)) {
            name?.takeIf { it != number }?.let {
                Text(it, color = theme.textPrimary, fontSize = scaledSp(15f),
                    maxLines = if (compact) 1 else Int.MAX_VALUE, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            Text(number, color = if (name == null) theme.textPrimary else theme.textSecondary,
                fontSize = scaledSp(if (compact && name == null) 15f else 13f),
                maxLines = if (compact) 1 else Int.MAX_VALUE, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                style = LocalTextStyle.current.copy(textDirection = TextDirection.ContentOrLtr))
            subtitle?.let { BlockText(it) }
        }
        if (selected && onLongClick != null) Checkbox(checked = true, onCheckedChange = null)
        trailing()
    }
}
