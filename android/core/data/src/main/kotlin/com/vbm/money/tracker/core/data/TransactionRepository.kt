package com.vbm.money.tracker.core.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.room.withTransaction
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.entity.OutboxEntity
import com.vbm.money.tracker.core.database.entity.SyncStatus
import com.vbm.money.tracker.core.database.entity.TransactionEntity
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.PeriodTotals
import com.vbm.money.tracker.core.model.Transaction
import com.vbm.money.tracker.core.model.TransactionListItem
import com.vbm.money.tracker.core.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.YearMonth
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** What the add sheet hands over. [id] is null for a new transaction. */
data class TransactionDraft(
    val id: UUID? = null,
    val type: TransactionType,
    val amount: Long,
    val sourceAccountId: UUID?,
    val destinationAccountId: UUID?,
    val categoryId: UUID?,
    val occurredAt: Instant,
    val note: String? = null,
    val payee: String? = null,
    val currency: String = "INR",
    /** Needed for LEND and BORROW, refused on the other types. */
    val debtId: UUID? = null,
)

@Singleton
class TransactionRepository @Inject constructor(
    private val db: MoneyDatabase,
    private val env: Environment,
) {
    private val dao = db.transactionDao()

    fun pagedTransactions(
        query: String = "",
        type: TransactionType? = null,
        accountId: UUID? = null,
    ): Flow<PagingData<TransactionListItem>> =
        Pager(PagingConfig(pageSize = 40, prefetchDistance = 20, enablePlaceholders = false)) {
            dao.pagingSource(query.trim(), type?.name, accountId?.toString())
        }.flow.map { page -> page.map { it.toModel() } }

    /** Income and expense in the given month, in the user's time zone. */
    fun observeMonthTotals(month: YearMonth = YearMonth.now(env.clock)): Flow<PeriodTotals> {
        val from = month.atDay(1).atStartOfDay(env.zone).toInstant().toEpochMilli()
        val to = month.plusMonths(1).atDay(1).atStartOfDay(env.zone).toInstant().toEpochMilli()
        return dao.observeTotals(from, to).map { PeriodTotals(it.income, it.expense) }
    }

    fun observeTopExpenseCategoryIds(limit: Int = 5): Flow<List<UUID>> =
        dao.observeTopExpenseCategoryIds(limit).map { ids -> ids.map { it.toUuid() } }

    fun observeCount(): Flow<Int> = dao.observeCount()

    suspend fun get(id: UUID): Transaction? = dao.getById(id.toString())?.takeIf { it.deletedAt == null }?.toModel()

    /** Validates against the same rules as the backend's check constraint, then saves and queues for sync. */
    suspend fun save(draft: TransactionDraft): UUID {
        val id = draft.id ?: env.newId()
        db.withTransaction {
            validate(draft)
            val now = env.now()
            val existing = dao.getById(id.toString())
            dao.upsert(
                TransactionEntity(
                    id = id.toString(),
                    type = draft.type.name,
                    amount = draft.amount,
                    currency = draft.currency,
                    sourceAccountId = draft.sourceAccountId?.toString(),
                    destinationAccountId = draft.destinationAccountId?.toString(),
                    categoryId = draft.categoryId?.toString(),
                    occurredAt = draft.occurredAt.toEpochMilli(),
                    payee = draft.payee?.trim()?.ifBlank { null },
                    note = draft.note?.trim()?.ifBlank { null },
                    debtId = draft.debtId?.toString(),
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                    version = existing?.version ?: 0,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
            queue(id.toString())
        }
        return id
    }

    /** Soft delete, so it can be undone and so the server hears about it. */
    suspend fun delete(id: UUID) = setDeleted(id, deleted = true)

    suspend fun restore(id: UUID) = setDeleted(id, deleted = false)

    private suspend fun setDeleted(id: UUID, deleted: Boolean) {
        db.withTransaction {
            val current = dao.getById(id.toString()) ?: return@withTransaction
            val now = env.now()
            dao.upsert(current.copy(deletedAt = if (deleted) now else null, updatedAt = now, syncStatus = SyncStatus.PENDING))
            queue(current.id)
        }
    }

    private suspend fun validate(d: TransactionDraft) {
        fun fail(r: ValidationException.Reason): Nothing = throw ValidationException(r)
        if (d.amount <= 0) fail(ValidationException.Reason.AMOUNT_NOT_POSITIVE)
        when (d.type) {
            TransactionType.EXPENSE -> {
                if (d.sourceAccountId == null) fail(ValidationException.Reason.SOURCE_REQUIRED)
                if (d.destinationAccountId != null) fail(ValidationException.Reason.UNEXPECTED_ACCOUNT)
            }
            TransactionType.INCOME -> {
                if (d.destinationAccountId == null) fail(ValidationException.Reason.DESTINATION_REQUIRED)
                if (d.sourceAccountId != null) fail(ValidationException.Reason.UNEXPECTED_ACCOUNT)
            }
            TransactionType.TRANSFER -> {
                if (d.sourceAccountId == null) fail(ValidationException.Reason.SOURCE_REQUIRED)
                if (d.destinationAccountId == null) fail(ValidationException.Reason.DESTINATION_REQUIRED)
                if (d.sourceAccountId == d.destinationAccountId) fail(ValidationException.Reason.SAME_SOURCE_AND_DESTINATION)
            }
            TransactionType.LEND -> {
                if (d.sourceAccountId == null) fail(ValidationException.Reason.SOURCE_REQUIRED)
                if (d.destinationAccountId != null) fail(ValidationException.Reason.UNEXPECTED_ACCOUNT)
            }
            TransactionType.BORROW -> {
                if (d.destinationAccountId == null) fail(ValidationException.Reason.DESTINATION_REQUIRED)
                if (d.sourceAccountId != null) fail(ValidationException.Reason.UNEXPECTED_ACCOUNT)
            }
        }
        if (d.type.isDebtMove) {
            val debt = d.debtId?.let { db.debtDao().getById(it.toString()) }
            if (debt == null || debt.deletedAt != null) fail(ValidationException.Reason.DEBT_REQUIRED)
        } else if (d.debtId != null) {
            fail(ValidationException.Reason.DEBT_REQUIRED)
        }
        val accounts = db.accountDao()
        listOfNotNull(d.sourceAccountId, d.destinationAccountId).forEach {
            val a = accounts.getById(it.toString())
            if (a == null || a.deletedAt != null) fail(ValidationException.Reason.UNKNOWN_SOURCE)
        }
        d.categoryId?.let {
            val c = db.categoryDao().getById(it.toString()) ?: fail(ValidationException.Reason.UNKNOWN_CATEGORY)
            val expected = when (d.type) {
                TransactionType.INCOME -> CategoryType.INCOME
                TransactionType.EXPENSE -> CategoryType.EXPENSE
                TransactionType.TRANSFER -> CategoryType.TRANSFER
                TransactionType.LEND, TransactionType.BORROW -> CategoryType.DEBT
            }
            if (c.type != expected.name) fail(ValidationException.Reason.CATEGORY_TYPE_MISMATCH)
        }
    }

    private suspend fun queue(id: String) = db.outboxDao().enqueue(
        OutboxEntity(entity = OutboxEntity.TRANSACTION, entityId = id, createdAt = env.now()),
    )
}
