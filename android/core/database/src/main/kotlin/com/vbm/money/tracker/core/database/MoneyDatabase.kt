package com.vbm.money.tracker.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import com.vbm.money.tracker.core.database.dao.AccountDao
import com.vbm.money.tracker.core.database.dao.BudgetDao
import com.vbm.money.tracker.core.database.dao.CategoryDao
import com.vbm.money.tracker.core.database.dao.CategoryPrefDao
import com.vbm.money.tracker.core.database.dao.DebtDao
import com.vbm.money.tracker.core.database.dao.OutboxDao
import com.vbm.money.tracker.core.database.dao.ReportDao
import com.vbm.money.tracker.core.database.dao.SyncDao
import com.vbm.money.tracker.core.database.dao.TransactionDao
import com.vbm.money.tracker.core.database.entity.AccountEntity
import com.vbm.money.tracker.core.database.entity.BudgetEntity
import com.vbm.money.tracker.core.database.entity.CategoryEntity
import com.vbm.money.tracker.core.database.entity.CategoryPrefEntity
import com.vbm.money.tracker.core.database.entity.DebtEntity
import com.vbm.money.tracker.core.database.entity.OutboxEntity
import com.vbm.money.tracker.core.database.entity.SyncStateEntity
import com.vbm.money.tracker.core.database.entity.TransactionEntity

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        OutboxEntity::class,
        SyncStateEntity::class,
        BudgetEntity::class,
        CategoryPrefEntity::class,
        DebtEntity::class,
    ],
    version = 4,
    exportSchema = true,
    // 2: budgets table (M4). 3: category_prefs (pins and hidden categories).
    // 4: debts, transactions.debt_id, category_prefs.version (lending and borrowing, synced pins).
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class MoneyDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun outboxDao(): OutboxDao
    abstract fun reportDao(): ReportDao
    abstract fun syncDao(): SyncDao
    abstract fun budgetDao(): BudgetDao
    abstract fun categoryPrefDao(): CategoryPrefDao
    abstract fun debtDao(): DebtDao

    companion object {
        /** The guest database. Signed-in users get one file each in milestone M3 (user_<id>.db). */
        const val GUEST_FILE = "guest.db"
    }
}
