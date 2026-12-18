package com.vbm.money.tracker.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Sync state of a row. PENDING rows have local changes not yet sent; CONFLICT rows were rejected
 * by the server and wait for the user (milestone M3).
 */
enum class SyncStatus { SYNCED, PENDING, CONFLICT }

/*
 * Tables mirror the backend's Flyway schema (V1__init_schema.sql) column for column, plus the
 * sync columns: updatedAt, deletedAt (soft delete), version (server row version) and syncStatus.
 * IDs are UUID strings made on the phone, so a row keeps its id when it reaches the server.
 * Money is a Long in minor units; times are epoch milliseconds in UTC.
 */

@Entity(
    tableName = "accounts",
    indices = [Index(value = ["name"])],
)
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val currency: String,
    @ColumnInfo(name = "opening_balance") val openingBalance: Long,
    val icon: String?,
    val color: String?,
    val archived: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    val version: Int = 0,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING,
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["type", "sort_order"])],
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    /** True for the categories that ship with the app (user_id IS NULL on the backend). */
    @ColumnInfo(name = "is_system") val isSystem: Boolean,
    @ColumnInfo(name = "parent_id") val parentId: String?,
    val name: String,
    val type: String,
    val icon: String?,
    val color: String?,
    val archived: Boolean,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    val version: Int = 0,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING,
)

@Entity(
    tableName = "transactions",
    // The same indexes the backend uses for its dashboard and report queries.
    indices = [
        Index(value = ["occurred_at"]),
        Index(value = ["category_id", "occurred_at"]),
        Index(value = ["source_account_id", "occurred_at"]),
        Index(value = ["destination_account_id", "occurred_at"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: String,
    val amount: Long,
    val currency: String,
    @ColumnInfo(name = "source_account_id") val sourceAccountId: String?,
    @ColumnInfo(name = "destination_account_id") val destinationAccountId: String?,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    val payee: String?,
    /** For LEND and BORROW: the debt this money belongs to. */
    @ColumnInfo(name = "debt_id", defaultValue = "NULL") val debtId: String? = null,
    val note: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    val version: Int = 0,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING,
)

/**
 * A change waiting to go to the server. One row per entity: a second edit before sync replaces
 * the first, and the sync engine sends the row as it stands at push time.
 */
@Entity(
    tableName = "sync_outbox",
    indices = [Index(value = ["entity", "entity_id"], unique = true)],
)
data class OutboxEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val entity: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    val attempts: Int = 0,
) {
    companion object {
        const val ACCOUNT = "account"
        const val CATEGORY = "category"
        const val TRANSACTION = "transaction"
        const val DEBT = "debt"
        const val CATEGORY_PREF = "categoryPref"
    }
}

/** Last pull cursor per entity type (milestone M3). */
@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey val entity: String,
    val cursor: String?,
    @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long?,
)

/**
 * A spending limit for one expense category (and its sub-categories), or for all spending when
 * [categoryId] is null. Signed in, the server owns budgets and this table is its copy; as a guest
 * the phone keeps the one overall budget guests get.
 */
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    /** WEEKLY, MONTHLY or YEARLY; weeks start on Monday, as on the server. */
    val period: String,
    val amount: Long,
    val currency: String = "INR",
    @ColumnInfo(name = "alert_threshold_pct") val alertThresholdPct: Int = 80,
    val active: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/**
 * The user's own view of a category (built-in ones too): pinned to the front of the add sheet in
 * their chosen order, or hidden from it. Kept apart from [CategoryEntity] because built-in
 * categories are shared rows; on the backend this is user_category_prefs.
 */
@Entity(tableName = "category_prefs")
data class CategoryPrefEntity(
    @PrimaryKey @ColumnInfo(name = "category_id") val categoryId: String,
    val pinned: Boolean = false,
    @ColumnInfo(name = "pin_order") val pinOrder: Int = 0,
    val hidden: Boolean = false,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(defaultValue = "0") val version: Int = 0,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING,
)

/**
 * Money lent to (LENT) or borrowed from (BORROWED) a person. It has no account: the money moves
 * through LEND and BORROW transactions that carry its id (backend/docs/sync-contract.md).
 */
@Entity(tableName = "debts", indices = [Index(value = ["settled_at", "occurred_at"])])
data class DebtEntity(
    @PrimaryKey val id: String,
    val person: String,
    val direction: String,
    val amount: Long,
    val currency: String,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    /** yyyy-MM-dd. */
    @ColumnInfo(name = "due_date") val dueDate: String?,
    val note: String?,
    @ColumnInfo(name = "settled_at") val settledAt: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    val version: Int = 0,
    @ColumnInfo(name = "sync_status") val syncStatus: SyncStatus = SyncStatus.PENDING,
)
