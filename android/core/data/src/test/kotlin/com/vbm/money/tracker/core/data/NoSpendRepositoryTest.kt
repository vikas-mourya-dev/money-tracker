package com.vbm.money.tracker.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.entity.TransactionEntity
import com.vbm.money.tracker.core.model.TransactionType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class NoSpendRepositoryTest {
    private lateinit var db: MoneyDatabase
    private lateinit var kit: SyncTestKit
    private lateinit var repo: NoSpendRepository
    private val env = FakeEnvironment()
    private val zone = ZoneId.of("Asia/Kolkata")

    @Before
    fun setUp() {
        db = inMemoryDb()
        kit = SyncTestKit()
        repo = NoSpendRepository(db, kit.prefs, env)
    }

    @After
    fun tearDown() {
        db.close()
        kit.close()
    }

    @Test
    fun streakCountsAnsweredDaysAndAnExpenseUndoesOne() = runTest {
        val today = repo.today()
        assertTrue(repo.needsReminder(today))
        assertEquals(1, repo.markNoSpend(today.minusDays(2)))
        // Yesterday had no answer: it breaks the run.
        assertEquals(1, repo.markNoSpend(today))
        assertFalse(repo.needsReminder(today))
        assertEquals(2, repo.markNoSpend(today.minusDays(1)))
        assertEquals(3, repo.streak(today))

        // Back-dating an expense to yesterday undoes that no-spend day.
        addExpense(today.minusDays(1))
        assertEquals(1, repo.streak(today))
        assertTrue(repo.hasExpense(today.minusDays(1)))
    }

    @Test
    fun anExpenseTodayMeansNoReminderAndNoPraise() = runTest {
        addExpense(repo.today())
        assertFalse(repo.needsReminder())
        assertEquals(0, repo.markNoSpend())
        assertEquals(0, repo.streak())
    }

    @Test
    fun answeringAfterMidnightMarksTheDayAsked() = runTest {
        val asked = repo.today().minusDays(1)
        assertEquals(1, repo.markNoSpend(asked))
        assertTrue(repo.needsReminder(repo.today()))
        assertFalse(repo.needsReminder(asked))
    }

    @Test
    fun nextReminderIsNeverNow() {
        val at = { h: Int, m: Int -> java.time.ZonedDateTime.of(2026, 12, 18, h, m, 0, 0, zone) }
        assertEquals(java.time.Duration.ofHours(2), NoSpendRepository.delayUntilNext(at(19, 0), 21))
        // The job running at 9 PM (or late, after it) queues tomorrow's, not another today.
        assertEquals(java.time.Duration.ofHours(24), NoSpendRepository.delayUntilNext(at(21, 0), 21))
        assertEquals(java.time.Duration.ofMinutes(23 * 60 + 30), NoSpendRepository.delayUntilNext(at(21, 30), 21))
    }

    private suspend fun addExpense(day: LocalDate) {
        val at = day.atTime(13, 0).atZone(zone).toInstant().toEpochMilli()
        db.transactionDao().upsert(
            TransactionEntity(
                id = UUID.randomUUID().toString(), type = TransactionType.EXPENSE.name, amount = 100, currency = "INR",
                sourceAccountId = null, destinationAccountId = null, categoryId = null, occurredAt = at, payee = null, note = null,
                createdAt = at, updatedAt = at,
            ),
        )
    }
}
