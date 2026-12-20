package com.flowmessage.ui.screens.home

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import com.flowmessage.ui.screens.settings.SegmentedTabPill
import com.flowmessage.ui.screens.settings.SegmentedTabRow
import com.flowmessage.ui.screens.settings.SettingsDimensions
import com.flowmessage.ui.screens.settings.SettingsTextField
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.flowmessage.R
import com.flowmessage.data.model.*
import com.flowmessage.ui.theme.LocalFlowTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RuleEditor(
    initial: InboxRule, rules: List<InboxRule>, sims: List<SimCardInfo>,
    simNames: List<String>, loadContacts: suspend () -> List<DeviceContact>, onClose: () -> Unit,
    onDelete: () -> Unit, save: (InboxRule, Int) -> Unit
) {
    val theme = LocalFlowTheme.current
    var rule by remember { mutableStateOf(initial) }
    var position by remember { mutableIntStateOf(rules.indexOf(initial).takeIf { it >= 0 } ?: rules.size) }
    var query by remember { mutableStateOf("") }
    val contacts by produceState(emptyList<DeviceContact>()) {
        value = withContext(Dispatchers.IO) { runCatching { loadContacts() }.getOrDefault(emptyList()) }
    }
    val reserved = HomeMessageFilter.entries.map { stringResource(it.labelRes) } + simNames
    val name = rule.name.trim()
    val duplicate = reserved.any { it.equals(name, true) } ||
        rules.any { it.id != rule.id && it.name.equals(name, true) }
    val valid = name.isNotEmpty() && !duplicate && (rule.subscription != null ||
        listOf(rule.senders, rule.include, rule.exclude).any { value -> value.any { it != ',' && !it.isWhitespace() } })
    Column(
        Modifier.fillMaxWidth().padding(horizontal = SettingsDimensions.ModalHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            Modifier.weight(1f, false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            @Composable fun field(value: String, title: Int, change: (String) -> Unit) {
                SettingsTextField(
                    value = value, onValueChange = change, label = stringResource(title),
                    singleLine = true, isError = title == R.string.profile_name && duplicate
                )
            }
            field(rule.name, R.string.profile_name) { rule = rule.copy(name = it) }
            field(query, R.string.search_contacts) { query = it }
            if (query.isNotBlank()) {
                val results = remember(query, contacts) {
                    contacts.asSequence().filter { it.phoneNumber != null &&
                        (it.name.contains(query, true) || it.phoneNumber.contains(query)) }.take(5).toList()
                }
                results.forEach { contact ->
                    TextButton(onClick = {
                        rule = rule.copy(senders = listOf(rule.senders, contact.phoneNumber.orEmpty())
                            .filter(String::isNotBlank).joinToString(", "))
                        query = ""
                    }) { Text(contact.name + " · " + contact.phoneNumber, color = theme.accent) }
                }
            }
            field(rule.senders, R.string.block_sender) { rule = rule.copy(senders = it) }
            val selected = rule.senders.split(',').map(String::trim).filter(String::isNotEmpty).distinct()
            if (selected.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                selected.forEach { sender ->
                    InputChip(true, { rule = rule.copy(senders = (selected - sender).joinToString(", ")) },
                        { Text("$sender ×", color = theme.textPrimary) }, shape = CircleShape,
                        colors = InputChipDefaults.inputChipColors(selectedContainerColor = theme.hoverBg))
                }
            }
            field(rule.include, R.string.inbox_include) { rule = rule.copy(include = it) }
            field(rule.exclude, R.string.inbox_exclude) { rule = rule.copy(exclude = it) }
            Text(stringResource(R.string.inbox_commas), Modifier.padding(horizontal = 16.dp),
                color = theme.textSecondary, style = MaterialTheme.typography.bodySmall)
            SegmentedTabRow {
                for (all in listOf(false, true)) {
                    SegmentedTabPill(
                        label = stringResource(if (all) R.string.inbox_all else R.string.inbox_any),
                        selected = rule.all == all, onClick = { rule = rule.copy(all = all) },
                        modifier = Modifier.weight(1f), selectedTextColor = theme.accentText, animateSelection = true
                    )
                }
            }
            if (sims.isNotEmpty() || rule.subscription != null) SegmentedTabRow {
                SegmentedTabPill(
                    stringResource(R.string.home_all) + " · SIM", rule.subscription == null,
                    { rule = rule.copy(subscription = null) }, Modifier.weight(1f),
                    selectedTextColor = theme.accentText, animateSelection = true
                )
                sims.forEach { sim ->
                    SegmentedTabPill(
                        stringResource(R.string.chat_sim_number, sim.slotIndex + 1), rule.subscription == sim.subId,
                        { rule = rule.copy(subscription = sim.subId) }, Modifier.weight(1f),
                        selectedTextColor = theme.accentText, animateSelection = true
                    )
                }
            }
            if (initial in rules) Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = theme.dangerColor) }
                if (rules.size > 1) {
                    Spacer(Modifier.weight(1f))
                    TextButton({ position-- }, enabled = position > 0) { Text("↑") }
                    Text("${position + 1} / ${rules.size}", color = theme.textSecondary)
                    TextButton({ position++ }, enabled = position < rules.lastIndex) { Text("↓") }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(onClick = onClose, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = theme.hoverBg, contentColor = theme.textPrimary)
            ) { Text(stringResource(R.string.cancel)) }
            Button(
                onClick = { save(rule.copy(name = name), position) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp), enabled = valid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.accent, contentColor = theme.accentText,
                    disabledContainerColor = theme.hoverBg, disabledContentColor = theme.textMuted
                )
            ) { Text(stringResource(R.string.save)) }
        }
    }
}
