package com.vbm.money.tracker.core.database.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class CategoryTotalRow(
    @ColumnInfo(name = "category_id") val categoryId: String?,
    val name: String?,
    val icon: String?,
    val color: String?,
    val total: Long,
    val count: Int,
)

data class DayTotalRow(
    /** Days since 1970-01-01 in the user's time zone. */
    @ColumnInfo(name = "epoch_day") val epochDay: Long,
    val income: Long,
    val expense: Long,
)

data class SourceFlowRow(
    @ColumnInfo(name = "account_id") val accountId: String,
    val name: String,
    val type: String,
    val color: String?,
    val inflow: Long,
    val outflow: Long,
)

/**
 * Aggregates for the Dashboard and Reports. Each runs over the indexed occurred_at column, so a
 * period of a few years still answers in milliseconds. Time ranges are [from, to) in UTC millis.
 */
@Dao
interface ReportDao {
    @Query(
        """
        SELECT t.category_id AS category_id, c.name AS name, c.icon AS icon, c.color AS color,
            SUM(t.amount) AS total, COUNT(*) AS count
        FROM transactions t
        LEFT JOIN categories c ON c.id = t.category_id
        WHERE t.deleted_at IS NULL AND t.type = :type
          AND t.occurred_at >= :fromMillis AND t.occurred_at < :toMillis
        GROUP BY t.category_id
        ORDER BY total DESC
        """,
    )
    fun observeCategoryTotals(type: String, fromMillis: Long, toMillis: Long): Flow<List<CategoryTotalRow>>

    /**
     * Income and expense per local day. [offsetMillis] is the zone's UTC offset; India has no
     * daylight saving, and elsewhere a day near a DST switch may shift by an hour.
     */
    @Query(
        """
        SELECT (occurred_at + :offsetMillis) / 86400000 AS epoch_day,
            COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount END), 0) AS income,
            COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount END), 0) AS expense
        FROM transactions
        WHERE deleted_at IS NULL AND type != 'TRANSFER'
          AND occurred_at >= :fromMillis AND occurred_at < :toMillis
        GROUP BY epoch_day
        ORDER BY epoch_day
        """,
    )
    fun observeDailyTotals(fromMillis: Long, toMillis: Long, offsetMillis: Long): Flow<List<DayTotalRow>>

    /** Money into and out of each source in the period; transfers count on both sides. */
    @Query(
        """
        SELECT a.id AS account_id, a.name AS name, a.type AS type, a.color AS color,
            COALESCE((SELECT SUM(t.amount) FROM transactions t
                      WHERE t.destination_account_id = a.id AND t.deleted_at IS NULL
                        AND t.occurred_at >= :fromMillis AND t.occurred_at < :toMillis), 0) AS inflow,
            COALESCE((SELECT SUM(t.amount) FROM transactions t
                      WHERE t.source_account_id = a.id AND t.deleted_at IS NULL
                        AND t.occurred_at >= :fromMillis AND t.occurred_at < :toMillis), 0) AS outflow
        FROM accounts a
        WHERE a.deleted_at IS NULL
        ORDER BY a.archived, a.created_at
        """,
    )
    fun observeSourceFlows(fromMillis: Long, toMillis: Long): Flow<List<SourceFlowRow>>

    @Query(
        """
        SELECT COUNT(*) FROM transactions
        WHERE deleted_at IS NULL AND occurred_at >= :fromMillis AND occurred_at < :toMillis
        """,
    )
    fun observeCount(fromMillis: Long, toMillis: Long): Flow<Int>

    /** Everything in the period, oldest first, with names joined in; used for CSV export. */
    @Query(
        """
        SELECT t.*,
            c.name AS category_name, c.icon AS category_icon, c.color AS category_color,
            s.name AS source_name, d.name AS destination_name
        FROM transactions t
        LEFT JOIN categories c ON c.id = t.category_id
        LEFT JOIN accounts s ON s.id = t.source_account_id
        LEFT JOIN accounts d ON d.id = t.destination_account_id
        WHERE t.deleted_at IS NULL AND t.occurred_at >= :fromMillis AND t.occurred_at < :toMillis
        ORDER BY t.occurred_at, t.created_at
        """,
    )
    suspend fun rowsBetween(fromMillis: Long, toMillis: Long): List<TransactionRow>

    @Query("SELECT MIN(occurred_at) FROM transactions WHERE deleted_at IS NULL")
    fun observeFirstTransactionAt(): Flow<Long?>
}

