package com.vbm.money.tracker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.vbm.money.tracker.core.database.entity.BudgetEntity
import kotlinx.coroutines.flow.Flow

/** A budget with its category's name, icon and colour for display. */
data class BudgetRow(
    @androidx.room.Embedded val budget: BudgetEntity,
    val categoryName: String?,
    val categoryIcon: String?,
    val categoryColor: String?,
)

@Dao
interface BudgetDao {
    @Query(
        """
        SELECT b.*, c.name AS categoryName, c.icon AS categoryIcon, c.color AS categoryColor
        FROM budgets b LEFT JOIN categories c ON c.id = b.category_id
        ORDER BY b.category_id IS NOT NULL, c.name COLLATE NOCASE
        """,
    )
    fun observeAll(): Flow<List<BudgetRow>>

    @Query("SELECT * FROM budgets")
    suspend fun all(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE id = :id")
    suspend fun getById(id: String): BudgetEntity?

    @Query("SELECT COUNT(*) FROM budgets")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM budgets")
    suspend fun wipe()

    /** Makes the table match the server's list. */
    @Transaction
    suspend fun replaceAll(budgets: List<BudgetEntity>) {
        wipe()
        budgets.forEach { upsert(it) }
    }

    /**
     * Spending between two instants (end exclusive), for all spending or for one category and
     * every category below it.
     */
    @Query(
        """
        WITH RECURSIVE tree(id) AS (
            SELECT :categoryId WHERE :categoryId IS NOT NULL
            UNION SELECT c.id FROM categories c JOIN tree t ON c.parent_id = t.id
        )
        SELECT COALESCE(SUM(amount), 0) FROM transactions
        WHERE deleted_at IS NULL AND type = 'EXPENSE' AND currency = :currency
          AND occurred_at >= :fromMillis AND occurred_at < :toMillis
          AND (:categoryId IS NULL OR category_id IN (SELECT id FROM tree))
        """,
    )
    fun observeSpent(categoryId: String?, currency: String, fromMillis: Long, toMillis: Long): Flow<Long>
}
