package com.vbm.money.tracker.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.SystemCategories
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.DateSpan
import com.vbm.money.tracker.core.model.PeriodTotals
import com.vbm.money.tracker.core.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ReportRepositoryTest {
    private lateinit var db: MoneyDatabase
    private val env = FakeEnvironment()
    private val mode = FakeAccountMode(guest = false)
    private lateinit var accounts: AccountRepository
    private lateinit var transactions: TransactionRepository
    private lateinit var reports: ReportRepository
    private lateinit var cash: UUID
    private lateinit var bank: UUID

    private val ist = ZoneId.of("Asia/Kolkata")
    private val food = UUID.fromString(SystemCategories.idFor("EXPENSE", "Food and dining"))
    private val rent = UUID.fromString(SystemCategories.idFor("EXPENSE", "Rent"))
    private val salary = UUID.fromString(SystemCategories.idFor("INCOME", "Salary"))
    private val december = DateSpan.month(YearMonth.of(2026, 12))

    @Before
    fun setUp() = runTest {
        db = inMemoryDb()
        accounts = AccountRepository(db, env, FakeAccountMode())
        transactions = TransactionRepository(db, env)
        reports = ReportRepository(db, env, mode)
        cash = accounts.create("Cash", AccountType.CASH, 0)
        bank = accounts.create("HDFC", AccountType.BANK, 0)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun add(
        type: TransactionType,
        rupees: Long,
        date: LocalDate,
        category: UUID?,
        source: UUID? = null,
        dest: UUID? = null,
        time: LocalTime = LocalTime.NOON,
        note: String? = null,
    ) = transactions.save(
        TransactionDraft(
            type = type, amount = rupees * 100, sourceAccountId = source, destinationAccountId = dest,
            categoryId = category, occurredAt = date.atTime(time).atZone(ist).toInstant(), note = note,
        ),
    )

    @Test
    fun monthReportAddsUpByCategoryDayAndSource() = runTest {
        add(TransactionType.INCOME, 80_000, LocalDate.of(2026, 12, 1), salary, dest = bank)
        add(TransactionType.EXPENSE, 20_000, LocalDate.of(2026, 12, 2), rent, source = bank)
        add(TransactionType.EXPENSE, 300, LocalDate.of(2026, 12, 2), food, source = cash)
        add(TransactionType.EXPENSE, 200, LocalDate.of(2026, 12, 14), food, source = cash)
        add(TransactionType.TRANSFER, 5_000, LocalDate.of(2026, 12, 3), null, source = bank, dest = cash)
        // Just after midnight in India is still the previous day in UTC; it must count on the 10th.
        add(TransactionType.EXPENSE, 100, LocalDate.of(2026, 12, 10), food, source = cash, time = LocalTime.of(0, 15))
        // Last month, for the comparison.
        add(TransactionType.EXPENSE, 400, LocalDate.of(2026, 11, 20), food, source = cash)

        val r = reports.observeReport(december).first()
        assertEquals(PeriodTotals(income = 8_000_000, expense = 2_060_000), r.totals)
        assertEquals(PeriodTotals(income = 0, expense = 40_000), r.previousTotals)
        assertEquals(listOf("Rent", "Food and dining"), r.expenseByCategory.map { it.name })
        assertEquals(60_000L, r.expenseByCategory[1].amount)
        assertEquals(3, r.expenseByCategory[1].count)
        assertEquals(31, r.daily.size)
        assertEquals(2_030_000L, r.daily[1].expense)
        assertEquals(10_000L, r.daily[9].expense)
        assertEquals(0L, r.daily[8].expense)
        assertEquals(6, r.transactionCount)
        val bySource = r.bySource.associateBy { it.name }
        assertEquals(8_000_000L, bySource.getValue("HDFC").inflow)
        assertEquals(2_500_000L, bySource.getValue("HDFC").outflow)
        assertEquals(500_000L, bySource.getValue("Cash").inflow)
        assertEquals(60_000L, bySource.getValue("Cash").outflow)
        assertEquals(40_000L, r.previousExpenseByCategory[food])
        assertFalse(r.limitedForGuest)
    }

    @Test
    fun deletedTransactionsDropOut() = runTest {
        val id = add(TransactionType.EXPENSE, 500, LocalDate.of(2026, 12, 5), food, source = cash)
        assertEquals(50_000L, reports.observeReport(december).first().totals.expense)
        transactions.delete(id)
        assertEquals(0L, reports.observeReport(december).first().totals.expense)
    }

    @Test
    fun guestsSeeOnlyTheLast90Days() = runTest {
        mode.guest = true
        add(TransactionType.EXPENSE, 100, LocalDate.of(2026, 9, 1), food, source = cash) // too old
        add(TransactionType.EXPENSE, 200, LocalDate.of(2026, 9, 20), food, source = cash) // first allowed day 17 Sep
        add(TransactionType.EXPENSE, 300, LocalDate.of(2026, 12, 1), food, source = cash)

        assertEquals(LocalDate.of(2026, 9, 17), reports.observeEarliestAllowed().first())
        val year = reports.observeReport(DateSpan.year(2026)).first()
        assertTrue(year.limitedForGuest)
        assertEquals(50_000L, year.totals.expense)
        assertEquals(LocalDate.of(2026, 9, 17), year.span?.start)

        val august = reports.observeReport(DateSpan.month(YearMonth.of(2026, 8))).first()
        assertNull(august.span)
        assertEquals(0L, august.totals.expense)

        assertFalse(reports.exportCsv(DateSpan.year(2026)).contains("2026-09-01"))
        val trend = reports.observeMonthlyTrend(YearMonth.of(2026, 12)).first()
        assertEquals(12, trend.size)
        assertEquals(20_000L, trend.first { it.month == YearMonth.of(2026, 9) }.expense)
    }

    @Test
    fun trendCoversTwelveMonths() = runTest {
        add(TransactionType.EXPENSE, 100, LocalDate.of(2026, 1, 15), food, source = cash)
        add(TransactionType.INCOME, 900, LocalDate.of(2026, 6, 15), salary, dest = bank)
        val trend = reports.observeMonthlyTrend(YearMonth.of(2026, 12)).first()
        assertEquals(YearMonth.of(2026, 1), trend.first().month)
        assertEquals(10_000L, trend.first().expense)
        assertEquals(90_000L, trend[5].income)
        assertEquals(LocalDate.of(2026, 1, 15), reports.observeFirstDay().first())
    }

    @Test
    fun csvIsEscapedAndSafeForSpreadsheets() = runTest {
        add(TransactionType.EXPENSE, 250, LocalDate.of(2026, 12, 5), food, source = cash, note = "Lunch, with \"team\"")
        add(TransactionType.EXPENSE, 10, LocalDate.of(2026, 12, 6), food, source = cash, note = "=HYPERLINK(\"x\")")
        val lines = reports.exportCsv(december).trim().lines()
        assertEquals("date,type,amount,currency,category,from,to,payee,note", lines[0])
        assertEquals("2026-12-05,EXPENSE,250.00,INR,Food and dining,Cash,,,\"Lunch, with \"\"team\"\"\"", lines[1])
        assertTrue(lines[2].endsWith(",\"'=HYPERLINK(\"\"x\"\")\""))
    }
}
