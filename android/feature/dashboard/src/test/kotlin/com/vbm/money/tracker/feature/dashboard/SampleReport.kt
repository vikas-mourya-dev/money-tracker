package com.vbm.money.tracker.feature.dashboard

import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.CategoryShare
import com.vbm.money.tracker.core.model.DateSpan
import com.vbm.money.tracker.core.model.DayTotals
import com.vbm.money.tracker.core.model.PeriodTotals
import com.vbm.money.tracker.core.model.Report
import com.vbm.money.tracker.core.model.SourceFlow
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

private fun id(n: Int) = UUID(0, n.toLong())

val sampleToday: LocalDate = LocalDate.of(2026, 12, 15)

val sampleAccounts = listOf(
    Account(id(1), "Cash", AccountType.CASH, "INR", 0, 2_45_000, null, null, false),
    Account(id(2), "HDFC savings", AccountType.BANK, "INR", 0, 3_86_150_50, null, "#1E88E5", false),
    Account(id(3), "Credit card", AccountType.CARD, "INR", 0, -12_500_00, null, "#8E24AA", false),
)

private val spend = listOf(
    CategoryShare(id(10), "Rent", "home", "#8E24AA", 18_000_00, 1),
    CategoryShare(id(11), "Food and dining", "utensils", "#E53935", 6_240_00, 23),
    CategoryShare(id(12), "Groceries", "shopping-cart", "#D81B60", 3_910_00, 6),
    CategoryShare(id(13), "Transport", "bus", "#3949AB", 1_850_00, 14),
    CategoryShare(id(14), "Bills and utilities", "bolt", "#5E35B1", 1_420_00, 3),
    CategoryShare(id(15), "Entertainment", "film", "#00ACC1", 899_00, 2),
    CategoryShare(id(16), "Health", "heart-pulse", "#43A047", 650_00, 1),
)

private val dailySpend = listOf(
    18_420_00L, 310_00, 0, 1_250_00, 480_00, 2_150_00, 0, 640_00, 920_00, 0,
    3_400_00, 260_00, 1_180_00, 540_00, 380_00,
)

fun sampleReport(span: DateSpan = DateSpan.month(YearMonth.of(2026, 12))): Report {
    val expense = spend.sumOf { it.amount }
    return Report(
        span = span,
        requested = span,
        totals = PeriodTotals(85_000_00, expense),
        previousTotals = PeriodTotals(85_000_00, 27_400_00),
        expenseByCategory = spend,
        incomeByCategory = listOf(
            CategoryShare(id(20), "Salary", "briefcase", "#2E7D32", 80_000_00, 1),
            CategoryShare(id(21), "Interest", "percent", "#00897B", 5_000_00, 1),
        ),
        daily = span.dates().mapIndexed { i, d ->
            DayTotals(d, if (i == 0) 80_000_00 else 0, if (d.isAfter(sampleToday)) 0 else dailySpend.getOrElse(i) { 0 })
        }.toList(),
        bySource = listOf(
            SourceFlow(id(2), "HDFC savings", AccountType.BANK, "#1E88E5", 85_000_00, 25_400_00),
            SourceFlow(id(1), "Cash", AccountType.CASH, null, 5_000_00, 4_969_00),
            SourceFlow(id(3), "Credit card", AccountType.CARD, "#8E24AA", 0, 2_600_00),
        ),
        transactionCount = 50,
        limitedForGuest = false,
        previousExpenseByCategory = mapOf(id(11) to 4_800_00, id(10) to 18_000_00),
    )
}
