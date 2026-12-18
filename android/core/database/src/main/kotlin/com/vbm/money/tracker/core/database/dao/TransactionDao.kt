package com.vbm.money.tracker.core.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vbm.money.tracker.core.database.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    /** Expenses in [fromMillis, toMillis), for the daily "did you miss one?" reminder. */
    @Query("SELECT COUNT(*) FROM transactions WHERE deleted_at IS NULL AND type = 'EXPENSE' AND occurred_at >= :fromMillis AND occurred_at < :toMillis")
    suspend fun countExpenses(fromMillis: Long, toMillis: Long): Int

    /** The Home list: newest first, with names joined in, filtered by type and a search text. */
    @Query(
        """
        SELECT t.*,
            c.name AS category_name, c.icon AS category_icon, c.color AS category_color,
            s.name AS source_name, d.name AS destination_name
        FROM transactions t
        LEFT JOIN categories c ON c.id = t.category_id
        LEFT JOIN accounts s ON s.id = t.source_account_id
        LEFT JOIN accounts d ON d.id = t.destination_account_id
        WHERE t.deleted_at IS NULL
          AND (:type IS NULL OR t.type = :type)
          AND (:accountId IS NULL OR t.source_account_id = :accountId OR t.destination_account_id = :accountId)
          AND (:query = ''
               OR t.note LIKE '%' || :query || '%'
               OR t.payee LIKE '%' || :query || '%'
               OR c.name LIKE '%' || :query || '%')
        ORDER BY t.occurred_at DESC, t.created_at DESC
        """,
    )
    fun pagingSource(query: String, type: String?, accountId: String?): PagingSource<Int, TransactionRow>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount END), 0) AS income,
            COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount END), 0) AS expense
        FROM transactions
        WHERE deleted_at IS NULL AND occurred_at >= :fromMillis AND occurred_at < :toMillis
        """,
    )
    fun observeTotals(fromMillis: Long, toMillis: Long): Flow<TotalsRow>

    /** Most used expense categories, for the quick-add chips on Home. */
    @Query(
        """
        SELECT category_id FROM transactions
        WHERE deleted_at IS NULL AND type = 'EXPENSE' AND category_id IS NOT NULL
        GROUP BY category_id ORDER BY COUNT(*) DESC, MAX(occurred_at) DESC LIMIT :limit
        """,
    )
    fun observeTopExpenseCategoryIds(limit: Int): Flow<List<String>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT COUNT(*) FROM transactions WHERE deleted_at IS NULL")
    fun observeCount(): Flow<Int>

    @Query(
        """
        SELECT COUNT(*) FROM transactions
        WHERE deleted_at IS NULL AND (source_account_id = :accountId OR destination_account_id = :accountId)
        """,
    )
    suspend fun countForAccount(accountId: String): Int

    @Upsert
    suspend fun upsert(transaction: TransactionEntity)
}
