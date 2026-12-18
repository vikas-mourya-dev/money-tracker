package com.vbm.money.tracker.core.data

import androidx.room.withTransaction
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.entity.CategoryEntity
import com.vbm.money.tracker.core.database.entity.OutboxEntity
import com.vbm.money.tracker.core.database.entity.SyncStateEntity
import com.vbm.money.tracker.core.database.entity.SyncStatus
import com.vbm.money.tracker.core.datastore.SessionStore
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.network.AccountDto
import com.vbm.money.tracker.core.network.ApiError
import com.vbm.money.tracker.core.network.CategoryDto
import com.vbm.money.tracker.core.network.CategoryPrefDto
import com.vbm.money.tracker.core.network.DebtDto
import com.vbm.money.tracker.core.network.ItemResult
import com.vbm.money.tracker.core.network.MoneyApi
import com.vbm.money.tracker.core.network.SyncBatch
import com.vbm.money.tracker.core.network.TransactionDto
import com.vbm.money.tracker.core.network.apiCall
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** How the last sync went, for the account section in More. */
data class SyncStatusInfo(
    val signedIn: Boolean,
    val lastSyncedAt: Long?,
    /** Changes on the phone the server hasn't got yet. */
    val pending: Int,
    /** Rows the server refused; they stay on the phone only. */
    val problems: Int,
    val running: Boolean,
    val lastError: String?,
)

data class SyncReport(val pushed: Int, val pulled: Int, val refused: Int)

/**
 * Two-way sync with the backend (backend/docs/sync-contract.md):
 * 1. push every change waiting in the outbox, in batches of up to 500 per kind;
 * 2. pull everything changed since the last cursor and apply it, except rows the person changed
 *    again meanwhile, which go up on the next push.
 *
 * Conflicts go to the newer edit: when the phone's copy is newer it is pushed again on top of the
 * server's version, otherwise the server's copy replaces it.
 */
@Singleton
class SyncEngine @Inject constructor(
    private val db: MoneyDatabase,
    private val api: MoneyApi,
    private val sessions: SessionStore,
    private val env: Environment,
    private val accounts: AccountRepository,
    private val prefs: UserPreferencesRepository,
    private val currency: dagger.Lazy<AccountCurrency> = dagger.Lazy { AccountCurrency.None },
) {
    private val dao = db.syncDao()
    private val outbox = db.outboxDao()
    private val debtDao = db.debtDao()
    private val prefDao = db.categoryPrefDao()
    private val lock = Mutex()
    private val running = MutableStateFlow(false)
    private val lastError = MutableStateFlow<String?>(null)

    val isRunning: StateFlow<Boolean> = running

    val status: Flow<SyncStatusInfo> = combine(
        sessions.session,
        dao.observeLastSynced(STATE_KEY),
        outbox.observePendingCount(),
        dao.observeProblemCount(),
        combine(running, lastError) { r, e -> r to e },
    ) { session, last, pending, problems, (run, error) ->
        SyncStatusInfo(session != null, last, pending, problems, run, error)
    }

    /** Pushes then pulls. Does nothing for a guest. Throws [ApiError] when the server can't be reached. */
    suspend fun sync(): SyncReport? = lock.withLock {
        if (sessions.current() == null) return null
        running.value = true
        try {
            val (pushed, refused) = push()
            val pulled = pull()
            ensureStarterSource()
            dao.saveState(SyncStateEntity(STATE_KEY, dao.state(STATE_KEY)?.cursor, env.now()))
            lastError.value = null
            SyncReport(pushed, pulled, refused)
        } catch (e: ApiError) {
            lastError.value = e.message
            throw e
        } finally {
            running.value = false
        }
    }

    private suspend fun push(): Pair<Int, Int> {
        var pushed = 0
        var refused = 0
        val retried = mutableSetOf<String>()
        repeat(MAX_ROUNDS) {
            val page = outbox.peek(BATCH * 3)
            if (page.isEmpty()) return pushed to refused
            val byKind = page.groupBy { it.entity }.mapValues { (_, v) -> v.take(BATCH) }
            val accounts = byKind[OutboxEntity.ACCOUNT].orEmpty()
            val categories = byKind[OutboxEntity.CATEGORY].orEmpty()
            val transactions = byKind[OutboxEntity.TRANSACTION].orEmpty()
            val debts = byKind[OutboxEntity.DEBT].orEmpty()
            val prefs = byKind[OutboxEntity.CATEGORY_PREF].orEmpty()

            val accountRows = dao.accounts(accounts.map { it.entityId }).associateBy { it.id }
            val categoryRows = dao.categories(categories.map { it.entityId }).associateBy { it.id }
            val transactionRows = dao.transactions(transactions.map { it.entityId }).associateBy { it.id }
            val debtRows = debtDao.byIds(debts.map { it.entityId }).associateBy { it.id }
            val prefRows = prefDao.byIds(prefs.map { it.entityId }).associateBy { it.categoryId }

            // Entries whose row is gone, or that point at a built-in category, have nothing to send.
            val sendAccounts = accounts.filter { accountRows[it.entityId] != null }
            val sendCategories = categories.filter { categoryRows[it.entityId]?.isSystem == false }
            val sendTransactions = transactions.filter { transactionRows[it.entityId] != null }
            val sendDebts = debts.filter { debtRows[it.entityId] != null }
            val sendPrefs = prefs.filter { prefRows[it.entityId] != null }
            val nothingToSend = (accounts - sendAccounts.toSet()) + (categories - sendCategories.toSet()) +
                (transactions - sendTransactions.toSet()) + (debts - sendDebts.toSet()) + (prefs - sendPrefs.toSet())
            nothingToSend.forEach { dao.deleteOutbox(it.seq) }
            if (sendAccounts.isEmpty() && sendCategories.isEmpty() && sendTransactions.isEmpty() &&
                sendDebts.isEmpty() && sendPrefs.isEmpty()
            ) return@repeat

            val result = apiCall {
                api.push(
                    SyncBatch(
                        accounts = sendAccounts.map { accountRows.getValue(it.entityId).toDto() },
                        categories = sendCategories.map { categoryRows.getValue(it.entityId).toDto() },
                        transactions = sendTransactions.map { transactionRows.getValue(it.entityId).toDto() },
                        debts = sendDebts.map { debtRows.getValue(it.entityId).toDto() },
                        categoryPrefs = sendPrefs.map { prefRows.getValue(it.entityId).toDto() },
                    ),
                )
            }
            var progress = false
            db.withTransaction {
                sendAccounts.zip(result.accounts).forEach { (entry, r) ->
                    val local = accountRows.getValue(entry.entityId)
                    val done = settle(
                        entry, r, local.updatedAt, r.server?.updatedAt, retried,
                        takeServer = { dao.upsertAccounts(listOf(r.server!!.toEntity())) },
                        setVersion = { dao.setAccountVersion(local.id, it) },
                        markGone = { dao.upsertAccounts(listOf(local.copy(deletedAt = env.now(), syncStatus = SyncStatus.SYNCED))) },
                        markProblem = { dao.markAccountProblem(local.id) },
                    )
                    progress = true
                    if (done == Settled.REFUSED) refused++ else if (done == Settled.SENT) pushed++
                }
                sendCategories.zip(result.categories).forEach { (entry, r) ->
                    val local = categoryRows.getValue(entry.entityId)
                    val done = settle(
                        entry, r, local.updatedAt, r.server?.updatedAt, retried,
                        takeServer = { dao.upsertCategories(listOf(r.server!!.toEntity(local.sortOrder))) },
                        setVersion = { dao.setCategoryVersion(local.id, it) },
                        markGone = { dao.markCategoryDeleted(local.id, env.now()) },
                        markProblem = { dao.markCategoryProblem(local.id) },
                    )
                    progress = true
                    if (done == Settled.REFUSED) refused++ else if (done == Settled.SENT) pushed++
                }
                sendTransactions.zip(result.transactions).forEach { (entry, r) ->
                    val local = transactionRows.getValue(entry.entityId)
                    val done = settle(
                        entry, r, local.updatedAt, r.server?.updatedAt, retried,
                        takeServer = { dao.upsertTransactions(listOf(r.server!!.toEntity())) },
                        setVersion = { dao.setTransactionVersion(local.id, it) },
                        markGone = { dao.upsertTransactions(listOf(local.copy(deletedAt = env.now(), syncStatus = SyncStatus.SYNCED))) },
                        markProblem = { dao.markTransactionProblem(local.id) },
                    )
                    progress = true
                    if (done == Settled.REFUSED) refused++ else if (done == Settled.SENT) pushed++
                }
                sendDebts.zip(result.debts).forEach { (entry, r) ->
                    val local = debtRows.getValue(entry.entityId)
                    val done = settle(
                        entry, r, local.updatedAt, r.server?.updatedAt, retried,
                        takeServer = { debtDao.upsert(r.server!!.toEntity()) },
                        setVersion = { debtDao.setVersion(local.id, it) },
                        markGone = { debtDao.upsert(local.copy(deletedAt = env.now(), syncStatus = SyncStatus.SYNCED)) },
                        markProblem = { debtDao.markProblem(local.id) },
                    )
                    progress = true
                    if (done == Settled.REFUSED) refused++ else if (done == Settled.SENT) pushed++
                }
                sendPrefs.zip(result.categoryPrefs).forEach { (entry, r) ->
                    val local = prefRows.getValue(entry.entityId)
                    val done = settle(
                        entry, r, local.updatedAt, r.server?.updatedAt, retried,
                        takeServer = { prefDao.upsert(r.server!!.toEntity()) },
                        setVersion = { prefDao.setVersion(local.categoryId, it) },
                        markGone = { prefDao.delete(local.categoryId) },
                        // A refused setting (say, for a category gone on the server) just stays on this phone.
                        markProblem = {},
                    )
                    progress = true
                    if (done == Settled.REFUSED) refused++ else if (done == Settled.SENT) pushed++
                }
            }
            if (!progress) return pushed to refused
        }
        return pushed to refused
    }

    private enum class Settled { SENT, RETRY, REFUSED, LATER }

    /**
     * Applies one push result. "Still same" means the row wasn't edited again while the push was
     * on its way; when it was, its newer outbox entry stays and only the version is taken.
     */
    private suspend fun settle(
        entry: OutboxEntity,
        r: ItemResult<*>,
        localUpdated: Long,
        serverUpdated: Long?,
        retried: MutableSet<String>,
        takeServer: suspend () -> Unit,
        setVersion: suspend (Int) -> Unit,
        markGone: suspend () -> Unit,
        markProblem: suspend () -> Unit,
    ): Settled {
        val stillSame = dao.outboxSeq(entry.entity, entry.entityId) == entry.seq
        val serverVersion = (r.server as? AccountDto)?.version ?: (r.server as? CategoryDto)?.version
            ?: (r.server as? TransactionDto)?.version ?: (r.server as? DebtDto)?.version
            ?: (r.server as? CategoryPrefDto)?.version
        return when (r.status) {
            ItemResult.ACCEPTED -> {
                if (stillSame && r.server != null) {
                    takeServer()
                    dao.deleteOutbox(entry.seq)
                } else if (serverVersion != null) {
                    setVersion(serverVersion)
                } else if (stillSame) {
                    dao.deleteOutbox(entry.seq)
                }
                Settled.SENT
            }
            ItemResult.CONFLICT -> when {
                r.server == null -> {
                    markGone()
                    dao.deleteOutboxFor(entry.entity, entry.entityId)
                    Settled.SENT
                }
                // The phone's edit is newer: push it again on top of the server's version, once.
                serverUpdated != null && localUpdated >= serverUpdated && retried.add(entry.entity + entry.entityId) -> {
                    setVersion(serverVersion!!)
                    dao.bumpAttempts(entry.seq)
                    Settled.RETRY
                }
                stillSame -> {
                    takeServer()
                    dao.deleteOutbox(entry.seq)
                    Settled.SENT
                }
                else -> {
                    setVersion(serverVersion!!)
                    Settled.LATER
                }
            }
            else -> {
                if (stillSame) {
                    if (r.server != null) takeServer() else markProblem()
                    dao.deleteOutbox(entry.seq)
                }
                Settled.REFUSED
            }
        }
    }

    /** A brand-new account has no sources; give it the same "Cash" a guest starts with. */
    private suspend fun ensureStarterSource() {
        if (dao.countAccounts() > 0) return
        val cash = accounts.create(STARTER_SOURCE, AccountType.CASH, openingBalance = 0)
        prefs.setDefaultSource(cash)
        prefs.setDefaultDestination(cash)
    }

    private suspend fun pull(): Int {
        var cursor = dao.state(STATE_KEY)?.cursor
        var applied = 0
        val currencies = mutableSetOf<String>()
        do {
            val page = apiCall { api.pull(cursor, PULL_LIMIT) }
            page.accounts.mapTo(currencies) { it.currency }
            page.transactions.mapTo(currencies) { it.currency }
            page.debts.mapTo(currencies) { it.currency }
            db.withTransaction {
                // Debts before transactions, which point at them.
                applied += applyAccounts(page.accounts) + applyCategories(page.categories) + applyDebts(page.debts) +
                    applyTransactions(page.transactions) + applyPrefs(page.categoryPrefs)
                page.deletedCategoryIds.forEach { id ->
                    if (dao.outboxSeq(OutboxEntity.CATEGORY, id) == null) dao.markCategoryDeleted(id, env.now())
                    if (dao.outboxSeq(OutboxEntity.CATEGORY_PREF, id) == null) prefDao.delete(id)
                }
                cursor = page.cursor ?: cursor
                dao.saveState(SyncStateEntity(STATE_KEY, cursor, dao.state(STATE_KEY)?.lastSyncedAt))
            }
        } while (page.hasMore)
        // The account's currency was changed on another phone: follow it, so totals and new entries match.
        if (currencies.any { it != prefs.currency.first() }) currency.get().adoptAccountCurrency()
        return applied
    }

    private suspend fun applyAccounts(rows: List<AccountDto>): Int {
        val fresh = rows.filter { dao.outboxSeq(OutboxEntity.ACCOUNT, it.id) == null }
        dao.upsertAccounts(fresh.map { it.toEntity() })
        return fresh.size
    }

    private suspend fun applyCategories(rows: List<CategoryDto>): Int {
        val fresh = rows.filter { dao.outboxSeq(OutboxEntity.CATEGORY, it.id) == null }
        if (fresh.isEmpty()) return 0
        val existing: Map<String, CategoryEntity> = dao.categories(fresh.map { it.id }).associateBy { it.id }
        var next = listOf("EXPENSE", "INCOME", "TRANSFER", "DEBT").maxOf { db.categoryDao().maxSortOrder(it) }
        dao.upsertCategories(fresh.map { dto -> dto.toEntity(existing[dto.id]?.sortOrder ?: ++next) })
        return fresh.size
    }

    private suspend fun applyDebts(rows: List<DebtDto>): Int {
        val fresh = rows.filter { dao.outboxSeq(OutboxEntity.DEBT, it.id) == null }
        debtDao.upsertAll(fresh.map { it.toEntity() })
        return fresh.size
    }

    private suspend fun applyPrefs(rows: List<CategoryPrefDto>): Int {
        val fresh = rows.filter { dao.outboxSeq(OutboxEntity.CATEGORY_PREF, it.categoryId) == null }
        prefDao.upsertAll(fresh.map { it.toEntity() })
        return fresh.size
    }

    private suspend fun applyTransactions(rows: List<TransactionDto>): Int {
        val fresh = rows.filter { dao.outboxSeq(OutboxEntity.TRANSACTION, it.id) == null }
        dao.upsertTransactions(fresh.map { it.toEntity() })
        return fresh.size
    }

    companion object {
        internal const val STATE_KEY = "all"
        const val STARTER_SOURCE = "Cash"
        internal const val BATCH = 500
        internal const val PULL_LIMIT = 500
        private const val MAX_ROUNDS = 50
    }
}
