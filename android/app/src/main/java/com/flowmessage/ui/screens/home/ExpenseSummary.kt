package com.flowmessage.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.flowmessage.R
import com.flowmessage.data.model.*
import com.flowmessage.data.model.HomeMessageFilter.Companion as Tabs
import com.flowmessage.data.repository.impl.DatedMovement
import com.flowmessage.ui.screens.settings.SettingsSelectionModal
import com.flowmessage.ui.screens.settings.SettingsSelectionCard
import com.flowmessage.ui.screens.settings.SettingsDimensions
import com.flowmessage.ui.theme.LocalFlowTheme
import com.flowmessage.ui.theme.scaledSp
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class ExpenseState {
    var period by mutableStateOf(Tabs.THIS_MONTH)
    var custom by mutableStateOf<MessageDateRange?>(null)
    var currency by mutableStateOf<String?>(null)
    var choosingPeriod by mutableStateOf(false)
    var expanded by mutableStateOf(false)
    val editor = HomeDateFilterEditor()
}

@Composable
internal fun ExpenseSummary(
    page: com.flowmessage.data.repository.impl.InboxPage, state: ExpenseState, masked: Boolean,
    hide: (Boolean) -> Unit, details: Boolean = false,
    save: ((DatedMovement, ExpenseEdit?, Boolean) -> Unit)? = null, open: (DatedMovement) -> Unit = {}
) {
    val theme = LocalFlowTheme.current
    if (details && state.choosingPeriod) {
        SettingsSelectionModal(true, stringResource(R.string.tab_date), "",
            onDismiss = { state.choosingPeriod = false }, isolateBackdrop = true,
            dismissOnHandleDrag = true, respectStatusBar = true) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = SettingsDimensions.ModalHorizontalPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(listOf(Tabs.TODAY, Tabs.THIS_WEEK, Tabs.THIS_MONTH, Tabs.MONTH, Tabs.THIS_YEAR, Tabs.RANGE)) { option ->
                    SettingsSelectionCard(
                        title = stringResource(option.labelRes), description = "",
                        isSelected = option == state.period, showSelectedBorder = true,
                        onClick = {
                            state.choosingPeriod = false
                            if (option == Tabs.RANGE) {
                                state.editor.load(state.custom)
                                state.editor.visible = true
                            } else state.period = option
                        }
                    )
                }
            }
        }
        return
    }
    val records = page.movements
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val choices = remember(records) { records.map { it.movement.currency }.distinct().sorted() }
    val code = state.currency?.takeIf { it in choices } ?: choices.firstOrNull()
    val formatter = remember(code, locale) {
        NumberFormat.getCurrencyInstance(locale).apply {
            if (code != null) {
                currency = Currency.getInstance(code)
                maximumFractionDigits = currency!!.defaultFractionDigits.coerceAtLeast(0)
                minimumFractionDigits = 0
                // Keep the locale's digit grouping and symbol placement even when it falls back to the ISO code.
                if (code == "BDT" && this is java.text.DecimalFormat) {
                    decimalFormatSymbols = decimalFormatSymbols.apply { currencySymbol = "৳" }
                }
            }
        }
    }
    fun money(value: BigDecimal) = when {
        masked -> "••••••"
        code == null -> "—"
        else -> formatter.format(value)
    }
    val period = state.period
    val bounds = period.bounds(today, zone, locale) ?: state.custom?.bounds(zone) ?: return
    val start = Instant.ofEpochMilli(bounds.startMillis).atZone(zone).toLocalDate()
    val end = minOf(today, Instant.ofEpochMilli(bounds.endExclusiveMillis - 1).atZone(zone).toLocalDate())
    val length = ChronoUnit.DAYS.between(start, end).coerceAtLeast(0)
    val previous = when (period) {
        Tabs.THIS_MONTH, Tabs.MONTH -> start.minusMonths(1)
        Tabs.THIS_YEAR -> start.minusYears(1)
        Tabs.THIS_WEEK -> start.minusWeeks(1)
        else -> start.minusDays(length + 1)
    }
    fun calculate() = totals(records, code.orEmpty(), start, end) to
        totals(records, code.orEmpty(), previous, minOf(start.minusDays(1), previous.plusDays(length)))
    val summary = key(records, code, start, end, previous) {
        // Small ledgers fit in the first composition. Keep large sorts off the UI thread.
        if (records.size <= 64) remember { calculate() }
        else produceState<Pair<ExpenseTotals, ExpenseTotals>?>(null) {
            value = withContext(Dispatchers.Default) { calculate() }
        }.value
    }
    val current = summary?.first
    val prior = summary?.second
    var currencies by remember { mutableStateOf(false) }
    val incomplete = remember(page.unrecognized, start, end) {
        page.unrecognized.keys.any { it in start..end }
    }
    @Composable fun line(label: Int, value: BigDecimal?) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), Modifier.weight(1f), color = theme.textSecondary, fontSize = scaledSp(13f))
            Text(value?.let(::money) ?: "—", Modifier.weight(1f), color = theme.textPrimary, fontSize = scaledSp(14f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
    if (details) {
        var editing by remember { mutableStateOf<DatedMovement?>(null) }
        val recordToEdit = editing
        if (!masked && recordToEdit != null && save != null) {
            ExpenseEditor(recordToEdit, { editing = null }) { edit, excluded ->
                editing = null
                save(recordToEdit, edit, excluded)
            }
        }
        SettingsSelectionModal(state.expanded || state.editor.visible, stringResource(R.string.tab_transactions),
            stringResource(R.string.inbox_estimate), onDismiss = { state.expanded = false; state.editor.visible = false }) {
            if (state.editor.visible) {
                HomeDateFilterCard(state.editor, null, {}, {
                    state.custom = it
                    state.period = Tabs.RANGE
                    state.editor.visible = false
                }, { state.editor.visible = false })
            } else if (current != null) {
                val highest = remember(current) { current.records.maxOfOrNull { it.movement.expense } ?: BigDecimal.ZERO }
                val average = current.spending.divide(BigDecimal.valueOf(length + 1),
                    formatter.maximumFractionDigits, java.math.RoundingMode.HALF_UP)
                val review = remember(records, start, end, code) {
                    records.filter { it.day in start..end && it.movement.currency == code }
                }
                val included = remember(current) { current.records.mapTo(hashSetOf()) { it.message } }
                LazyColumn(Modifier.padding(horizontal = 20.dp)) {
                    item {
                        if (choices.size > 1) Box {
                            TextButton({ currencies = true }) {
                                Text(stringResource(R.string.inbox_currency) + " · " + code + " ▾", color = theme.accent)
                            }
                            DropdownMenu(currencies, { currencies = false }) {
                                choices.forEach { currency ->
                                    DropdownMenuItem({ Text(currency) }, {
                                        state.currency = currency
                                        currencies = false
                                    })
                                }
                            }
                        }
                        if (incomplete) Text(stringResource(R.string.inbox_incomplete), color = theme.textSecondary)
                        else if (current.records.isEmpty()) Text(stringResource(R.string.inbox_none), color = theme.textSecondary)
                        line(R.string.inbox_total, current.spending)
                        line(R.string.inbox_previous, prior?.takeIf { it.records.isNotEmpty() }?.spending)
                        line(R.string.inbox_average, average)
                        line(R.string.inbox_net, current.incoming - current.out)
                        line(R.string.inbox_highest, highest)
                        line(R.string.inbox_income, current.income)
                        line(R.string.inbox_out, current.out)
                        line(R.string.inbox_incoming, current.incoming)
                        line(R.string.inbox_fees, current.fees)
                        line(R.string.inbox_refunds, current.refunds)
                        line(R.string.inbox_transfers, current.transfers)
                        line(R.string.inbox_withdrawals, current.withdrawals)
                        Text(stringResource(R.string.tab_transactions) + " · " + current.records.size, color = theme.textPrimary)
                    }

                    items(review, key = { it.message }) { record ->
                        Row(Modifier.fillMaxWidth().clickable {
                            state.expanded = false
                            open(record)
                        }.padding(vertical = 14.dp)) {
                            Text(record.day.toString(), Modifier.weight(1f), color = theme.textSecondary)
                            val counted = record.message in included
                            Text(money(record.movement.amount), color = theme.textPrimary,
                                textDecoration = if (counted) null else androidx.compose.ui.text.style.TextDecoration.LineThrough)
                            if (!masked) TextButton({ editing = record }) {
                                Text(stringResource(R.string.info_edit), color = theme.accent)
                            }
                        }
                    }
                }
            }
        }
        return
    }
    fun display(value: BigDecimal?) = if (value == null || (incomplete && current?.records.isNullOrEmpty())) "—" else money(value)
    ExpenseBanner(
        state = state,
        masked = masked,
        onToggle = { hide(!masked) },
        spending = display(current?.spending),
        income = display(current?.income),
        outgoing = display(current?.out),
        daily = if (masked) emptyList() else current?.daily.orEmpty()
    )
}
