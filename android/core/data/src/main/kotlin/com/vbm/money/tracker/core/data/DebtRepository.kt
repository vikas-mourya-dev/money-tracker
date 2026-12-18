package com.vbm.money.tracker.core.data

import androidx.room.withTransaction
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.dao.DebtRow
import com.vbm.money.tracker.core.database.entity.DebtEntity
import com.vbm.money.tracker.core.database.entity.OutboxEntity
import com.vbm.money.tracker.core.database.entity.SyncStatus
import com.vbm.money.tracker.core.model.Debt
import com.vbm.money.tracker.core.model.DebtDirection
import com.vbm.money.tracker.core.model.Transaction
import com.vbm.money.tracker.core.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** What the "lent or borrowed" form hands over. */
data class DebtDraft(
    val person: String,
    val direction: DebtDirection,
    /** Paise. */
    val amount: Long,
    /**
     * Where the money left (lent) or arrived (borrowed). Null keeps it as a plain record: it shows in the
     * debt's history but no source balance changes.
     */
    val accountId: UUID?,
    val categoryId: UUID?,
    val occurredAt: Instant,
    val dueDate: LocalDate? = null,
    val note: String? = null,
)

/** Totals for the top of the screen: what others still owe you, and what you still owe. */
data class DebtTotals(val owedToYou: Long, val youOwe: Long)

/** Lending in a period, for reports: new loans each way, and repayments each way. Paise. */
data class DebtPeriod(val lent: Long = 0, val borrowed: Long = 0, val gotBack: Long = 0, val paidBack: Long = 0) {
    val isEmpty: Boolean get() = lent == 0L && borrowed == 0L && gotBack == 0L && paidBack == 0L
}

/**
 * Money lent to and borrowed from people. A debt has no account: the money moves through LEND
 * (money out) and BORROW (money in) transactions that carry its id, so source balances stay right
 * and reports don't count it as spending or income.
 */
@Singleton
class DebtRepository @Inject constructor(
    private val db: MoneyDatabase,
    private val env: Environment,
    private val transactions: TransactionRepository,
) {
    private val dao = db.debtDao()

    fun observeDebts(): Flow<List<Debt>> = dao.observeAll().map { rows -> rows.map { it.toModel() } }

    fun observeTotals(): Flow<DebtTotals> = observeDebts().map { list ->
        val open = list.filter { !it.settled }
        DebtTotals(
            owedToYou = open.filter { it.direction == DebtDirection.LENT }.sumOf { it.outstanding },
            youOwe = open.filter { it.direction == DebtDirection.BORROWED }.sumOf { it.outstanding },
        )
    }

    /** Lending and repayments that happened between [start] and [end], both days included. */
    fun observePeriod(start: LocalDate, end: LocalDate): Flow<DebtPeriod> {
        val from = start.atStartOfDay(env.zone).toInstant().toEpochMilli()
        val to = end.plusDays(1).atStartOfDay(env.zone).toInstant().toEpochMilli()
        return dao.observeMoveSums(from, to).map { rows ->
            fun sum(direction: DebtDirection, type: TransactionType) =
                rows.filter { it.direction == direction.name && it.type == type.name }.sumOf { it.total }
            DebtPeriod(
                lent = sum(DebtDirection.LENT, TransactionType.LEND),
                borrowed = sum(DebtDirection.BORROWED, TransactionType.BORROW),
                gotBack = sum(DebtDirection.LENT, TransactionType.BORROW),
                paidBack = sum(DebtDirection.BORROWED, TransactionType.LEND),
            )
        }
    }

    /** Every money move of one debt, oldest first: the first lend or borrow, then the repayments. */
    fun observeMoves(id: UUID): Flow<List<Transaction>> = dao.observeMoves(id.toString()).map { rows -> rows.map { it.toModel() } }

    suspend fun create(draft: DebtDraft): UUID {
        val person = draft.person.trim()
        if (person.isBlank()) throw ValidationException(ValidationException.Reason.PERSON_BLANK)
        if (draft.amount <= 0) throw ValidationException(ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        val id = env.newId()
        db.withTransaction {
            val now = env.now()
            dao.upsert(
                DebtEntity(
                    id = id.toString(), person = person, direction = draft.direction.name, amount = draft.amount,
                    currency = com.vbm.money.tracker.core.model.Currencies.current, categoryId = draft.categoryId?.toString(), occurredAt = draft.occurredAt.toEpochMilli(),
                    dueDate = draft.dueDate?.toString(), note = draft.note?.trim()?.ifBlank { null }, settledAt = null,
                    createdAt = now, updatedAt = now,
                ),
            )
            queue(id)
            // Lent: money leaves the account. Borrowed: it arrives. No account: just the record.
            val type = if (draft.direction == DebtDirection.LENT) TransactionType.LEND else TransactionType.BORROW
            transactions.save(move(type, draft.amount, draft.accountId, draft.categoryId, draft.occurredAt, person, null, id))
        }
        return id
    }

    suspend fun update(id: UUID, person: String, amount: Long, categoryId: UUID?, dueDate: LocalDate?, note: String?) {
        if (person.isBlank()) throw ValidationException(ValidationException.Reason.PERSON_BLANK)
        if (amount <= 0) throw ValidationException(ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        db.withTransaction {
            val current = dao.getById(id.toString()) ?: return@withTransaction
            dao.upsert(
                current.copy(
                    person = person.trim(), amount = amount, categoryId = categoryId?.toString(), dueDate = dueDate?.toString(),
                    note = note?.trim()?.ifBlank { null }, updatedAt = env.now(), syncStatus = SyncStatus.PENDING,
                ),
            )
            queue(id)
        }
    }

    /**
     * A repayment: they paid you back (money into [accountId]) or you paid them back (money out of it).
     * With no [accountId] it is only noted, and no balance moves. Marks the debt settled once nothing is left.
     */
    suspend fun recordRepayment(id: UUID, amount: Long, accountId: UUID?, at: Instant, note: String? = null) {
        if (amount <= 0) throw ValidationException(ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        db.withTransaction {
            val debt = dao.getById(id.toString()) ?: throw ValidationException(ValidationException.Reason.DEBT_REQUIRED)
            val type = if (debt.direction == DebtDirection.LENT.name) TransactionType.BORROW else TransactionType.LEND
            transactions.save(move(type, amount, accountId, debt.categoryId?.let(UUID::fromString), at, debt.person, note, id))
            val repaid = dao.moves(id.toString()).filter { it.type == type.name }.sumOf { it.amount }
            if (repaid >= debt.amount && debt.settledAt == null) {
                dao.upsert(debt.copy(settledAt = env.now(), updatedAt = env.now(), syncStatus = SyncStatus.PENDING))
                queue(id)
            }
        }
    }

    suspend fun setSettled(id: UUID, settled: Boolean) = db.withTransaction {
        val current = dao.getById(id.toString()) ?: return@withTransaction
        val now = env.now()
        dao.upsert(current.copy(settledAt = if (settled) now else null, updatedAt = now, syncStatus = SyncStatus.PENDING))
        queue(id)
    }

    /** Deletes the debt and its money moves, so source balances go back to how they were. */
    suspend fun delete(id: UUID) = db.withTransaction {
        val current = dao.getById(id.toString()) ?: return@withTransaction
        dao.moves(id.toString()).forEach { transactions.delete(UUID.fromString(it.id)) }
        val now = env.now()
        dao.upsert(current.copy(deletedAt = now, updatedAt = now, syncStatus = SyncStatus.PENDING))
        queue(id)
    }

    private fun move(
        type: TransactionType, amount: Long, account: UUID?, categoryId: UUID?, at: Instant, person: String, note: String?, debtId: UUID,
    ) = TransactionDraft(
        type = type,
        amount = amount,
        sourceAccountId = account.takeIf { type == TransactionType.LEND },
        destinationAccountId = account.takeIf { type == TransactionType.BORROW },
        categoryId = categoryId,
        occurredAt = at,
        note = note,
        payee = person,
        debtId = debtId,
    )

    private suspend fun queue(id: UUID) = db.outboxDao().enqueue(
        OutboxEntity(entity = OutboxEntity.DEBT, entityId = id.toString(), createdAt = env.now()),
    )
}

internal fun DebtRow.toModel() = Debt(
    id = UUID.fromString(debt.id),
    person = debt.person,
    direction = DebtDirection.valueOf(debt.direction),
    amount = debt.amount,
    repaid = repaid,
    categoryId = debt.categoryId?.let(UUID::fromString),
    categoryName = categoryName,
    categoryIcon = categoryIcon,
    categoryColor = categoryColor,
    occurredAt = Instant.ofEpochMilli(debt.occurredAt),
    dueDate = debt.dueDate?.let(LocalDate::parse),
    note = debt.note,
    settledAt = debt.settledAt?.let(Instant::ofEpochMilli),
)
