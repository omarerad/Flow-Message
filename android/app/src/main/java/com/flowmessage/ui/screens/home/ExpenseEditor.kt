package com.flowmessage.ui.screens.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.flowmessage.R
import com.flowmessage.data.model.ExpenseEdit
import com.flowmessage.data.repository.impl.DatedMovement
import com.flowmessage.ui.components.StyledSwitch
import com.flowmessage.ui.theme.LocalFlowTheme
import java.util.Currency
import java.util.Locale

@Composable
internal fun ExpenseEditor(record: DatedMovement, close: () -> Unit, save: (ExpenseEdit?, Boolean) -> Unit) {
    val theme = LocalFlowTheme.current
    val m = record.movement
    val initial = when {
        m.refund -> "refund"
        m.income.signum() > 0 -> "income"
        m.incoming -> "incoming"
        m.withdrawal -> "withdrawal"
        m.expense > m.fees -> "expense"
        else -> "out"
    }
    var kind by remember { mutableStateOf(record.edit?.kind ?: initial) }
    var amount by remember { mutableStateOf(m.amount.toPlainString()) }
    var currency by remember { mutableStateOf(m.currency) }
    var excluded by remember { mutableStateOf(record.excluded) }
    var separate by remember { mutableStateOf(record.edit?.separate == true) }
    val value = amount.replace(',', '.').toBigDecimalOrNull()
    val units = runCatching { Currency.getInstance(currency).defaultFractionDigits }.getOrDefault(-1)
    val valid = value != null && value.signum() > 0 && value.scale() in 0..units &&
        value.precision() <= 18 && amount.none { it == 'e' || it == 'E' }
    AlertDialog(onDismissRequest = close, containerColor = theme.surfaceSolid,
        title = { Text(stringResource(R.string.info_edit), color = theme.textPrimary) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val colors = OutlinedTextFieldDefaults.colors(focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary, focusedLabelColor = theme.accent,
                    unfocusedLabelColor = theme.textSecondary)
                OutlinedTextField(amount, { amount = it.take(22) }, singleLine = true, colors = colors,
                    label = { Text(stringResource(R.string.inbox_amount)) })
                OutlinedTextField(currency, { currency = it.uppercase(Locale.ROOT).take(3) }, singleLine = true,
                    colors = colors, label = { Text(stringResource(R.string.inbox_currency)) })
                for ((key, label) in listOf("expense" to R.string.inbox_expenses, "income" to R.string.inbox_income,
                    "incoming" to R.string.inbox_incoming, "out" to R.string.inbox_out,
                    "internal" to R.string.inbox_internal, "refund" to R.string.inbox_refunds,
                    "withdrawal" to R.string.inbox_withdrawals)) {
                    TextButton({ kind = key }, Modifier.fillMaxWidth()) {
                        Text(stringResource(label), Modifier.weight(1f), color = theme.textPrimary)
                        RadioButton(kind == key, null)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.inbox_ignore), Modifier.weight(1f), color = theme.textPrimary)
                    StyledSwitch(excluded, { excluded = it })
                }
                if (m.reference != null || separate) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.inbox_separate), Modifier.weight(1f), color = theme.textPrimary)
                    StyledSwitch(separate, { separate = it })
                }
                TextButton({ save(null, false) }) { Text(stringResource(R.string.common_reset)) }
            }
        },
        confirmButton = { TextButton({
            val edit = if (value == m.amount && currency == m.currency && kind == initial && !separate) record.edit
                else ExpenseEdit(value!!.toPlainString(), currency, kind, separate)
            save(edit, excluded)
        }, enabled = valid || (excluded && value == m.amount)) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } })
}
