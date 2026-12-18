package com.vbm.money.tracker.core.data

import androidx.room.withTransaction
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.network.ItemResult
import com.vbm.money.tracker.core.network.MoneyApi
import com.vbm.money.tracker.core.network.SyncBatch
import com.vbm.money.tracker.core.network.apiCall
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class ImportReport(
    val moved: Int,
    /** Already on the server from an earlier, interrupted try. */
    val alreadyThere: Int,
    /** Sources or categories renamed with " (phone)" because the account had one by that name. */
    val renamed: List<String>,
    /** Rows the server refused; they stay on this phone only. */
    val refused: Int,
)

/**
 * Moves a guest's data into the account they just signed in to (POST /api/v1/import/guest), then
 * downloads the whole account. Safe to run again after a failure: the server answers EXISTING for
 * rows it already has.
 */
@Singleton
class GuestImporter @Inject constructor(
    private val db: MoneyDatabase,
    private val api: MoneyApi,
    private val sync: SyncEngine,
    private val local: LocalDataRepository,
    private val prefs: UserPreferencesRepository,
    private val budgets: BudgetRepository,
    private val currency: AccountCurrency,
) {
    private val dao = db.syncDao()

    suspend fun moveToAccount(): ImportReport {
        var moved = 0
        var existing = 0
        var refused = 0
        val renamed = mutableListOf<String>()
        fun count(status: String) {
            when (status) {
                ItemResult.IMPORTED -> moved++
                ItemResult.EXISTING -> existing++
                ItemResult.REJECTED -> refused++
            }
        }

        // Agree on one currency first: the guest's if they picked one, otherwise the account's.
        if (prefs.currencyChosen.first()) currency.pushPhoneCurrency(prefs.currency.first()) else currency.adoptAccountCurrency()

        // Sources and categories first, as the server needs them before the transactions.
        val accounts = dao.liveAccounts()
        val categories = dao.liveCustomCategories()
        accounts.chunked(ACCOUNTS_PER_CALL).zipLongest(categories.chunked(CATEGORIES_PER_CALL)).forEach { (a, c) ->
            val result = apiCall {
                api.importGuest(SyncBatch(accounts = a.orEmpty().map { it.toDto() }, categories = c.orEmpty().map { it.toDto() }))
            }
            db.withTransaction {
                result.accounts.forEach { r ->
                    count(r.status)
                    if (r.code == "renamed") r.server?.let { renamed += it.name }
                    r.server?.takeIf { r.status != ItemResult.REJECTED }?.let { dao.upsertAccounts(listOf(it.toEntity())) }
                    if (r.status == ItemResult.REJECTED) dao.markAccountProblem(r.id)
                }
                val sortOrders = c.orEmpty().associate { it.id to it.sortOrder }
                result.categories.forEach { r ->
                    count(r.status)
                    if (r.code == "renamed") r.server?.let { renamed += it.name }
                    r.server?.takeIf { r.status != ItemResult.REJECTED }?.let {
                        dao.upsertCategories(listOf(it.toEntity(sortOrders[it.id] ?: 0)))
                    }
                    if (r.status == ItemResult.REJECTED) dao.markCategoryProblem(r.id)
                }
            }
        }

        // Debts next: lending transactions point at them.
        db.debtDao().live().chunked(DEBTS_PER_CALL).forEach { chunk ->
            val result = apiCall { api.importGuest(SyncBatch(debts = chunk.map { it.toDto() })) }
            db.withTransaction {
                result.debts.forEach { r ->
                    count(r.status)
                    r.server?.takeIf { r.status != ItemResult.REJECTED }?.let { db.debtDao().upsert(it.toEntity()) }
                    if (r.status == ItemResult.REJECTED) db.debtDao().markProblem(r.id)
                }
            }
        }

        var offset = 0
        while (true) {
            val page = dao.liveTransactions(TRANSACTIONS_PER_CALL, offset)
            if (page.isEmpty()) break
            val result = apiCall { api.importGuest(SyncBatch(transactions = page.map { it.toDto() })) }
            db.withTransaction {
                result.transactions.forEach { r ->
                    count(r.status)
                    r.server?.takeIf { r.status != ItemResult.REJECTED }?.let { dao.upsertTransactions(listOf(it.toEntity())) }
                    if (r.status == ItemResult.REJECTED) dao.markTransactionProblem(r.id)
                }
            }
            offset += page.size
        }

        // Pinned and hidden categories last, once the categories they point at are there.
        db.categoryPrefDao().all().chunked(PREFS_PER_CALL).forEach { chunk ->
            val result = apiCall { api.importGuest(SyncBatch(categoryPrefs = chunk.map { it.toDto() })) }
            db.withTransaction {
                result.categoryPrefs.forEach { r ->
                    r.server?.takeIf { r.status != ItemResult.REJECTED }?.let { db.categoryPrefDao().upsert(it.toEntity()) }
                }
            }
        }

        // Everything live has been sent; the outbox only held the guest's history of edits.
        dao.clearOutbox()
        local.resetSyncState()
        // Budgets aren't part of the import call; the guest's one budget goes up on its own.
        budgets.uploadGuestBudgets()
        prefs.setGuestDataChoicePending(false)
        sync.sync()
        return ImportReport(moved, existing, renamed, refused)
    }

    /** Throws the guest data away and downloads the account as it is on the server. */
    suspend fun startFresh() {
        local.wipe()
        currency.adoptAccountCurrency()
        prefs.setGuestDataChoicePending(false)
        sync.sync()
    }

    private companion object {
        const val ACCOUNTS_PER_CALL = 1000
        const val CATEGORIES_PER_CALL = 1000
        const val TRANSACTIONS_PER_CALL = 5000
        const val DEBTS_PER_CALL = 1000
        const val PREFS_PER_CALL = 1000
    }
}

private fun <A, B> List<A>.zipLongest(other: List<B>): List<Pair<A?, B?>> =
    (0 until maxOf(size, other.size)).map { getOrNull(it) to other.getOrNull(it) }
