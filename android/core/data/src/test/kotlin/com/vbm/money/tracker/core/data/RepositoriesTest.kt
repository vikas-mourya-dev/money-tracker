package com.vbm.money.tracker.core.data

import androidx.paging.testing.asSnapshot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.SystemCategories
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.GuestLimitReachedException
import com.vbm.money.tracker.core.model.GuestLimits
import com.vbm.money.tracker.core.model.PeriodTotals
import com.vbm.money.tracker.core.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertFalse
import com.vbm.money.tracker.core.model.pinnedFirst
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class RepositoriesTest {
    private lateinit var db: MoneyDatabase
    private val env = FakeEnvironment()
    private val mode = FakeAccountMode()
    private lateinit var accounts: AccountRepository
    private lateinit var categories: CategoryRepository
    private lateinit var transactions: TransactionRepository

    private val food = UUID.fromString(SystemCategories.idFor("EXPENSE", "Food and dining"))
    private val salary = UUID.fromString(SystemCategories.idFor("INCOME", "Salary"))

    @Before
    fun setUp() {
        db = inMemoryDb()
        accounts = AccountRepository(db, env, mode)
        categories = CategoryRepository(db, env, mode)
        transactions = TransactionRepository(db, env)
    }

    @After
    fun tearDown() = db.close()

    private fun draft(type: TransactionType, amount: Long, source: UUID?, dest: UUID?, category: UUID?) =
        TransactionDraft(
            type = type, amount = amount, sourceAccountId = source, destinationAccountId = dest,
            categoryId = category, occurredAt = FIXED_NOW,
        )

    @Test
    fun seedsAllSystemCategories() = runTest {
        assertEquals(16, categories.observe(CategoryType.EXPENSE).first().size)
        assertEquals(6, categories.observe(CategoryType.INCOME).first().size)
        assertEquals(4, categories.observe(CategoryType.TRANSFER).first().size)
        assertEquals(3, categories.observe(CategoryType.DEBT).first().size)
    }

    @Test
    fun pinsKeepTheirOrderAndHidingTakesThePinOff() = runTest {
        val expense = categories.observe(CategoryType.EXPENSE).first()
        val rent = expense.first { it.name == "Rent" }.id
        val fuel = expense.first { it.name == "Fuel" }.id
        categories.setPinned(fuel, true)
        categories.setPinned(rent, true)
        categories.setPinned(food, true)
        assertEquals(listOf("Fuel", "Rent", "Food and dining"), categories.observe(CategoryType.EXPENSE).first().pinnedFirst().take(3).map { it.name })

        categories.reorderPins(listOf(food, fuel, rent))
        assertEquals(listOf("Food and dining", "Fuel", "Rent"), categories.observe(CategoryType.EXPENSE).first().pinnedFirst().take(3).map { it.name })

        categories.setHidden(fuel, true)
        val after = categories.observe(CategoryType.EXPENSE).first().first { it.id == fuel }
        assertTrue(after.hidden)
        assertFalse(after.pinned)
    }

    @Test
    fun transfersTakeTransferCategories() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, openingBalance = 10_000)
        val bank = accounts.create("HDFC", AccountType.BANK, openingBalance = 0)
        val savings = categories.observe(CategoryType.TRANSFER).first().first { it.name == "Savings" }.id
        val id = transactions.save(draft(TransactionType.TRANSFER, 5_000, cash, bank, savings))
        assertEquals(savings, transactions.get(id)?.categoryId)
    }

    @Test
    fun balancesFollowIncomeExpenseAndTransfers() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, openingBalance = 50_000)
        val bank = accounts.create("HDFC", AccountType.BANK, openingBalance = 0)
        transactions.save(draft(TransactionType.INCOME, 100_000, null, bank, salary))
        transactions.save(draft(TransactionType.EXPENSE, 12_500, cash, null, food))
        transactions.save(draft(TransactionType.TRANSFER, 20_000, bank, cash, null))

        val byName = accounts.observeAccounts().first().associateBy { it.name }
        assertEquals(50_000 - 12_500 + 20_000L, byName.getValue("Cash").currentBalance)
        assertEquals(100_000 - 20_000L, byName.getValue("HDFC").currentBalance)
        assertEquals(50_000 + 100_000 - 12_500L, accounts.observeTotalBalance().first())
        assertEquals(PeriodTotals(income = 100_000, expense = 12_500), transactions.observeMonthTotals().first())
    }

    @Test
    fun deleteAndUndo() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, 10_000)
        val id = transactions.save(draft(TransactionType.EXPENSE, 4_000, cash, null, food))
        transactions.delete(id)
        assertEquals(10_000L, accounts.observeAccounts().first().single().currentBalance)
        assertNull(transactions.get(id))
        transactions.restore(id)
        assertEquals(6_000L, accounts.observeAccounts().first().single().currentBalance)
    }

    @Test
    fun rulesMatchTheBackend() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, 0)
        val bank = accounts.create("Bank", AccountType.BANK, 0)
        fun reason(block: suspend () -> Unit) =
            assertThrows(ValidationException::class.java) { kotlinx.coroutines.runBlocking { block() } }.reason

        assertEquals(ValidationException.Reason.AMOUNT_NOT_POSITIVE, reason { transactions.save(draft(TransactionType.EXPENSE, 0, cash, null, food)) })
        assertEquals(ValidationException.Reason.SOURCE_REQUIRED, reason { transactions.save(draft(TransactionType.EXPENSE, 100, null, null, food)) })
        assertEquals(ValidationException.Reason.DESTINATION_REQUIRED, reason { transactions.save(draft(TransactionType.INCOME, 100, null, null, salary)) })
        assertEquals(ValidationException.Reason.SAME_SOURCE_AND_DESTINATION, reason { transactions.save(draft(TransactionType.TRANSFER, 100, cash, cash, null)) })
        assertEquals(ValidationException.Reason.CATEGORY_TYPE_MISMATCH, reason { transactions.save(draft(TransactionType.EXPENSE, 100, cash, null, salary)) })
        assertEquals(ValidationException.Reason.CATEGORY_TYPE_MISMATCH, reason { transactions.save(draft(TransactionType.TRANSFER, 100, cash, bank, food)) })
        assertEquals(ValidationException.Reason.NAME_TAKEN, reason { accounts.create("cash", AccountType.WALLET, 0) })
    }

    @Test
    fun guestLimits() = runTest {
        repeat(GuestLimits.MAX_SOURCES) { accounts.create("Source $it", AccountType.CASH, 0) }
        val e = assertThrows(GuestLimitReachedException::class.java) {
            kotlinx.coroutines.runBlocking { accounts.create("One more", AccountType.CASH, 0) }
        }
        assertEquals(GuestLimitReachedException.Limit.SOURCES, e.limit)

        repeat(GuestLimits.MAX_CUSTOM_CATEGORIES) { categories.create("Mine $it", CategoryType.EXPENSE, "gift", null) }
        assertThrows(GuestLimitReachedException::class.java) {
            kotlinx.coroutines.runBlocking { categories.create("Too many", CategoryType.EXPENSE, null, null) }
        }

        mode.guest = false
        accounts.create("Signed in can add", AccountType.BANK, 0)
    }

    @Test
    fun systemCategoriesAreReadOnly() = runTest {
        assertThrows(ValidationException::class.java) {
            kotlinx.coroutines.runBlocking { categories.update(food, "Food", null, null) }
        }
    }

    @Test
    fun everyWriteIsQueuedForSyncOncePerRow() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, 0)
        accounts.update(cash, "Wallet cash", AccountType.CASH, 100)
        val id = transactions.save(draft(TransactionType.EXPENSE, 100, cash, null, food))
        transactions.save(draft(TransactionType.EXPENSE, 200, cash, null, food).copy(id = id))
        val queued = db.outboxDao().peek(10)
        assertEquals(2, queued.size)
        assertTrue(queued.any { it.entityId == cash.toString() })
    }

    @Test
    fun listSearchAndFilter() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, 0)
        transactions.save(draft(TransactionType.EXPENSE, 100, cash, null, food).copy(note = "Masala dosa"))
        transactions.save(draft(TransactionType.INCOME, 900, null, cash, salary).copy(occurredAt = Instant.parse("2026-12-14T10:00:00Z")))

        val all = transactions.pagedTransactions().asSnapshot()
        assertEquals(listOf(TransactionType.EXPENSE, TransactionType.INCOME), all.map { it.transaction.type })
        assertEquals("Food and dining", all.first().categoryName)
        assertEquals(1, transactions.pagedTransactions(query = "dosa").asSnapshot().size)
        assertEquals(1, transactions.pagedTransactions(query = "food").asSnapshot().size)
        assertEquals(1, transactions.pagedTransactions(type = TransactionType.INCOME).asSnapshot().size)
    }
}
