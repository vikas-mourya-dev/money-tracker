package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate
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

    /** Marks [date] as a no-spend day and returns the streak ending on it. */
    suspend fun markNoSpend(date: LocalDate = today()): Int {
        prefs.addNoSpendDay(date.toString())
        return streak(date)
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
