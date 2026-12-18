package com.vbm.money.tracker.core.data

import androidx.room.withTransaction
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.dao.BudgetRow
import com.vbm.money.tracker.core.database.entity.BudgetEntity
import com.vbm.money.tracker.core.model.Budget
import com.vbm.money.tracker.core.model.BudgetDraft
import com.vbm.money.tracker.core.model.BudgetPeriod
import com.vbm.money.tracker.core.model.BudgetProgress
import com.vbm.money.tracker.core.model.Frequency
import com.vbm.money.tracker.core.model.GuestLimitReachedException
import com.vbm.money.tracker.core.model.GuestLimits
import com.vbm.money.tracker.core.model.RecurringDraft
import com.vbm.money.tracker.core.model.RecurringRule
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.core.model.UpcomingPayment
import com.vbm.money.tracker.core.network.BudgetDto
import com.vbm.money.tracker.core.network.BudgetRequest
import com.vbm.money.tracker.core.network.MoneyApi
import com.vbm.money.tracker.core.network.RecurringDto
import com.vbm.money.tracker.core.network.RecurringRequest
import com.vbm.money.tracker.core.network.apiCall
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Budgets. Progress is worked out on the phone from its own transactions, so it shows offline and
 * moves the moment something is added. Signed in, the server owns the list: changes go to it
 * first and the table here follows. A guest keeps one budget on all spending, on the phone.
 */
@Singleton
class BudgetRepository @Inject constructor(
    private val db: MoneyDatabase,
    private val api: MoneyApi,
    private val env: Environment,
    private val accountMode: AccountMode,
) {
    private val dao = db.budgetDao()

    fun observeBudgets(): Flow<List<Budget>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    /** Every active budget with what was spent in the period that contains today. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeProgress(today: LocalDate = LocalDate.now(env.clock)): Flow<List<BudgetProgress>> =
        dao.observeAll().flatMapLatest { rows ->
            val active = rows.map { it.toModel() }.filter { it.active }
            if (active.isEmpty()) return@flatMapLatest flowOf(emptyList())
            combine(
                active.map { b ->
                    val start = b.period.startOf(today)
                    val end = b.period.endAfter(start)
                    val from = start.atStartOfDay(env.zone).toInstant().toEpochMilli()
                    val to = end.atStartOfDay(env.zone).toInstant().toEpochMilli()
                    dao.observeSpent(b.categoryId?.toString(), com.vbm.money.tracker.core.model.Currencies.current, from, to)
                        .map { spent -> BudgetProgress(b, start, end.minusDays(1), spent) }
                },
            ) { it.toList() }
        }

    suspend fun save(draft: BudgetDraft): UUID {
        require(draft.amount > 0) { "A budget needs an amount" }
        val id = draft.id ?: env.newId()
        if (accountMode.isGuest()) {
            db.withTransaction {
                val others = dao.all().filter { it.id != id.toString() }
                if (draft.categoryId != null || others.size >= GuestLimits.MAX_BUDGETS) {
                    throw GuestLimitReachedException(GuestLimitReachedException.Limit.BUDGETS)
                }
                val now = env.now()
                val created = dao.getById(id.toString())?.createdAt ?: now
                dao.upsert(draft.toEntity(id, created, now))
            }
        } else {
            val body = draft.toRequest(id)
            val saved = apiCall { if (draft.id == null) api.createBudget(body) else api.updateBudget(id.toString(), body) }
            dao.upsert(saved.toEntity())
        }
        return id
    }

    suspend fun delete(id: UUID) {
        if (!accountMode.isGuest()) apiCall { api.deleteBudget(id.toString()) }
        dao.delete(id.toString())
    }

    /** Signed in: replaces the phone's copy with the server's list. */
    suspend fun refresh() {
        if (accountMode.isGuest()) return
        dao.replaceAll(apiCall { api.budgets() }.map { it.toEntity() })
    }

    /** After a guest signs in and moves their data: sends the guest's budgets to the account. */
    internal suspend fun uploadGuestBudgets() {
        val mine = dao.all()
        if (mine.isEmpty()) return
        mine.forEach { b ->
            runCatching { apiCall { api.createBudget(b.toDraft().toRequest(UUID.fromString(b.id))) } }
        }
        runCatching { refresh() }
    }

    private fun BudgetDraft.toEntity(id: UUID, createdAt: Long, now: Long) = BudgetEntity(
        id = id.toString(),
        categoryId = categoryId?.toString(),
        period = period.name,
        amount = amount,
        currency = com.vbm.money.tracker.core.model.Currencies.current,
        alertThresholdPct = alertThresholdPct,
        createdAt = createdAt,
        updatedAt = now,
    )

    private fun BudgetDto.toEntity(): BudgetEntity {
        val now = env.now()
        return BudgetEntity(
            id = id,
            categoryId = categoryId,
            period = period,
            amount = rupeesToPaise(amount),
            currency = currency,
            alertThresholdPct = alertThresholdPct,
            active = active,
            createdAt = now,
            updatedAt = now,
        )
    }
}

/**
 * Recurring rules live on the server, which adds their transactions on schedule; the phone gets
 * them with the next sync. So this needs an account and a connection.
 */
@Singleton
class RecurringRepository @Inject constructor(
    private val api: MoneyApi,
    private val env: Environment,
) {
    suspend fun rules(): List<RecurringRule> = apiCall { api.recurring() }.map { it.toModel() }.sortedBy { it.nextRunAt ?: Instant.MAX }

    suspend fun upcoming(days: Int = 30): List<UpcomingPayment> = apiCall { api.upcoming(days) }.map {
        UpcomingPayment(UUID.fromString(it.ruleId), Instant.parse(it.runAt), TransactionType.valueOf(it.type), rupeesToPaise(it.amount), it.payee)
    }

    suspend fun save(draft: RecurringDraft): RecurringRule {
        val id = draft.id ?: env.newId()
        val body = RecurringRequest(
            id = id.toString(),
            type = draft.type.name,
            amount = paiseToRupeesDouble(draft.amount),
            sourceAccountId = draft.sourceAccountId?.toString(),
            destinationAccountId = draft.destinationAccountId?.toString(),
            categoryId = draft.categoryId?.toString(),
            payee = draft.payee?.trim()?.takeIf { it.isNotEmpty() },
            note = draft.note?.trim()?.takeIf { it.isNotEmpty() },
            frequency = draft.frequency.name,
            interval = draft.interval,
            startAt = if (draft.id == null) draft.startAt.toString() else null,
            active = draft.active,
        )
        return apiCall { if (draft.id == null) api.createRecurring(body) else api.updateRecurring(id.toString(), body) }.toModel()
    }

    /** Pauses or resumes a rule; the rest stays as it is. */
    suspend fun setActive(rule: RecurringRule, active: Boolean): RecurringRule = save(
        RecurringDraft(
            id = rule.id, type = rule.type, amount = rule.amount, sourceAccountId = rule.sourceAccountId,
            destinationAccountId = rule.destinationAccountId, categoryId = rule.categoryId, payee = rule.payee,
            note = rule.note, frequency = rule.frequency, interval = rule.interval,
            startAt = rule.nextRunAt ?: env.clock.instant(), active = active,
        ),
    )

    suspend fun delete(id: UUID) = apiCall { api.deleteRecurring(id.toString()) }
}

private fun BudgetRow.toModel() = Budget(
    id = UUID.fromString(budget.id),
    categoryId = budget.categoryId?.let(UUID::fromString),
    categoryName = categoryName,
    categoryIcon = categoryIcon,
    categoryColor = categoryColor,
    period = runCatching { BudgetPeriod.valueOf(budget.period) }.getOrDefault(BudgetPeriod.MONTHLY),
    amount = budget.amount,
    alertThresholdPct = budget.alertThresholdPct,
    active = budget.active,
)

private fun BudgetEntity.toDraft() = BudgetDraft(
    id = UUID.fromString(id),
    categoryId = categoryId?.let(UUID::fromString),
    period = runCatching { BudgetPeriod.valueOf(period) }.getOrDefault(BudgetPeriod.MONTHLY),
    amount = amount,
    alertThresholdPct = alertThresholdPct,
)

private fun BudgetDraft.toRequest(id: UUID) = BudgetRequest(
    id = id.toString(),
    categoryId = categoryId?.toString(),
    period = period.name,
    amount = paiseToRupeesDouble(amount),
    alertThresholdPct = alertThresholdPct,
)

private fun RecurringDto.toModel() = RecurringRule(
    id = UUID.fromString(id),
    type = TransactionType.valueOf(type),
    amount = rupeesToPaise(amount),
    sourceAccountId = sourceAccountId?.let(UUID::fromString),
    destinationAccountId = destinationAccountId?.let(UUID::fromString),
    categoryId = categoryId?.let(UUID::fromString),
    payee = payee,
    note = note,
    frequency = runCatching { Frequency.valueOf(frequency) }.getOrDefault(Frequency.MONTHLY),
    interval = interval,
    nextRunAt = nextRunAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
    endAt = endAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
    active = active,
)

internal fun rupeesToPaise(rupees: Double): Long = BigDecimal.valueOf(rupees).movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()

internal fun paiseToRupeesDouble(paise: Long): Double = BigDecimal.valueOf(paise).movePointLeft(2).toDouble()
