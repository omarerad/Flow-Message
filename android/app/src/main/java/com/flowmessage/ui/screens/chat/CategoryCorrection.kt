package com.flowmessage.ui.screens.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import com.flowmessage.data.model.*
import com.flowmessage.ui.components.StyledSwitch
import com.flowmessage.ui.theme.LocalFlowTheme

@Composable
internal fun CategoryCorrection(message: Message, settings: AppSettings, save: (Message, String?, Boolean) -> Unit) {
    val key = "${message.id}:${message.dateTimestamp}"
    var open by remember(key) { mutableStateOf(false) }
    val theme = LocalFlowTheme.current
    TextButton({ open = true }) { Text(stringResource(R.string.inbox_category), color = theme.accent) }
    if (!open) return
    var selected by remember { mutableStateOf(settings.inboxOverrides[key]) }
    var excluded by remember { mutableStateOf(key in settings.expenseExclusions) }
    AlertDialog(
        onDismissRequest = { open = false },
        containerColor = theme.surfaceSolid,
        title = { Text(stringResource(R.string.inbox_category), color = theme.textPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val options = listOf(null to R.string.backup_record_auto) +
                    HomeMessageFilter.smart.map { it.id to it.labelRes } + ("" to R.string.inbox_uncategorized)
                for ((id, title) in options) {
                    TextButton({ selected = id }, Modifier.fillMaxWidth()) {
                        Text(stringResource(title), Modifier.weight(1f), color = theme.textPrimary)
                        RadioButton(selected == id, null)
                    }
                }
                if (settings.expenseSummary && HomeMessageFilter.TRANSACTIONS in settings.homeTabs) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.inbox_ignore), Modifier.weight(1f), color = theme.textPrimary)
                        StyledSwitch(excluded, { excluded = it })
                    }
                }
            }
        },
        confirmButton = { TextButton({ save(message, selected, excluded); open = false }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton({ open = false }) { Text(stringResource(R.string.cancel)) } }
    )
}
