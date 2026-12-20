package com.flowmessage.data.model

import com.flowmessage.data.repository.impl.DatedMovement
import java.math.BigDecimal
import java.time.LocalDate

@kotlinx.serialization.Serializable
data class ExpenseEdit(
    val amount: String, val currency: String, val kind: String, val separate: Boolean = false
) {
    fun applyTo(original: Movement): Movement {
        val value = amount.toBigDecimalOrNull()?.takeIf { it.signum() > 0 } ?: return original
        val zero = BigDecimal.ZERO
        val fees = if (original.currency == currency) original.fees else zero
        val credit = kind in listOf("income", "incoming", "refund")
        return original.copy(
            currency = currency, amount = value, fees = fees,
            expense = fees + if (kind == "expense") value else zero,
            income = if (kind == "income") value else zero,
            out = fees + if (credit || kind == "internal") zero else value,
            incoming = credit, refund = kind == "refund", withdrawal = kind == "withdrawal",
            reference = if (separate) null else original.reference
        )
    }
}

internal data class ExpenseTotals(
    val records: List<DatedMovement>,
    val spending: BigDecimal,
    val income: BigDecimal,
    val out: BigDecimal,
    val incoming: BigDecimal,
    val fees: BigDecimal,
    val refunds: BigDecimal,
    val withdrawals: BigDecimal,
    val transfers: BigDecimal,
    val daily: List<BigDecimal>
)

internal fun totals(records: List<DatedMovement>, currency: String, from: LocalDate, to: LocalDate): ExpenseTotals {
    val candidates = records.asSequence().filter { !it.excluded && it.movement.currency == currency }
        .sortedByDescending { it.movement.expense }.toList()
    val seen = mutableSetOf<List<Any>>()
    val unique = candidates.filter {
        val m = it.movement
        m.reference == null || seen.add(listOf(m.reference, m.amount.stripTrailingZeros(), m.refund, m.incoming))
    }
    val remaining = unique.filter { it.movement.reference != null && it.movement.expense > it.movement.fees }
        .associate { it.movement.reference to it.movement.amount }.toMutableMap()
    val period = unique.filter { it.day in from..to }
    val daily = sortedMapOf<LocalDate, BigDecimal>()
    val zero = BigDecimal.ZERO
    for (row in unique.sortedBy { it.time }) {
        val m = row.movement
        val adjustment = if (m.refund && m.reference != null) {
            val outstanding = remaining[m.reference] ?: zero
            val refund = m.amount.min(outstanding)
            remaining[m.reference] = outstanding - refund
            refund
        } else zero
        if (row.day in from..to) daily[row.day] = (daily[row.day] ?: zero) + m.expense - adjustment
    }
    val movements = period.map { it.movement }
    return ExpenseTotals(period, daily.values.sumOf { it }, movements.sumOf { it.income },
        movements.sumOf { it.out }, movements.filter { it.incoming }.sumOf { it.amount },
        movements.sumOf { it.fees }, movements.filter { it.refund }.sumOf { it.amount },
        movements.filter { it.withdrawal }.sumOf { it.amount },
        movements.filter { !it.incoming && !it.withdrawal && it.expense == it.fees }.sumOf { it.amount },
        daily.values.toList())
}
