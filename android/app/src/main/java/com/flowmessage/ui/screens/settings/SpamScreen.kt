package com.flowmessage.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.flowmessage.R
import com.flowmessage.data.local.SpamMetadata
import com.flowmessage.data.local.SpamMetadataDao
import com.flowmessage.data.model.Message
import com.flowmessage.data.repository.SmsRepository
import com.flowmessage.ui.components.ContactAvatar
import com.flowmessage.ui.theme.LocalFlowTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import com.flowmessage.system.PrivacyController
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch

internal data class SpamReviewRow(val metadata: SpamMetadata, val message: Message, val sender: String, val photoUri: String?) {
    val key: String get() = "${metadata.messageId}:${metadata.messageTime}"
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class SpamReviewViewModel @Inject constructor(
    private val dao: SpamMetadataDao,
    private val repository: SmsRepository,
    private val privacy: PrivacyController
) : ViewModel() {
    val privacyState = privacy.state
    val reports = combine(dao.observeReports(), privacy.state) { rows, policy ->
        rows.filter { policy.ready && !policy.unavailable && !policy.isChatLocked(it.threadId) }
    }.mapLatest { rows ->
        rows.groupBy { it.threadId }.flatMap { (thread, entries) ->
            val conversation = repository.getCachedConversation(thread)
            val messages = repository.getMessagesForThread(thread).associateBy { it.id to it.dateTimestamp }
            entries.mapNotNull { entry ->
                messages[entry.messageId to entry.messageTime]?.let {
                    SpamReviewRow(
                        entry, it, conversation?.takeUnless { it.isGroup }?.title ?: it.senderAddress.orEmpty(),
                        conversation?.takeUnless { it.isGroup }?.photoUri
                    )
                }
            }
        }.sortedByDescending { it.metadata.messageTime }
    }

    suspend fun restore(rows: List<SpamMetadata>) = dao.restoreAll(rows)
}

@Composable
internal fun SpamScreen(
    onBack: () -> Unit,
    onOpenMessage: (SpamMetadata) -> Unit,
    viewModel: SpamReviewViewModel = hiltViewModel()
) {
    val reports by viewModel.reports.collectAsStateWithLifecycle(initialValue = null)
    val privacy by viewModel.privacyState.collectAsStateWithLifecycle()
    val theme = LocalFlowTheme.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var error by remember { mutableStateOf(false) }
    val rows = remember(reports, privacy) {
        reports.orEmpty().filter { privacy.ready && !privacy.unavailable && !privacy.isChatLocked(it.metadata.threadId) }
    }
    val visibleRows = remember(rows, query) {
        val term = query.trim()
        rows.filter { it.sender.contains(term, true) || it.message.text.contains(term, true) ||
            it.message.subject?.contains(term, true) == true }
    }
    fun toggle(key: String) {
        selected = ArrayList(if (key in selected) selected - key else selected + key)
    }
    BackHandler(selected.isNotEmpty()) { selected = arrayListOf() }
    SenderPageBackground {
        SettingsPageLayout(title = stringResource(R.string.spam_folder), onBack = onBack) { top ->
            LazyColumn(
                Modifier.fillMaxSize().navigationBarsPadding().imePadding(),
                contentPadding = PaddingValues(start = SenderPagePadding, end = SenderPagePadding, top = top, bottom = 20.dp)
            ) {
                item {
                    SenderSearch(query, { query = it }, Modifier.padding(vertical = 12.dp))
                    if (selected.isNotEmpty()) {
                        TextButton(onClick = {
                            val targets = rows.filter { it.key in selected }.map { it.metadata }
                            scope.launch {
                                try {
                                    viewModel.restore(targets)
                                    selected = arrayListOf()
                                    error = false
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    error = true
                                }
                            }
                        }) { Text(stringResource(R.string.spam_not_spam), color = theme.accent) }
                    }
                    if (error) SenderDescription(stringResource(R.string.spam_update_failed))
                    if (reports != null && visibleRows.isEmpty()) {
                        SenderEmptyState(stringResource(if (query.isBlank()) R.string.spam_folder_empty else R.string.blocking_no_matches))
                    }
                }
                items(visibleRows, key = { it.key }) { row ->
                    SettingsGroupCard {
                        Row(
                            Modifier.fillMaxWidth().combinedClickable(
                                onClick = { if (selected.isEmpty()) onOpenMessage(row.metadata) else toggle(row.key) },
                                onLongClick = { toggle(row.key) }
                            ).padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (selected.isNotEmpty()) Checkbox(row.key in selected, { toggle(row.key) })
                            ContactAvatar(row.sender, row.message.senderAddress, row.photoUri, size = 40.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(row.sender.ifBlank { stringResource(R.string.spam_unknown_sender) }, color = theme.textPrimary)
                                Text(
                                    row.message.subject?.takeIf(String::isNotBlank) ?: row.message.text,
                                    color = theme.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis
                                )
                                Text(row.message.timestamp, color = theme.textSecondary)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}
