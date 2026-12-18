package com.vbm.money.tracker.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.SystemCategories
import com.vbm.money.tracker.core.database.entity.SyncStatus
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.core.network.AccountDto
import com.vbm.money.tracker.core.network.BatchResult
import com.vbm.money.tracker.core.network.ItemResult
import com.vbm.money.tracker.core.network.PullResponse
import com.vbm.money.tracker.core.network.TransactionDto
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
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SyncEngineTest {
    private lateinit var db: MoneyDatabase
    private lateinit var kit: SyncTestKit
    private lateinit var engine: SyncEngine
    private lateinit var accounts: AccountRepository
    private lateinit var transactions: TransactionRepository
    private val env = FakeEnvironment()
    private val food = SystemCategories.idFor("EXPENSE", "Food and dining")

    @Before
    fun setUp() = runTest {
        db = inMemoryDb()
        kit = SyncTestKit()
        kit.sessions.save(TEST_SESSION)
        val mode = FakeAccountMode(guest = false)
        accounts = AccountRepository(db, env, mode)
        transactions = TransactionRepository(db, env)
        engine = SyncEngine(db, kit.api, kit.sessions, env, accounts, kit.prefs)
    }

    @After
    fun tearDown() {
        db.close()
        kit.close()
    }

    private fun AccountDto.v(version: Int) = copy(version = version)

    @Test
    fun pushesTheOutboxThenPullsOtherDevicesChanges() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, 0)
        val spend = transactions.save(
            TransactionDraft(type = TransactionType.EXPENSE, amount = 25_000, sourceAccountId = cash, destinationAccountId = null,
                categoryId = UUID.fromString(food), occurredAt = FIXED_NOW),
        )
        val localAccount = db.accountDao().getById(cash.toString())!!.toDto()
        val localTx = db.transactionDao().getById(spend.toString())!!.toDto()
        kit.reply(
            BatchResult(
                accounts = listOf(ItemResult(cash.toString(), ItemResult.ACCEPTED, server = localAccount.v(1))),
                transactions = listOf(ItemResult(spend.toString(), ItemResult.ACCEPTED, server = localTx.copy(version = 1))),
            ),
        )
        val fromTablet = TransactionDto(
            id = UUID(9, 9).toString(), version = 3, type = "EXPENSE", amount = 9_900, currency = "INR",
            sourceAccountId = cash.toString(), categoryId = food, occurredAt = FIXED_NOW.toEpochMilli(), note = "From the tablet",
        )
        kit.reply(PullResponse(transactions = listOf(fromTablet), cursor = "10:20", hasMore = false))

        val report = engine.sync()!!

        assertEquals(2, report.pushed)
        assertEquals(1, report.pulled)
        val push = kit.server.takeRequest()
        assertEquals("/money-tracker/api/v1/sync/push", push.target)
        with(kit) { assertEquals(listOf(cash.toString()), push.batch().accounts.map { it.id }) }
        assertEquals("/money-tracker/api/v1/sync/pull?limit=500", kit.server.takeRequest().target)
        assertEquals(0, db.outboxDao().observePendingCount().first())
        assertEquals(1, db.accountDao().getById(cash.toString())!!.version)
        assertEquals(SyncStatus.SYNCED, db.accountDao().getById(cash.toString())!!.syncStatus)
        assertEquals("From the tablet", db.transactionDao().getById(fromTablet.id)!!.note)
        assertEquals("10:20", db.syncDao().state(SyncEngine.STATE_KEY)!!.cursor)
        assertNotNull(engine.status.first().lastSyncedAt)
    }

    @Test
    fun aNewerPhoneEditWinsAConflict() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, 0)
        val local = db.accountDao().getById(cash.toString())!!.toDto()
        val older = local.copy(name = "Cash box", version = 4, updatedAt = local.updatedAt - 60_000)
        kit.reply(BatchResult(accounts = listOf(ItemResult(cash.toString(), ItemResult.CONFLICT, server = older))))
        kit.reply(BatchResult(accounts = listOf(ItemResult(cash.toString(), ItemResult.ACCEPTED, server = local.v(5)))))
        kit.reply(PullResponse(cursor = "1:1"))

        engine.sync()

        kit.server.takeRequest()
        val retry = kit.server.takeRequest()
        with(kit) { assertEquals(4, retry.batch().accounts.single().version) }
        val row = db.accountDao().getById(cash.toString())!!
        assertEquals("Cash", row.name)
        assertEquals(5, row.version)
    }

    @Test
    fun anOlderPhoneEditLosesAConflict() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, 0)
        val local = db.accountDao().getById(cash.toString())!!.toDto()
        val newer = local.copy(name = "Wallet cash", version = 7, updatedAt = local.updatedAt + 60_000)
        kit.reply(BatchResult(accounts = listOf(ItemResult(cash.toString(), ItemResult.CONFLICT, server = newer))))
        kit.reply(PullResponse(cursor = "1:1"))

        engine.sync()

        assertEquals("Wallet cash", db.accountDao().getById(cash.toString())!!.name)
        assertEquals(0, db.outboxDao().observePendingCount().first())
    }

    @Test
    fun refusedRowsStayOnThePhoneAndAreCounted() = runTest {
        val cash = accounts.create("Cash", AccountType.CASH, 0)
        kit.reply(
            BatchResult(accounts = listOf(ItemResult(cash.toString(), ItemResult.REJECTED, code = "name-taken", message = "Taken"))),
        )
        kit.reply(PullResponse(cursor = "1:1"))

        val report = engine.sync()!!

        assertEquals(1, report.refused)
        assertEquals(SyncStatus.CONFLICT, db.accountDao().getById(cash.toString())!!.syncStatus)
        assertEquals(1, engine.status.first().problems)
        assertEquals(0, db.outboxDao().observePendingCount().first())
    }

    @Test
    fun aBrandNewAccountGetsAStarterSource() = runTest {
        kit.reply(PullResponse(cursor = "0:0"))

        engine.sync()

        val sources = accounts.observeAccounts().first()
        assertEquals(listOf("Cash"), sources.map { it.name })
        assertEquals(sources.single().id, kit.prefs.defaults.first().defaultSourceId)
        assertEquals(1, db.outboxDao().observePendingCount().first())
    }

    @Test
    fun pullsEveryPageAndAppliesDeletes() = runTest {
        val custom = UUID(5, 5).toString()
        kit.reply(
            PullResponse(
                accounts = listOf(AccountDto(UUID(2, 2).toString(), 1, "HDFC", "BANK", "INR", 0)),
                categories = listOf(
                    com.vbm.money.tracker.core.network.CategoryDto(custom, 1, "Chai", "EXPENSE"),
                ),
                cursor = "1:1",
                hasMore = true,
            ),
        )
        kit.reply(PullResponse(deletedCategoryIds = listOf(custom), cursor = "2:2", hasMore = false))

        engine.sync()

        assertEquals(2, kit.server.requestCount)
        kit.server.takeRequest()
        assertEquals("/money-tracker/api/v1/sync/pull?cursor=1%3A1&limit=500", kit.server.takeRequest().target)
        assertNotNull(db.categoryDao().getById(custom)!!.deletedAt)
        assertEquals("2:2", db.syncDao().state(SyncEngine.STATE_KEY)!!.cursor)
    }

    @Test
    fun followsACurrencyChangedOnAnotherPhone() = runTest {
        var adopted = 0
        val follow = object : AccountCurrency {
            override suspend fun adoptAccountCurrency() { adopted++ }
            override suspend fun pushPhoneCurrency(code: String) = Unit
        }
        val engine = SyncEngine(db, kit.api, kit.sessions, env, accounts, kit.prefs) { follow }
        kit.reply(PullResponse(accounts = listOf(AccountDto(UUID(2, 2).toString(), 1, "HDFC", "BANK", "INR", 0)), cursor = "1:1"))
        engine.sync()
        assertEquals(0, adopted)

        kit.reply(PullResponse(accounts = listOf(AccountDto(UUID(2, 2).toString(), 2, "HDFC", "BANK", "USD", 0)), cursor = "2:2"))
        engine.sync()
        assertEquals(1, adopted)
    }

    @Test
    fun guestsDoNotSync() = runTest {
        kit.sessions.clear()
        assertNull(engine.sync())
        assertTrue(kit.server.requestCount == 0)
    }
}
