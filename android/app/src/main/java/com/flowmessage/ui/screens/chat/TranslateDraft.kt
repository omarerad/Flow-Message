package com.flowmessage.ui.screens.chat

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.flowmessage.ui.components.ReminderPrimaryButton
import com.flowmessage.ui.theme.scaledSp
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.text.style.TextDirection
import com.flowmessage.R
import com.flowmessage.translation.*
import com.flowmessage.ui.components.SettingsRow
import com.flowmessage.ui.screens.settings.*
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
internal fun ChatTranslation.DraftPreview(
    text: String,
    replace: (String, String) -> Unit,
    openPacks: () -> Unit,
    save: (String) -> Unit
) {
    var page by remember { mutableIntStateOf(R.string.tr_draft) }
    var from by remember { mutableStateOf<String?>(null) }
    var to by remember { mutableStateOf(identity?.let { prefs.outgoing[it] } ?: target.orEmpty()) }
    var result by remember(text, from, to) { mutableStateOf<Outcome?>(null) }
    var translating by remember(text, from, to) { mutableStateOf(false) }
    val dismiss = { draft = null }
    val back = { page = R.string.tr_draft }
    val destination = to.ifEmpty { Packs.system() }
    val ready = (result as? Outcome.Ready)?.result
    val detected = from ?: ready?.source ?: (result as? Outcome.Missing)?.source
    val translate = {
        result = null
        translating = true
    }
    LaunchedEffect(text, from, destination, translating) {
        if (!translating || destination == null) return@LaunchedEffect
        result = session.run(Original("draft", text), destination, from, draft = true)
        translating = false
    }
    when (page) {
        R.string.tr_from -> LanguageSheet(page, setOf(from.orEmpty()), dismiss, back) {
            from = it.ifEmpty { null }
            back()
        }
        R.string.tr_to -> DestinationSheet(Original("draft", text), detected, destination, dismiss, openPacks, back) { code, _ ->
            to = code
            back()
        }
        R.string.tr_get -> (result as? Outcome.Missing)?.let { missing ->
            PackConfirmation(PackRequest(missing.codes), prefs.wifi, back) {
                if (it) translate() else result = Outcome.Failed
                back()
            }
        }
        else -> {
            val theme = LocalFlowTheme.current
            val padding = SettingsDimensions.ModalHorizontalPadding
            SettingsSelectionModal(true, str(R.string.tr_draft), "", onDismiss = dismiss,
                readableSurface = true, bottomContent = {
                    Row(Modifier.fillMaxWidth().padding(horizontal = padding)
                        .padding(top = SettingsDimensions.BetweenCardsSpacing),
                        horizontalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = dismiss) { Text(str(R.string.cancel), color = theme.textPrimary) }
                        when (val state = result) {
                            is Outcome.Missing -> ReminderPrimaryButton(str(R.string.tr_download)) { page = R.string.tr_get }
                            is Outcome.Ready -> ReminderPrimaryButton(str(R.string.tr_replace)) {
                                replace(text, state.result.text)
                                save(to)
                                dismiss()
                            }
                            else -> ReminderPrimaryButton(str(R.string.tr_title),
                                enabled = !translating && destination != null && from != destination,
                                onClick = translate)
                        }
                    }
                }) {
                androidx.compose.foundation.lazy.LazyColumn(Modifier.padding(horizontal = padding),
                    verticalArrangement = Arrangement.spacedBy(SettingsDimensions.BetweenCardsSpacing)) {
                    item {
                        TranslationCard {
                            SettingsRow(str(R.string.tr_from), detected?.let(::languageName) ?: str(R.string.tr_detect),
                                icon = Icons.Outlined.Subject, hugeIcon = R.drawable.hi_text_align_left,
                                onClick = { page = R.string.tr_from })
                            SettingsRow(str(R.string.tr_to), destination?.let(::languageName) ?: str(R.string.tr_unsupported),
                                icon = Icons.Outlined.Translate, hugeIcon = R.drawable.hi_language_circle,
                                showDivider = false, onClick = { page = R.string.tr_to })
                        }
                    }
                    item {
                        TranslationCard {
                            Column(Modifier.padding(SettingsDimensions.ScreenHorizontalPadding),
                                verticalArrangement = Arrangement.spacedBy(SettingsDimensions.ModalListItemSpacing)) {
                                PreviewText(R.string.tr_original, text)
                                if (translating || result != null || from != null && from == destination)
                                    HorizontalDivider(color = theme.border)
                                when (val state = result) {
                                    null -> if (translating) PackProgress() else if (from != null && from == destination)
                                        Text(str(R.string.tr_same), color = theme.textSecondary)
                                    Outcome.Unknown -> Text(str(R.string.tr_choose_source), color = theme.textSecondary)
                                    Outcome.Same -> Text(str(R.string.tr_same), color = theme.textSecondary)
                                    Outcome.Failed -> Text(str(R.string.tr_error), color = theme.dangerColor)
                                    is Outcome.Missing -> Text(str(R.string.tr_get) + " · " +
                                        state.codes.joinToString { languageName(it) }, color = theme.textSecondary)
                                    is Outcome.Ready -> {
                                        PreviewText(R.string.tr_section, state.result.text)
                                        TranslationBadge()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewText(label: Int, body: String) {
    val theme = LocalFlowTheme.current
    Text(str(label), fontSize = scaledSp(13f), fontWeight = FontWeight.SemiBold, color = theme.textSecondary)
    Text(body, modifier = Modifier.fillMaxWidth(), color = theme.textPrimary, fontSize = scaledSp(15f),
        style = androidx.compose.material3.LocalTextStyle.current.copy(textDirection = TextDirection.Content))
}
