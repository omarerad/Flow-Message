package com.flowmessage.ui.screens.settings

import android.app.Activity
import android.content.Intent
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.flowmessage.R
import com.flowmessage.system.AppLocales
import com.flowmessage.ui.components.ThemedModalOverlay
import com.flowmessage.ui.components.ToastHost
import com.flowmessage.ui.components.ToastType
import com.flowmessage.ui.components.rememberToastState
import com.flowmessage.ui.icons.AppIcon
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AllowedSendersScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    blockingViewModel: BlockingViewModel = hiltViewModel()
) {
    val theme = LocalFlowTheme.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val toast = rememberToastState()
    val settings by viewModel.settings.collectAsState()
    val message by viewModel.toastMessage.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var number by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    fun toggleSelected(id: String) {
        blockingViewModel.tick()
        selected = ArrayList(if (id in selected) selected - id else selected + id)
    }
    BackHandler(selected.isNotEmpty() && !adding) { selected = arrayListOf() }
    val configuration = LocalConfiguration.current
    val pickerError = remember(context, configuration) {
        AppLocales.localizedContext(context, SenderPageSystemLanguages).getString(R.string.blocking_contact_pick_error)
    }
    val listState = rememberLazyListState()
    val entries = remember(settings.exceptionEntries) {
        settings.exceptionEntries.map { BlockCandidate(it.id, it.number, it.name) }
    }
    val contacts = rememberSenderContacts(blockingViewModel, active = entries.isNotEmpty(), refreshKey = adding)
    val rows = rememberSenderRows(entries, contacts, query, blockingViewModel)

    LaunchedEffect(message) {
        message?.let {
            toast.show(it, type = ToastType.INFO)
            viewModel.clearToast()
        }
    }

    val pickNumber = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data?.takeIf { it.scheme == "content" }
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.query(uri, arrayOf(Phone.NUMBER), null, null, null)
                            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                    }.getOrNull()
                }
                if (picked.isNullOrBlank()) toast.show(pickerError, type = ToastType.ERROR)
                else number = picked
            }
        }
    }

    SenderPageBackground {
        SettingsPageLayout(
            title = stringResource(R.string.blocking_allowed_senders), onBack = onBack, headerBottomPadding = 16.dp
        ) { headerPadding ->
            Box(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .navigationBarsPadding().imePadding().clipToBounds()
            ) {
                val emptyKey = "no-exceptions"
                SenderGroupSurface(
                    listState,
                    rows.firstOrNull()?.id ?: emptyKey,
                    rows.lastOrNull()?.id ?: emptyKey,
                    Modifier.matchParentSize()
                )
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(
                        top = headerPadding + SettingsDimensions.ModalListItemSpacing,
                        bottom = SettingsDimensions.BetweenSectionsSpacing
                    )
                ) {
                    item(key = "exception-controls") {
                        Column(Modifier.padding(horizontal = SenderPagePadding).padding(bottom = SenderControlsBottomPadding)) {
                            SenderDescription(stringResource(R.string.spam_allowed_explanation), Modifier.padding(bottom = 16.dp))
                            SenderSectionHeading(
                                pluralStringResource(R.plurals.blocking_exception_count, entries.size, entries.size)
                            ) {
                                focus.clearFocus()
                                blockingViewModel.click()
                                number = ""
                                label = ""
                                adding = true
                            }
                            SenderSearch(query, { query = it }, Modifier.padding(top = SettingsDimensions.ModalListItemSpacing))
                            if (selected.isNotEmpty()) {
                                TextButton(onClick = {
                                    viewModel.removeExceptionEntries(selected.toSet())
                                    selected = arrayListOf()
                                }) {
                                    Text(stringResource(R.string.remove) + " (" + selected.size + ")", color = theme.dangerColor)
                                }
                            }
                        }
                    }
                    if (rows.isEmpty()) item(key = emptyKey, contentType = SenderRowContentType) {
                        SenderEmptyState(stringResource(if (query.isBlank()) R.string.block_empty_exceptions else R.string.blocking_no_matches))
                    }
                    itemsIndexed(rows, key = { _, row -> row.id }, contentType = { _, _ -> SenderRowContentType }) { index, row ->
                        Column(Modifier.padding(horizontal = SenderPagePadding)) {
                            BlockingRow(
                                name = row.name,
                                number = row.number,
                                photo = row.photo,
                                selected = row.id in selected,
                                onClick = { toggleSelected(row.id) }.takeIf { selected.isNotEmpty() },
                                onLongClick = { toggleSelected(row.id) },
                                modifier = Modifier.heightIn(min = SenderListRowMinHeight),
                                compact = true,
                                compactPadding = SenderListRowPadding
                            ) {
                                if (selected.isEmpty()) {
                                    IconButton(onClick = { viewModel.removeExceptionEntry(row.id) }) {
                                        AppIcon(Icons.Outlined.DeleteOutline, stringResource(R.string.remove),
                                            tint = theme.textSecondary, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            if (index < rows.lastIndex) SenderRowDivider(horizontalPadding = SenderPagePadding)
                        }
                    }
                }
            }
        }

        ThemedModalOverlay(visible = adding, onDismiss = { adding = false }, maxWidth = 350.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.block_add_exception), color = theme.textPrimary, fontSize = scaledSp(19f))
                SettingsTextField(number, { number = it }, stringResource(R.string.block_sender),
                    placeholder = stringResource(R.string.block_number_hint), singleLine = false, modifier = Modifier.fillMaxWidth())
                TextButton(onClick = {
                    blockingViewModel.click()
                    val intent = Intent(Intent.ACTION_PICK).apply { type = Phone.CONTENT_TYPE }
                    runCatching { pickNumber.launch(intent) }.onFailure {
                        toast.show(pickerError, type = ToastType.ERROR)
                    }
                }) { Text(stringResource(R.string.blocking_contacts), color = theme.accent) }
                SettingsTextField(label, { label = it }, stringResource(R.string.block_sender_label),
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                BlockingButton(stringResource(R.string.save), number.isNotBlank()) {
                    if (viewModel.addExceptionEntry(number, label)) adding = false
                }
                TextButton(onClick = { adding = false }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cancel), color = theme.textPrimary)
                }
            }
        }
        ToastHost(toast, Modifier.navigationBarsPadding())
    }
}
