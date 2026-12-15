package com.vbm.money.tracker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vbm.money.tracker.core.database.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query(
        """
        SELECT * FROM categories
        WHERE deleted_at IS NULL AND type = :type AND (:includeArchived OR archived = 0)
        ORDER BY sort_order, name
        """,
    )
    fun observe(type: String, includeArchived: Boolean): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories WHERE deleted_at IS NULL AND is_system = 0")
    suspend fun countCustom(): Int

    @Query(
        """
        SELECT COUNT(*) FROM categories
        WHERE deleted_at IS NULL AND type = :type AND id != :exceptId AND lower(name) = lower(:name)
        """,
    )
    suspend fun countWithName(type: String, name: String, exceptId: String): Int

    @Query("SELECT COALESCE(MAX(sort_order), 0) FROM categories WHERE type = :type")
    suspend fun maxSortOrder(type: String): Int

    @Upsert
    suspend fun upsert(category: CategoryEntity)

    @Upsert
    suspend fun upsertAll(categories: List<CategoryEntity>)
}
