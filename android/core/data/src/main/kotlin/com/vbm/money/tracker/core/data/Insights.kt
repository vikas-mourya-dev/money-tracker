package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.model.Report
import java.time.LocalDate

/** Plain-language observations about a period, worked out from its [Report]. */
sealed interface Insight {
    /** A category's spend moved by at least [MIN_CHANGE_PERCENT] against the previous period. */
    data class CategoryChange(val category: String, val icon: String?, val color: String?, val percent: Int) : Insight

    /** Total spend moved against the previous period. */
    data class SpendingChange(val percent: Int) : Insight

    /** The biggest category's share of spend. */
    data class TopCategory(val category: String, val icon: String?, val color: String?, val sharePercent: Int) : Insight

    /** Days so far in the period with no spending at all. */
    data class NoSpendDays(val days: Int) : Insight

    /** Average spend per day so far, and what the whole period would come to at that pace. */
    data class DailyPace(val averagePerDay: Long, val projected: Long?) : Insight
}

const val MIN_CHANGE_PERCENT = 15

/** Ignore categories too small to be worth a remark: under ₹500 in both periods. */
private const val MIN_CATEGORY_AMOUNT = 50_000L

fun insightsFor(report: Report, today: LocalDate, limit: Int = 4): List<Insight> {
    val spend = report.totals.expense
    if (spend <= 0L) return emptyList()
    val out = mutableListOf<Insight>()

    val prevSpend = report.previousTotals.expense
    if (prevSpend > 0L) {
        val change = percentChange(prevSpend, spend)
        if (kotlin.math.abs(change) >= 5) out += Insight.SpendingChange(change)
    }

    report.expenseByCategory
        .mapNotNull { c ->
            val before = report.previousExpenseByCategory[c.categoryId] ?: return@mapNotNull null
            if (before <= 0L || maxOf(before, c.amount) < MIN_CATEGORY_AMOUNT) return@mapNotNull null
            val change = percentChange(before, c.amount)
            if (kotlin.math.abs(change) < MIN_CHANGE_PERCENT) null else c to change
        }
        .maxByOrNull { (_, change) -> kotlin.math.abs(change) }
        ?.let { (c, change) -> out += Insight.CategoryChange(c.name, c.icon, c.color, change) }

    report.expenseByCategory.firstOrNull()?.let { top ->
        out += Insight.TopCategory(top.name, top.icon, top.color, ((top.amount * 100 + spend / 2) / spend).toInt())
    }

    val elapsed = report.daily.filter { !it.date.isAfter(today) }
    if (elapsed.isNotEmpty()) {
        val noSpend = elapsed.count { it.expense == 0L }
        if (noSpend > 0) out += Insight.NoSpendDays(noSpend)
        val average = spend / elapsed.size
        val projected = if (elapsed.size < report.daily.size) average * report.daily.size else null
        out += Insight.DailyPace(average, projected)
    }
    return out.take(limit)
}

private fun percentChange(before: Long, after: Long): Int = (((after - before) * 100) / before).toInt()
