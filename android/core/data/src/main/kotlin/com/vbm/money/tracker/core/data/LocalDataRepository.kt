package com.vbm.money.tracker.core.data

import androidx.room.withTransaction
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import javax.inject.Inject
import javax.inject.Singleton

/** What a guest has on the phone, shown before moving it to an account. */
data class GuestDataSummary(val sources: Int, val customCategories: Int, val transactions: Int) {
    val isEmpty: Boolean get() = transactions == 0 && customCategories == 0 && sources <= 1
}

/** Whole-database chores: counting guest data and clearing the phone's copy. */
@Singleton
class LocalDataRepository @Inject constructor(
    private val db: MoneyDatabase,
    private val prefs: UserPreferencesRepository,
) {
    private val dao = db.syncDao()

    suspend fun guestSummary() = GuestDataSummary(dao.countAccounts(), dao.countCustomCategories(), dao.countTransactions())

    /**
     * True when there is something worth moving. A lone source with no transactions is what
     * "Start as guest" creates, so on its own it doesn't count.
     */
    suspend fun hasGuestData(): Boolean = !guestSummary().isEmpty

    /** Removes the person's money data; the built-in categories stay. */
    suspend fun wipe() {
        db.withTransaction {
            dao.wipeTransactions()
            dao.wipeAccounts()
            dao.wipeCustomCategories()
            db.budgetDao().wipe()
            db.categoryPrefDao().wipe()
            db.debtDao().wipe()
            dao.clearOutbox()
            dao.clearState()
        }
        prefs.setDefaultSource(null)
        prefs.setDefaultDestination(null)
    }

    /** Forgets the pull cursor so the next sync downloads everything. */
    suspend fun resetSyncState() = dao.clearState()
}
