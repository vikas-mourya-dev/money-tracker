package com.vbm.money.tracker.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.Currencies
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A guest switching currency: every amount is relabelled, the numbers stay, nothing goes to a server. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class CurrencyRepositoryTest {
    private lateinit var db: MoneyDatabase
    private lateinit var kit: SyncTestKit
    private val env = FakeEnvironment()

    @Before
    fun setUp() {
        db = inMemoryDb()
        kit = SyncTestKit()
    }

    @After
    fun tearDown() {
        Currencies.current = Currencies.DEFAULT
        db.close()
        kit.close()
    }

    @Test
    fun guestSwitchRelabelsEverythingAndNewRowsFollow() = runTest {
        val accounts = AccountRepository(db, env, FakeAccountMode(guest = true))
        accounts.create("Cash", AccountType.CASH, 50_000)
        val currency = CurrencyRepository(db, kit.api, kit.sessions, kit.prefs) { error("no sync for a guest") }

        currency.change("USD")

        assertEquals("USD", kit.prefs.currency.first())
        assertEquals("USD", Currencies.current)
        val cash = db.syncDao().liveAccounts().single()
        assertEquals("USD", cash.currency)
        assertEquals(50_000L, cash.openingBalance)
        accounts.create("Bank", AccountType.BANK, 0)
        assertEquals(setOf("USD"), db.syncDao().liveAccounts().map { it.currency }.toSet())
        assertEquals(0, kit.server.requestCount)
    }
}
