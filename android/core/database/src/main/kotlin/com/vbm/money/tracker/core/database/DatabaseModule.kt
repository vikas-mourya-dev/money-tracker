package com.vbm.money.tracker.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.vbm.money.tracker.core.database.dao.AccountDao
import com.vbm.money.tracker.core.database.dao.CategoryDao
import com.vbm.money.tracker.core.database.dao.OutboxDao
import com.vbm.money.tracker.core.database.dao.ReportDao
import com.vbm.money.tracker.core.database.dao.SyncDao
import com.vbm.money.tracker.core.database.dao.TransactionDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MoneyDatabase =
        Room.databaseBuilder(context, MoneyDatabase::class.java, MoneyDatabase.GUEST_FILE)
            .addCallback(SeedCallback)
            .build()

    @Provides fun accountDao(db: MoneyDatabase): AccountDao = db.accountDao()
    @Provides fun categoryDao(db: MoneyDatabase): CategoryDao = db.categoryDao()
    @Provides fun debtDao(db: MoneyDatabase): com.vbm.money.tracker.core.database.dao.DebtDao = db.debtDao()
    @Provides fun transactionDao(db: MoneyDatabase): TransactionDao = db.transactionDao()
    @Provides fun outboxDao(db: MoneyDatabase): OutboxDao = db.outboxDao()
    @Provides fun reportDao(db: MoneyDatabase): ReportDao = db.reportDao()
    @Provides fun syncDao(db: MoneyDatabase): SyncDao = db.syncDao()

    @Provides fun budgetDao(db: MoneyDatabase): com.vbm.money.tracker.core.database.dao.BudgetDao = db.budgetDao()
}

/** Seeds the system categories in the same transaction that creates the database. */
object SeedCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        seed(db, System.currentTimeMillis())
    }

    /** Adds built-in categories that came with an update (such as the transfer ones). Existing rows are left alone. */
    override fun onOpen(db: SupportSQLiteDatabase) {
        seed(db, System.currentTimeMillis())
    }

    fun seed(db: SupportSQLiteDatabase, now: Long) {
        SystemCategories.all(now).forEach { c ->
            db.execSQL(
                """
                INSERT OR IGNORE INTO categories
                    (id, is_system, parent_id, name, type, icon, color, archived, sort_order,
                     created_at, updated_at, deleted_at, version, sync_status)
                VALUES (?, 1, NULL, ?, ?, ?, ?, 0, ?, ?, ?, NULL, 0, 'SYNCED')
                """.trimIndent(),
                arrayOf<Any?>(c.id, c.name, c.type, c.icon, c.color, c.sortOrder, now, now),
            )
        }
    }
}
