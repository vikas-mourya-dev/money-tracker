package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.dao.CategoryTotalRow
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.CategoryShare
import com.vbm.money.tracker.core.model.DateSpan
import com.vbm.money.tracker.core.model.DayTotals
import com.vbm.money.tracker.core.model.GuestLimits
import com.vbm.money.tracker.core.model.MonthTotals
import com.vbm.money.tracker.core.model.PeriodTotals
import com.vbm.money.tracker.core.model.Report
import com.vbm.money.tracker.core.model.SourceFlow
import com.vbm.money.tracker.core.model.TransactionType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

/** Dashboard and report numbers, all worked out by SQL aggregates on the phone. */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ReportRepository @Inject constructor(
    db: MoneyDatabase,
    private val env: Environment,
    private val accountMode: AccountMode,
) {
    private val dao = db.reportDao()

    fun today(): LocalDate = LocalDate.now(env.clock)

    /** The earliest day a guest may see in reports, or null when signed in. */
    fun observeEarliestAllowed(): Flow<LocalDate?> = accountMode.observeGuest().map { guest ->
        if (guest) today().minusDays(GuestLimits.REPORT_HISTORY_DAYS - 1L) else null
    }

    fun observeReport(requested: DateSpan): Flow<Report> = observeEarliestAllowed().flatMapLatest { earliest ->
        val span = clip(requested, earliest)
        val prev = clip(requested.previous(), earliest)
        val (from, to) = span.millis()
        val (prevFrom, prevTo) = prev.millis()
        val expense = dao.observeCategoryTotals(TransactionType.EXPENSE.name, from, to)
        val income = dao.observeCategoryTotals(TransactionType.INCOME.name, from, to)
        val prevExpense = dao.observeCategoryTotals(TransactionType.EXPENSE.name, prevFrom, prevTo)
        val prevIncome = dao.observeCategoryTotals(TransactionType.INCOME.name, prevFrom, prevTo)
        val daily = dao.observeDailyTotals(from, to, offsetMillis())
        val sources = dao.observeSourceFlows(from, to)
        val count = dao.observeCount(from, to)
        val categories = combine(expense, income, prevExpense, prevIncome) { e, i, pe, pi -> Categories(e, i, pe, pi) }
        combine(categories, daily, sources, count) { c, days, flows, n ->
            val byDay = days.associateBy { it.epochDay }
            Report(
                span = span.span,
                requested = requested,
                totals = PeriodTotals(c.income.sumOf { it.total }, c.expense.sumOf { it.total }),
                previousTotals = PeriodTotals(c.prevIncome.sumOf { it.total }, c.prevExpense.sumOf { it.total }),
                expenseByCategory = c.expense.map { it.toShare() },
                incomeByCategory = c.income.map { it.toShare() },
                daily = requested.dates().map { d ->
                    val row = byDay[d.toEpochDay()]
                    DayTotals(d, row?.income ?: 0, row?.expense ?: 0)
                }.toList(),
                bySource = flows.filter { it.inflow != 0L || it.outflow != 0L }.map {
                    SourceFlow(it.accountId.toUuid(), it.name, AccountType.valueOf(it.type), it.color, it.inflow, it.outflow)
                },
                transactionCount = n,
                limitedForGuest = earliest != null && requested.start.isBefore(earliest),
                previousExpenseByCategory = c.prevExpense.associate { it.categoryId?.toUuid() to it.total },
            )
        }
    }

    /** Income and expense for each of the [months] months ending with [last]. */
    fun observeMonthlyTrend(last: YearMonth = YearMonth.now(env.clock), months: Int = 12): Flow<List<MonthTotals>> =
        observeEarliestAllowed().flatMapLatest { earliest ->
            val first = last.minusMonths(months - 1L)
            val requested = DateSpan(first.atDay(1), last.atEndOfMonth())
            val span = clip(requested, earliest)
            val (from, to) = span.millis()
            dao.observeDailyTotals(from, to, offsetMillis()).map { rows ->
                val byMonth = rows.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.epochDay)) }
                (0 until months).map { i ->
                    val m = first.plusMonths(i.toLong())
                    val inMonth = byMonth[m].orEmpty()
                    MonthTotals(m, inMonth.sumOf { it.income }, inMonth.sumOf { it.expense })
                }
            }
        }

    /** When the first transaction happened, to bound the custom period picker. */
    fun observeFirstDay(): Flow<LocalDate?> = dao.observeFirstTransactionAt().map { millis ->
        millis?.let { java.time.Instant.ofEpochMilli(it).atZone(env.zone).toLocalDate() }
    }

    /** The period as CSV, one row per transaction, amounts in rupees. */
    suspend fun exportCsv(requested: DateSpan): String {
        val earliest = if (accountMode.isGuest()) today().minusDays(GuestLimits.REPORT_HISTORY_DAYS - 1L) else null
        val (from, to) = clip(requested, earliest).millis()
        return toCsv(dao.rowsBetween(from, to))
    }

    /** The period's transactions for a PDF, oldest first. Guests get the same window as reports. */
    suspend fun exportLines(requested: DateSpan): List<com.vbm.money.tracker.core.model.ExportLine> {
        val earliest = if (accountMode.isGuest()) today().minusDays(GuestLimits.REPORT_HISTORY_DAYS - 1L) else null
        val (from, to) = clip(requested, earliest).millis()
        return dao.rowsBetween(from, to).map { r ->
            val t = r.transaction
            com.vbm.money.tracker.core.model.ExportLine(
                date = java.time.Instant.ofEpochMilli(t.occurredAt).atZone(env.zone).toLocalDate(),
                type = com.vbm.money.tracker.core.model.TransactionType.valueOf(t.type),
                amount = t.amount,
                category = r.categoryName,
                from = r.sourceName,
                to = r.destinationName,
                payee = t.payee,
                note = t.note,
            )
        }
    }

    /**
     * Every transaction on the phone as CSV. Unlike reports this isn't limited for guests: it is
     * their backup, and the data is theirs.
     */
    suspend fun exportAllCsv(): String = toCsv(dao.rowsBetween(Long.MIN_VALUE, Long.MAX_VALUE))

    private fun toCsv(rows: List<com.vbm.money.tracker.core.database.dao.TransactionRow>): String =
        buildString {
            appendLine("date,type,amount,currency,category,from,to,payee,note")
            rows.forEach { r ->
                val t = r.transaction
                val date = java.time.Instant.ofEpochMilli(t.occurredAt).atZone(env.zone).toLocalDate()
                appendLine(
                    listOf(
                        date.toString(), t.type, rupees(t.amount), t.currency, r.categoryName,
                        r.sourceName, r.destinationName, t.payee, t.note,
                    ).joinToString(",") { csv(it) },
                )
            }
        }

    private fun clip(span: DateSpan, earliest: LocalDate?): ClippedSpan = when {
        earliest == null || !span.start.isBefore(earliest) -> ClippedSpan(span)
        span.end.isBefore(earliest) -> ClippedSpan(null)
        else -> ClippedSpan(DateSpan(earliest, span.end))
    }

    private fun ClippedSpan.millis(): Pair<Long, Long> {
        val s = span ?: return 0L to 0L
        return s.start.atStartOfDay(env.zone).toInstant().toEpochMilli() to
            s.end.plusDays(1).atStartOfDay(env.zone).toInstant().toEpochMilli()
    }

    private fun offsetMillis(): Long = env.zone.rules.getOffset(env.clock.instant()).totalSeconds * 1000L

    private data class ClippedSpan(val span: DateSpan?)

    private data class Categories(
        val expense: List<CategoryTotalRow>,
        val income: List<CategoryTotalRow>,
        val prevExpense: List<CategoryTotalRow>,
        val prevIncome: List<CategoryTotalRow>,
    )

    private fun CategoryTotalRow.toShare() = CategoryShare(
        categoryId = categoryId?.toUuid(),
        name = name ?: UNCATEGORISED,
        icon = icon,
        color = color,
        amount = total,
        count = count,
    )

    companion object {
        const val UNCATEGORISED = "Uncategorised"

        internal fun rupees(paise: Long): String {
            val sign = if (paise < 0) "-" else ""
            val abs = kotlin.math.abs(paise)
            return "$sign${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
        }

        internal fun csv(value: String?): String {
            val v = value ?: return ""
            // Leading = + - @ would run as a formula in a spreadsheet, so they get a quote mark.
            val safe = if (v.isNotEmpty() && v[0] in "=+-@") "'$v" else v
            return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
                "\"" + safe.replace("\"", "\"\"") + "\""
            } else {
                safe
            }
        }
    }
}

