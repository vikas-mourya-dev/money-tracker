package com.vbm.money.tracker.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.vbm.money.tracker.core.database.entity.CategoryPrefEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryPrefDao {
    @Query("SELECT * FROM category_prefs")
    fun observeAll(): Flow<List<CategoryPrefEntity>>

    @Query("SELECT * FROM category_prefs")
    suspend fun all(): List<CategoryPrefEntity>

    @Query("SELECT * FROM category_prefs WHERE category_id = :id")
    suspend fun get(id: String): CategoryPrefEntity?

    @Query("SELECT COALESCE(MAX(pin_order), 0) FROM category_prefs WHERE pinned = 1")
    suspend fun maxPinOrder(): Int

    @Upsert
    suspend fun upsert(pref: CategoryPrefEntity)

    @Upsert
    suspend fun upsertAll(prefs: List<CategoryPrefEntity>)

    @Query("DELETE FROM category_prefs")
    suspend fun wipe()
}
