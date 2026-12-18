package com.vbm.money.tracker.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Upsert
import com.vbm.money.tracker.core.database.entity.DebtEntity
import com.vbm.money.tracker.core.database.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

/** A debt with what has been paid back so far and its category's look. */
data class DebtRow(
    @Embedded val debt: DebtEntity,
    /** Repayments: BORROW money for a LENT debt, LEND money for a BORROWED one. */
    val repaid: Long,
    @ColumnInfo(name = "category_name") val categoryName: String?,
    @ColumnInfo(name = "category_icon") val categoryIcon: String?,
    @ColumnInfo(name = "category_color") val categoryColor: String?,
)

/** Money moved for debts in a time range, by the debt's direction and the move's type. */
data class DebtMoveSum(val direction: String, val type: String, val total: Long)

@Dao
interface DebtDao {
    @Query(
        """
        SELECT d.direction AS direction, t.type AS type, SUM(t.amount) AS total
        FROM transactions t JOIN debts d ON d.id = t.debt_id
        WHERE t.deleted_at IS NULL AND d.deleted_at IS NULL AND t.occurred_at >= :fromMillis AND t.occurred_at < :toMillis
        GROUP BY d.direction, t.type
        """,
    )
    fun observeMoveSums(fromMillis: Long, toMillis: Long): Flow<List<DebtMoveSum>>

    @Query(
        """
        SELECT d.*,
            COALESCE((SELECT SUM(t.amount) FROM transactions t
                      WHERE t.debt_id = d.id AND t.deleted_at IS NULL
                        AND t.type = CASE d.direction WHEN 'LENT' THEN 'BORROW' ELSE 'LEND' END), 0) AS repaid,
            c.name AS category_name, c.icon AS category_icon, c.color AS category_color
        FROM debts d LEFT JOIN categories c ON c.id = d.category_id
        WHERE d.deleted_at IS NULL
        ORDER BY d.settled_at IS NOT NULL, d.occurred_at DESC
        """,
    )
    fun observeAll(): Flow<List<DebtRow>>

    @Query("SELECT * FROM debts WHERE id = :id")
    suspend fun getById(id: String): DebtEntity?

    @Query("SELECT * FROM transactions WHERE debt_id = :id AND deleted_at IS NULL ORDER BY occurred_at")
    fun observeMoves(id: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE debt_id = :id AND deleted_at IS NULL")
    suspend fun moves(id: String): List<TransactionEntity>

    @Upsert
    suspend fun upsert(debt: DebtEntity)

    @Upsert
    suspend fun upsertAll(debts: List<DebtEntity>)

    @Query("SELECT * FROM debts WHERE id IN (:ids)")
    suspend fun byIds(ids: List<String>): List<DebtEntity>

    @Query("SELECT * FROM debts WHERE deleted_at IS NULL ORDER BY created_at")
    suspend fun live(): List<DebtEntity>

    @Query("UPDATE debts SET version = :version WHERE id = :id")
    suspend fun setVersion(id: String, version: Int)

    @Query("UPDATE debts SET sync_status = 'CONFLICT' WHERE id = :id")
    suspend fun markProblem(id: String)

    @Query("DELETE FROM debts")
    suspend fun wipe()
}
