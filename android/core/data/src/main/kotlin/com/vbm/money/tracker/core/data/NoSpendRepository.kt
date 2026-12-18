package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * No-spend days for the daily reminder. A day counts only when the person said "No expense today"
 * and no expense dated that day exists, so adding or back-dating one undoes it. A day with no
 * answer never counts.
 */
@Singleton
class NoSpendRepository @Inject constructor(
    private val db: MoneyDatabase,
    private val prefs: UserPreferencesRepository,
    private val env: Environment,
) {
    fun today(): LocalDate = LocalDate.now(env.clock)

    suspend fun hasExpense(date: LocalDate): Boolean {
        val from = date.atStartOfDay(env.zone).toInstant().toEpochMilli()
        val to = date.plusDays(1).atStartOfDay(env.zone).toInstant().toEpochMilli()
        return db.transactionDao().countExpenses(from, to) > 0
    }

    /** True when [date] has no expense and the person hasn't said it was a no-spend day. */
    suspend fun needsReminder(date: LocalDate = today()): Boolean =
        !hasExpense(date) && date.toString() !in prefs.noSpendDays.first()

    /**
     * Marks [date] as a no-spend day and returns the streak ending on it, or 0 without marking
     * anything when an expense is already noted for that day.
     */
    suspend fun markNoSpend(date: LocalDate = today()): Int {
        if (hasExpense(date)) return 0
        prefs.addNoSpendDay(date.toString())
        return streak(date)
    }

    companion object {
        /** Time from [now] to the next [hour]:00, never zero: a run at 9:00:05 PM waits for tomorrow. */
        fun delayUntilNext(now: ZonedDateTime, hour: Int): Duration {
            var next = now.toLocalDate().atTime(hour, 0).atZone(now.zone)
            if (!next.isAfter(now)) next = next.plusDays(1)
            return Duration.between(now, next)
        }
    }

    /** No-spend days in a row ending on [end]. */
    suspend fun streak(end: LocalDate = today()): Int {
        val marked = prefs.noSpendDays.first()
        var day = end
        var count = 0
        while (day.toString() in marked && !hasExpense(day)) {
            count++
            day = day.minusDays(1)
        }
        return count
    }
}
