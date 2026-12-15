package com.vbm.money.tracker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vbm.money.tracker.core.database.entity.AccountEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    /**
     * Balance = opening balance + money in (as destination) - money out (as source), over live
     * transactions. Worked out in SQL so it is right offline; the server's value replaces it after sync.
     */
    @Query(
        """
        SELECT a.*,
            a.opening_balance
            + COALESCE((SELECT SUM(t.amount) FROM transactions t
                        WHERE t.destination_account_id = a.id AND t.deleted_at IS NULL), 0)
            - COALESCE((SELECT SUM(t.amount) FROM transactions t
                        WHERE t.source_account_id = a.id AND t.deleted_at IS NULL), 0)
            AS current_balance
        FROM accounts a
        WHERE a.deleted_at IS NULL AND (:includeArchived OR a.archived = 0)
        ORDER BY a.archived, a.created_at
        """,
    )
    fun observeWithBalance(includeArchived: Boolean): Flow<List<AccountWithBalance>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: String): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts WHERE deleted_at IS NULL")
    suspend fun countLive(): Int

    @Query("SELECT COUNT(*) FROM accounts WHERE deleted_at IS NULL AND id != :exceptId AND lower(name) = lower(:name)")
    suspend fun countWithName(name: String, exceptId: String): Int

    @Upsert
    suspend fun upsert(account: AccountEntity)
}
