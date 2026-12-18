package com.vbm.money.tracker.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.UUID

/** A run of whole days, both ends included. */
data class DateSpan(val start: LocalDate, val end: LocalDate) {
    init {
        require(!end.isBefore(start)) { "end $end is before start $start" }
    }

    val days: Int get() = ChronoUnit.DAYS.between(start, end).toInt() + 1

    val isWholeMonth: Boolean
        get() = start.dayOfMonth == 1 && end == start.with(TemporalAdjusters.lastDayOfMonth())

    val isWholeYear: Boolean get() = start.dayOfYear == 1 && end == start.withDayOfYear(start.lengthOfYear())

    /** The span of the same shape just before this one: the previous month for a month, and so on. */
    fun previous(): DateSpan = when {
        isWholeYear -> DateSpan(start.minusYears(1), start.minusDays(1))
        isWholeMonth -> YearMonth.from(start).minusMonths(1).let { month(it) }
        else -> DateSpan(start.minusDays(days.toLong()), start.minusDays(1))
    }

    fun next(): DateSpan = when {
        isWholeYear -> DateSpan(end.plusDays(1), end.plusYears(1))
        isWholeMonth -> YearMonth.from(start).plusMonths(1).let { month(it) }
        else -> DateSpan(end.plusDays(1), end.plusDays(days.toLong()))
    }

    fun dates(): Sequence<LocalDate> = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }

    companion object {
        fun month(month: YearMonth) = DateSpan(month.atDay(1), month.atEndOfMonth())
        fun week(containing: LocalDate): DateSpan {
            val monday = containing.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return DateSpan(monday, monday.plusDays(6))
        }
        fun year(year: Int) = DateSpan(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
    }
}

/** What the Reports period picker offers. */
enum class ReportPeriod { WEEK, MONTH, YEAR, CUSTOM }

data class CategoryShare(
    val categoryId: UUID?,
    val name: String,
    val icon: String?,
    val color: String?,
    val amount: Long,
    val count: Int,
)

data class DayTotals(val date: LocalDate, val income: Long, val expense: Long)

data class SourceFlow(
    val accountId: UUID,
    val name: String,
    val type: AccountType,
    val color: String?,
    val inflow: Long,
    val outflow: Long,
) {
    val net: Long get() = inflow - outflow
}

data class MonthTotals(val month: YearMonth, val income: Long, val expense: Long)

/** Everything the Dashboard and Reports show for one period. */
data class Report(
    /** The period actually covered, after the guest window is applied. Null when nothing of it is allowed. */
    val span: DateSpan?,
    val requested: DateSpan,
    val totals: PeriodTotals,
    val previousTotals: PeriodTotals,
    val expenseByCategory: List<CategoryShare>,
    val incomeByCategory: List<CategoryShare>,
    /** One entry per day of the requested span, zero days included. */
    val daily: List<DayTotals>,
    val bySource: List<SourceFlow>,
    val transactionCount: Int,
    /** True when the guest window cut part of the requested period. */
    val limitedForGuest: Boolean,
    /** Previous period's spend per category id, for insights. */
    val previousExpenseByCategory: Map<UUID?, Long> = emptyMap(),
) {
    val net: Long get() = totals.income - totals.expense

    /** Share of income kept, 0..100, or null without income. */
    val savingsRatePercent: Int?
        get() = if (totals.income <= 0) null else ((net * 100) / totals.income).toInt().coerceIn(-999, 100)
}

/** One transaction as it appears in an exported file. Amount is in paise, always positive. */
data class ExportLine(
    val date: java.time.LocalDate,
    val type: TransactionType,
    val amount: Long,
    val category: String?,
    val from: String?,
    val to: String?,
    val payee: String?,
    val note: String?,
)
