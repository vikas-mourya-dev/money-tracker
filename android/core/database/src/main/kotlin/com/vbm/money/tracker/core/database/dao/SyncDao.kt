package com.vbm.money.tracker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vbm.money.tracker.core.database.entity.AccountEntity
import com.vbm.money.tracker.core.database.entity.CategoryEntity
import com.vbm.money.tracker.core.database.entity.SyncStateEntity
import com.vbm.money.tracker.core.database.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

/** Queries the sync engine and guest import need, across tables. */
@Dao
interface SyncDao {
    @Query("SELECT seq FROM sync_outbox WHERE entity = :entity AND entity_id = :id")
    suspend fun outboxSeq(entity: String, id: String): Long?

    @Query("DELETE FROM sync_outbox WHERE seq = :seq")
    suspend fun deleteOutbox(seq: Long)

    @Query("DELETE FROM sync_outbox WHERE entity = :entity AND entity_id = :id")
    suspend fun deleteOutboxFor(entity: String, id: String)

    @Query("UPDATE sync_outbox SET attempts = attempts + 1 WHERE seq = :seq")
    suspend fun bumpAttempts(seq: Long)

    @Query("DELETE FROM sync_outbox")
    suspend fun clearOutbox()

    // Changing the currency relabels every amount; the numbers stay, nothing is converted.
    @Query("UPDATE accounts SET currency = :code WHERE currency <> :code")
    suspend fun relabelAccounts(code: String)

    @Query("UPDATE transactions SET currency = :code WHERE currency <> :code")
    suspend fun relabelTransactions(code: String)

    @Query("UPDATE debts SET currency = :code WHERE currency <> :code")
    suspend fun relabelDebts(code: String)

    @Query("UPDATE budgets SET currency = :code WHERE currency <> :code")
    suspend fun relabelBudgets(code: String)

    @Query("SELECT * FROM accounts WHERE id IN (:ids)")
    suspend fun accounts(ids: List<String>): List<AccountEntity>

    @Query("SELECT * FROM categories WHERE id IN (:ids)")
    suspend fun categories(ids: List<String>): List<CategoryEntity>

    @Query("SELECT * FROM transactions WHERE id IN (:ids)")
    suspend fun transactions(ids: List<String>): List<TransactionEntity>

    @Query("SELECT * FROM accounts WHERE deleted_at IS NULL ORDER BY created_at")
    suspend fun liveAccounts(): List<AccountEntity>

    @Query("SELECT * FROM categories WHERE deleted_at IS NULL AND is_system = 0 ORDER BY parent_id IS NOT NULL, created_at")
    suspend fun liveCustomCategories(): List<CategoryEntity>

    @Query("SELECT * FROM transactions WHERE deleted_at IS NULL ORDER BY occurred_at LIMIT :limit OFFSET :offset")
    suspend fun liveTransactions(limit: Int, offset: Int): List<TransactionEntity>

    @Query("SELECT COUNT(*) FROM accounts WHERE deleted_at IS NULL")
    suspend fun countAccounts(): Int

    @Query("SELECT COUNT(*) FROM categories WHERE deleted_at IS NULL AND is_system = 0")
    suspend fun countCustomCategories(): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE deleted_at IS NULL")
    suspend fun countTransactions(): Int

    @Query(
        """
        SELECT (SELECT COUNT(*) FROM accounts WHERE sync_status = 'CONFLICT')
             + (SELECT COUNT(*) FROM categories WHERE sync_status = 'CONFLICT')
             + (SELECT COUNT(*) FROM transactions WHERE sync_status = 'CONFLICT')
             + (SELECT COUNT(*) FROM debts WHERE sync_status = 'CONFLICT')
        """,
    )
    fun observeProblemCount(): Flow<Int>

    @Query("UPDATE accounts SET sync_status = 'CONFLICT' WHERE id = :id")
    suspend fun markAccountProblem(id: String)

    @Query("UPDATE categories SET sync_status = 'CONFLICT' WHERE id = :id")
    suspend fun markCategoryProblem(id: String)

    @Query("UPDATE transactions SET sync_status = 'CONFLICT' WHERE id = :id")
    suspend fun markTransactionProblem(id: String)

    @Query("UPDATE accounts SET version = :version WHERE id = :id")
    suspend fun setAccountVersion(id: String, version: Int)

    @Query("UPDATE categories SET version = :version WHERE id = :id")
    suspend fun setCategoryVersion(id: String, version: Int)

    @Query("UPDATE transactions SET version = :version WHERE id = :id")
    suspend fun setTransactionVersion(id: String, version: Int)

    @Query("UPDATE categories SET deleted_at = :now, sync_status = 'SYNCED' WHERE id = :id AND is_system = 0")
    suspend fun markCategoryDeleted(id: String, now: Long)

    @Upsert
    suspend fun upsertAccounts(rows: List<AccountEntity>)

    @Upsert
    suspend fun upsertCategories(rows: List<CategoryEntity>)

    @Upsert
    suspend fun upsertTransactions(rows: List<TransactionEntity>)

    @Query("SELECT * FROM sync_state WHERE entity = :entity")
    suspend fun state(entity: String): SyncStateEntity?

    @Query("SELECT last_synced_at FROM sync_state WHERE entity = :entity")
    fun observeLastSynced(entity: String): Flow<Long?>

    @Upsert
    suspend fun saveState(state: SyncStateEntity)

    @Query("DELETE FROM sync_state")
    suspend fun clearState()

    @Query("DELETE FROM transactions")
    suspend fun wipeTransactions()

    @Query("DELETE FROM accounts")
    suspend fun wipeAccounts()

    @Query("DELETE FROM categories WHERE is_system = 0")
    suspend fun wipeCustomCategories()
}
