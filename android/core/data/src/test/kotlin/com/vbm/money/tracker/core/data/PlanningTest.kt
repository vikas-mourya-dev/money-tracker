package com.vbm.money.tracker.core.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.BudgetDraft
import com.vbm.money.tracker.core.model.BudgetPeriod
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.Frequency
import com.vbm.money.tracker.core.model.GuestLimitReachedException
import com.vbm.money.tracker.core.model.RecurringDraft
import com.vbm.money.tracker.core.database.SystemCategories
import com.vbm.money.tracker.core.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class PlanningTest {
    private lateinit var db: MoneyDatabase
    private lateinit var kit: SyncTestKit
    private val env = FakeEnvironment()
    private val mode = FakeAccountMode(guest = true)
    private lateinit var budgets: BudgetRepository
    private val food = UUID.fromString(SystemCategories.idFor("EXPENSE", "Food and dining"))
    private val today = LocalDate.of(2026, 12, 15)

    @Before
    fun setUp() {
        db = inMemoryDb()
        kit = SyncTestKit()
        budgets = BudgetRepository(db, kit.api, env, mode)
    }

    @After
    fun tearDown() {
        db.close()
        kit.close()
    }

    private suspend fun spend(amount: Long, category: UUID, day: LocalDate) {
        val cash = AccountRepository(db, env, mode).observeAccounts().first().firstOrNull()?.id
            ?: AccountRepository(db, env, mode).create("Cash", AccountType.CASH, openingBalance = 0)
        TransactionRepository(db, env).save(
            TransactionDraft(
                type = TransactionType.EXPENSE, amount = amount, sourceAccountId = cash, destinationAccountId = null,
                categoryId = category, occurredAt = day.atTime(12, 0).atZone(env.zone).toInstant(),
            ),
        )
    }

    @Test
    fun guestGetsOneOverallBudget() = runTest {
        budgets.save(BudgetDraft(categoryId = null, period = BudgetPeriod.MONTHLY, amount = 500_000))
        val second = runCatching { budgets.save(BudgetDraft(categoryId = null, period = BudgetPeriod.WEEKLY, amount = 10_000)) }
        val onCategory = runCatching { budgets.save(BudgetDraft(categoryId = food, period = BudgetPeriod.MONTHLY, amount = 10_000)) }
        assertTrue(second.exceptionOrNull() is GuestLimitReachedException)
        assertTrue(onCategory.exceptionOrNull() is GuestLimitReachedException)
        assertEquals(1, budgets.observeBudgets().first().size)
    }

    @Test
    fun progressCountsThisPeriodAndChildCategories() = runTest {
        mode.guest = false
        val snacks = CategoryRepository(db, env, mode).create("Snacks", CategoryType.EXPENSE, null, null, parentId = food)
        val id = UUID.randomUUID().toString()
        kit.replyRaw("""{"id":"$id","categoryId":"$food","period":"MONTHLY","amount":5000.0,"alertThresholdPct":80}""", 201)
        budgets.save(BudgetDraft(categoryId = food, period = BudgetPeriod.MONTHLY, amount = 500_000))

        spend(100_000, food, today)
        spend(50_000, snacks, today.minusDays(3))
        spend(999_999, food, today.minusMonths(1)) // last month: not counted

        val p = budgets.observeProgress(today).first().single()
        assertEquals(150_000L, p.spent)
        assertEquals(LocalDate.of(2026, 12, 1), p.periodStart)
        assertEquals(LocalDate.of(2026, 12, 31), p.periodEnd)
        assertEquals(30, p.percentUsed)

        val sent = kit.server.takeRequest()
        assertEquals("POST", sent.method)
        val body = Json.parseToJsonElement(sent.body!!.utf8()).jsonObject
        assertEquals(5000.0, body.getValue("amount").jsonPrimitive.double, 0.001)
        assertEquals(food.toString(), body.getValue("categoryId").jsonPrimitive.content)
    }

    @Test
    fun recurringSendsRupeesAndStart() = runTest {
        val repo = RecurringRepository(kit.api, env)
        val bank = UUID.randomUUID()
        kit.replyRaw(
            """{"id":"${UUID.randomUUID()}","type":"EXPENSE","amount":1299.5,"sourceAccountId":"$bank","payee":"Netflix","frequency":"MONTHLY","interval":1,"nextRunAt":"2026-12-20T00:30:00Z","active":true}""",
            201,
        )
        val rule = repo.save(
            RecurringDraft(
                type = TransactionType.EXPENSE, amount = 129_950, sourceAccountId = bank, destinationAccountId = null,
                categoryId = null, payee = "Netflix", frequency = Frequency.MONTHLY,
                startAt = LocalDate.of(2026, 12, 20).atTime(6, 0).atZone(env.zone).toInstant(),
            ),
        )
        assertEquals(129_950L, rule.amount)
        val body = Json.parseToJsonElement(kit.server.takeRequest().body!!.utf8()).jsonObject
        assertEquals(1299.5, body.getValue("amount").jsonPrimitive.double, 0.001)
        assertEquals("2026-12-20T00:30:00Z", body.getValue("startAt").jsonPrimitive.content)
        assertEquals("MONTHLY", body.getValue("frequency").jsonPrimitive.content)
    }
}
