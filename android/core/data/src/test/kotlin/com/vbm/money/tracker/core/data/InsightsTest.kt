package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.model.CategoryShare
import com.vbm.money.tracker.core.model.DateSpan
import com.vbm.money.tracker.core.model.DayTotals
import com.vbm.money.tracker.core.model.PeriodTotals
import com.vbm.money.tracker.core.model.Report
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

class InsightsTest {
    private val food = UUID(0, 1)
    private val rent = UUID(0, 2)
    private val span = DateSpan.month(YearMonth.of(2026, 12))
    private val today = LocalDate.of(2026, 12, 10)

    private fun report(expense: Long, prevExpense: Long, foodNow: Long, foodBefore: Long) = Report(
        span = span,
        requested = span,
        totals = PeriodTotals(100_00_000, expense),
        previousTotals = PeriodTotals(0, prevExpense),
        expenseByCategory = listOf(
            CategoryShare(rent, "Rent", "home", null, expense - foodNow, 1),
            CategoryShare(food, "Food", "utensils", null, foodNow, 10),
        ),
        incomeByCategory = emptyList(),
        daily = span.dates().map { DayTotals(it, 0, if (it.dayOfMonth % 2 == 0 && !it.isAfter(today)) 1_000 else 0) }.toList(),
        bySource = emptyList(),
        transactionCount = 11,
        limitedForGuest = false,
        previousExpenseByCategory = mapOf(food to foodBefore, rent to expense - foodNow),
    )

    @Test
    fun picksTheBiggestCategoryMove() {
        val insights = insightsFor(report(expense = 30_00_000, prevExpense = 25_00_000, foodNow = 6_00_000, foodBefore = 4_00_000), today)
        assertEquals(Insight.SpendingChange(20), insights[0])
        assertEquals(Insight.CategoryChange("Food", "utensils", null, 50), insights[1])
        assertEquals(Insight.TopCategory("Rent", "home", null, 80), insights[2])
        assertEquals(Insight.NoSpendDays(5), insights[3])
    }

    @Test
    fun smallChangesAreLeftOut() {
        val insights = insightsFor(report(expense = 30_00_000, prevExpense = 29_50_000, foodNow = 4_20_000, foodBefore = 4_00_000), today, limit = 10)
        assertTrue(insights.none { it is Insight.SpendingChange || it is Insight.CategoryChange })
        val pace = insights.filterIsInstance<Insight.DailyPace>().single()
        assertEquals(3_00_000L, pace.averagePerDay)
        assertEquals(93_00_000L, pace.projected)
    }

    @Test
    fun nothingWithoutSpending() {
        assertEquals(emptyList<Insight>(), insightsFor(report(0, 0, 0, 0), today))
    }
}
