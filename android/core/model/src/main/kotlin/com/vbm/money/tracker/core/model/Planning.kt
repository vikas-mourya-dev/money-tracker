package com.vbm.money.tracker.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.UUID

enum class BudgetPeriod {
    WEEKLY, MONTHLY, YEARLY;

    /** First day of the period containing [date]; weeks start on Monday, as on the server. */
    fun startOf(date: LocalDate): LocalDate = when (this) {
        WEEKLY -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        MONTHLY -> date.withDayOfMonth(1)
        YEARLY -> date.withDayOfYear(1)
    }

    /** First day after the period that starts on [start]. */
    fun endAfter(start: LocalDate): LocalDate = when (this) {
        WEEKLY -> start.plusWeeks(1)
        MONTHLY -> start.plusMonths(1)
        YEARLY -> start.plusYears(1)
    }
}

data class Budget(
    val id: UUID,
    /** Null for a budget on all spending. */
    val categoryId: UUID?,
    val categoryName: String?,
    val categoryIcon: String?,
    val categoryColor: String?,
    val period: BudgetPeriod,
    /** Paise. */
    val amount: Long,
    val alertThresholdPct: Int,
    val active: Boolean,
)

/** How a budget is doing in the period that contains today. */
data class BudgetProgress(
    val budget: Budget,
    val periodStart: LocalDate,
    /** Last day of the period. */
    val periodEnd: LocalDate,
    val spent: Long,
) {
    val remaining: Long get() = budget.amount - spent
    val percentUsed: Int get() = if (budget.amount <= 0) 0 else (spent * 100 / budget.amount).toInt()
    val overThreshold: Boolean get() = percentUsed >= budget.alertThresholdPct
    val exceeded: Boolean get() = spent > budget.amount
}

/** What the budget form hands over. [id] is null for a new budget. */
data class BudgetDraft(
    val id: UUID? = null,
    val categoryId: UUID?,
    val period: BudgetPeriod,
    val amount: Long,
    val alertThresholdPct: Int = 80,
)

enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }

/** A repeating income, expense or transfer that the server adds on schedule. */
data class RecurringRule(
    val id: UUID,
    val type: TransactionType,
    /** Paise. */
    val amount: Long,
    val sourceAccountId: UUID?,
    val destinationAccountId: UUID?,
    val categoryId: UUID?,
    val payee: String?,
    val note: String?,
    val frequency: Frequency,
    val interval: Int,
    val nextRunAt: Instant?,
    val endAt: Instant?,
    val active: Boolean,
)

data class RecurringDraft(
    val id: UUID? = null,
    val type: TransactionType,
    val amount: Long,
    val sourceAccountId: UUID?,
    val destinationAccountId: UUID?,
    val categoryId: UUID?,
    val payee: String?,
    val note: String? = null,
    val frequency: Frequency,
    val interval: Int = 1,
    val startAt: Instant,
    val active: Boolean = true,
)

data class UpcomingPayment(
    val ruleId: UUID,
    val runAt: Instant,
    val type: TransactionType,
    val amount: Long,
    val payee: String?,
)
