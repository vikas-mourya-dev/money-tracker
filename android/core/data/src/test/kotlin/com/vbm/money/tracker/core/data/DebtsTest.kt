package com.vbm.money.tracker.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.SystemCategories
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.DebtDirection
import com.vbm.money.tracker.core.model.PeriodTotals
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.core.network.BatchResult
import com.vbm.money.tracker.core.network.CategoryPrefDto
import com.vbm.money.tracker.core.network.DebtDto
import com.vbm.money.tracker.core.network.ItemResult
import com.vbm.money.tracker.core.network.PullResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class DebtsTest {
    private lateinit var db: MoneyDatabase
    private lateinit var kit: SyncTestKit
    private val env = FakeEnvironment()
    private val mode = FakeAccountMode(guest = false)
    private lateinit var accounts: AccountRepository
    private lateinit var transactions: TransactionRepository
    private lateinit var debts: DebtRepository
    private val friends = UUID.fromString(SystemCategories.idFor("DEBT", "Friends"))

    @Before
    fun setUp() = runTest {
        db = inMemoryDb()
        kit = SyncTestKit()
        kit.sessions.save(TEST_SESSION)
        accounts = AccountRepository(db, env, mode)
        transactions = TransactionRepository(db, env)
        debts = DebtRepository(db, env, transactions)
    }

    @After
    fun tearDown() {
        db.close()
        kit.close()
    }

    private suspend fun balance(name: String) = accounts.observeAccounts().first().first { it.name == name }.currentBalance

    @Test
    fun lendingMovesMoneyButIsNotSpending() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, openingBalance = 100_000)
        val bank = accounts.create("HDFC", AccountType.BANK, openingBalance = 0)
        val id = debts.create(DebtDraft("Ravi", DebtDirection.LENT, 50_000, cash, friends, FIXED_NOW, LocalDate.of(2027, 1, 31)))

        assertEquals(50_000L, balance("Cash"))
        assertEquals(PeriodTotals(0, 0), transactions.observeMonthTotals().first())
        assertEquals(DebtTotals(owedToYou = 50_000, youOwe = 0), debts.observeTotals().first())

        debts.recordRepayment(id, 20_000, bank, FIXED_NOW)
        val partly = debts.observeDebts().first().single()
        assertEquals(30_000L, partly.outstanding)
        assertNull(partly.settledAt)
        assertEquals(20_000L, balance("HDFC"))

        debts.recordRepayment(id, 30_000, cash, FIXED_NOW)
        val done = debts.observeDebts().first().single()
        assertTrue(done.settled)
        assertEquals(DebtTotals(0, 0), debts.observeTotals().first())
        assertEquals(listOf(TransactionType.LEND, TransactionType.BORROW, TransactionType.BORROW), debts.observeMoves(id).first().map { it.type })
        assertEquals("Ravi", debts.observeMoves(id).first().first().payee)
    }

    @Test
    fun borrowingAddsMoneyAndDeletingPutsBalancesBack() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, openingBalance = 0)
        val id = debts.create(DebtDraft("Mom", DebtDirection.BORROWED, 300_000, cash, null, FIXED_NOW))
        assertEquals(300_000L, balance("Cash"))
        assertEquals(DebtTotals(owedToYou = 0, youOwe = 300_000), debts.observeTotals().first())
        debts.recordRepayment(id, 100_000, cash, FIXED_NOW)
        assertEquals(200_000L, balance("Cash"))

        debts.delete(id)
        assertEquals(0L, balance("Cash"))
        assertTrue(debts.observeDebts().first().isEmpty())
    }

    @Test
    fun aRecordOnlyLoanMovesNoBalance() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, openingBalance = 10_000)
        val id = debts.create(DebtDraft("Asha", DebtDirection.BORROWED, 40_000, null, null, FIXED_NOW))
        debts.recordRepayment(id, 10_000, null, FIXED_NOW)

        assertEquals(10_000L, balance("Cash"))
        assertEquals(DebtTotals(owedToYou = 0, youOwe = 30_000), debts.observeTotals().first())
        assertEquals(listOf(TransactionType.BORROW, TransactionType.LEND), debts.observeMoves(id).first().map { it.type })
        assertTrue(debts.observeMoves(id).first().all { it.sourceAccountId == null && it.destinationAccountId == null })
    }

    @Test
    fun lendAndBorrowNeedADebt() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, openingBalance = 0)
        val result = runCatching {
            transactions.save(TransactionDraft(type = TransactionType.LEND, amount = 100, sourceAccountId = cash, destinationAccountId = null, categoryId = null, occurredAt = FIXED_NOW))
        }
        assertEquals(ValidationException.Reason.DEBT_REQUIRED, (result.exceptionOrNull() as ValidationException).reason)
        assertEquals(3, CategoryRepository(db, env, mode).observe(CategoryType.DEBT).first().size)
    }

    @Test
    fun syncSendsDebtsAndPinsAndPullsThemBack() = runTest {
        val engine = SyncEngine(db, kit.api, kit.sessions, env, accounts, kit.prefs)
        val categories = CategoryRepository(db, env, mode)
        val cash = accounts.create("Cash", AccountType.CASH, openingBalance = 0)
        val id = debts.create(DebtDraft("Ravi", DebtDirection.LENT, 50_000, cash, friends, FIXED_NOW))
        categories.setPinned(friends, true)

        val debt = db.debtDao().getById(id.toString())!!.toDto()
        val pref = db.categoryPrefDao().get(friends.toString())!!.toDto()
        kit.reply(
            BatchResult(
                accounts = listOf(ItemResult(cash.toString(), ItemResult.ACCEPTED)),
                transactions = listOf(ItemResult(debts.observeMoves(id).first().single().id.toString(), ItemResult.ACCEPTED)),
                debts = listOf(ItemResult(id.toString(), ItemResult.ACCEPTED, server = debt.copy(version = 1))),
                categoryPrefs = listOf(ItemResult(friends.toString(), ItemResult.ACCEPTED, server = pref.copy(version = 1))),
            ),
        )
        val fromTablet = DebtDto(id = UUID(7, 7).toString(), version = 2, person = "Asha", direction = "BORROWED", amount = 10_000, occurredAt = FIXED_NOW.toEpochMilli())
        val hidden = CategoryPrefDto(categoryId = SystemCategories.idFor("DEBT", "Family"), version = 1, hidden = true)
        kit.reply(PullResponse(debts = listOf(fromTablet), categoryPrefs = listOf(hidden), cursor = "1:2"))

        engine.sync()

        val push = with(kit) { kit.server.takeRequest().batch() }
        assertEquals(listOf("Ravi"), push.debts.map { it.person })
        assertEquals(id.toString(), push.transactions.single().debtId)
        assertEquals(listOf(true), push.categoryPrefs.map { it.pinned })
        assertEquals(1, db.debtDao().getById(id.toString())!!.version)
        assertEquals(1, db.categoryPrefDao().get(friends.toString())!!.version)
        assertNotNull(db.debtDao().getById(fromTablet.id))
        assertTrue(db.categoryPrefDao().get(hidden.categoryId)!!.hidden)
        assertEquals(0, db.outboxDao().observePendingCount().first())
    }
}
