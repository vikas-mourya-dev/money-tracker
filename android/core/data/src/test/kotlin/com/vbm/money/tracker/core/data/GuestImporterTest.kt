package com.vbm.money.tracker.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.SystemCategories
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.core.network.BatchResult
import com.vbm.money.tracker.core.network.ItemResult
import com.vbm.money.tracker.core.network.PullResponse
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class GuestImporterTest {
    private lateinit var db: MoneyDatabase
    private lateinit var kit: SyncTestKit
    private lateinit var importer: GuestImporter
    private lateinit var local: LocalDataRepository
    private val env = FakeEnvironment()
    private val guestMode = FakeAccountMode(guest = true)

    @Before
    fun setUp() {
        db = inMemoryDb()
        kit = SyncTestKit()
        local = LocalDataRepository(db, kit.prefs)
        val accounts = AccountRepository(db, env, guestMode)
        val engine = SyncEngine(db, kit.api, kit.sessions, env, accounts, kit.prefs)
        importer = GuestImporter(db, kit.api, engine, local, kit.prefs, BudgetRepository(db, kit.api, env, FakeAccountMode(guest = false)), AccountCurrency.None)
    }

    @After
    fun tearDown() {
        db.close()
        kit.close()
    }

    @Test
    fun movesEverythingThenDownloadsTheAccount() = runTest {
        val accounts = AccountRepository(db, env, guestMode)
        val categories = CategoryRepository(db, env, guestMode)
        val transactions = TransactionRepository(db, env)
        val cash = accounts.create("Cash", AccountType.CASH, 10_000)
        val bank = accounts.create("HDFC", AccountType.BANK, 0)
        val chai = categories.create("Chai", CategoryType.EXPENSE, "utensils", null)
        val food = UUID.fromString(SystemCategories.idFor("EXPENSE", "Food and dining"))
        val t1 = transactions.save(TransactionDraft(type = TransactionType.EXPENSE, amount = 2_000, sourceAccountId = cash,
            destinationAccountId = null, categoryId = chai, occurredAt = FIXED_NOW))
        val t2 = transactions.save(TransactionDraft(type = TransactionType.EXPENSE, amount = 9_000, sourceAccountId = bank,
            destinationAccountId = null, categoryId = food, occurredAt = FIXED_NOW))
        assertTrue(local.hasGuestData())

        kit.sessions.save(TEST_SESSION)
        kit.prefs.setGuestDataChoicePending(true)
        val cashDto = db.accountDao().getById(cash.toString())!!.toDto()
        val bankDto = db.accountDao().getById(bank.toString())!!.toDto()
        val chaiDto = db.categoryDao().getById(chai.toString())!!.toDto()
        kit.reply(
            BatchResult(
                accounts = listOf(
                    ItemResult(cash.toString(), ItemResult.IMPORTED, code = "renamed", server = cashDto.copy(name = "Cash (phone)", version = 1)),
                    ItemResult(bank.toString(), ItemResult.IMPORTED, server = bankDto.copy(version = 1)),
                ),
                categories = listOf(ItemResult(chai.toString(), ItemResult.EXISTING, server = chaiDto.copy(version = 2))),
            ),
        )
        kit.reply(
            BatchResult(
                transactions = listOf(t1, t2).map {
                    ItemResult(it.toString(), ItemResult.IMPORTED, server = db.transactionDao().getById(it.toString())!!.toDto().copy(version = 1))
                },
            ),
        )
        kit.reply(PullResponse(cursor = "5:5"))

        val report = importer.moveToAccount()

        assertEquals(4, report.moved)
        assertEquals(1, report.alreadyThere)
        assertEquals(listOf("Cash (phone)"), report.renamed)
        with(kit) {
            val first = server.takeRequest()
            assertEquals("/money-tracker/api/v1/import/guest", first.target)
            assertEquals(2, first.batch().accounts.size)
            assertEquals(1, first.batch().categories.size)
            assertEquals(2, server.takeRequest().batch().transactions.size)
        }
        // A full download, from no cursor.
        assertEquals("/money-tracker/api/v1/sync/pull?limit=500", kit.server.takeRequest().target)
        assertEquals("Cash (phone)", db.accountDao().getById(cash.toString())!!.name)
        assertEquals(0, db.outboxDao().observePendingCount().first())
        assertFalse(kit.prefs.guestDataChoicePending.first())
    }

    @Test
    fun startingFreshClearsThePhone() = runTest {
        val accounts = AccountRepository(db, env, guestMode)
        accounts.create("Cash", AccountType.CASH, 0)
        kit.sessions.save(TEST_SESSION)
        kit.reply(
            PullResponse(accounts = listOf(com.vbm.money.tracker.core.network.AccountDto(UUID(3, 3).toString(), 2, "SBI", "BANK", "INR", 0))),
        )

        importer.startFresh()

        assertEquals(listOf("SBI"), accounts.observeAccounts().first().map { it.name })
        assertEquals(0, db.outboxDao().observePendingCount().first())
    }
}
