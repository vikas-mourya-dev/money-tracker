package com.vbm.money.tracker.core.data

import androidx.room.withTransaction
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.entity.AccountEntity
import com.vbm.money.tracker.core.database.entity.OutboxEntity
import com.vbm.money.tracker.core.database.entity.SyncStatus
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.GuestLimitReachedException
import com.vbm.money.tracker.core.model.GuestLimits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Money sources (backend: accounts). Every write also queues the row for sync. */
@Singleton
class AccountRepository @Inject constructor(
    private val db: MoneyDatabase,
    private val env: Environment,
    private val accountMode: AccountMode,
) {
    private val dao = db.accountDao()

    fun observeAccounts(includeArchived: Boolean = false): Flow<List<Account>> =
        dao.observeWithBalance(includeArchived).map { rows -> rows.map { it.toModel() } }

    /** Sum of every active source. Loans count as negative once their balance goes below zero. */
    fun observeTotalBalance(): Flow<Long> = observeAccounts().map { list -> list.sumOf { it.currentBalance } }

    suspend fun create(
        name: String,
        type: AccountType,
        openingBalance: Long,
        currency: String = com.vbm.money.tracker.core.model.Currencies.current,
        icon: String? = null,
        color: String? = null,
    ): UUID {
        val cleanName = name.trim()
        val id = env.newId()
        db.withTransaction {
            if (accountMode.isGuest() && dao.countLive() >= GuestLimits.MAX_SOURCES) {
                throw GuestLimitReachedException(GuestLimitReachedException.Limit.SOURCES)
            }
            checkName(cleanName, id.toString())
            val now = env.now()
            dao.upsert(
                AccountEntity(
                    id = id.toString(),
                    name = cleanName,
                    type = type.name,
                    currency = currency,
                    openingBalance = openingBalance,
                    icon = icon,
                    color = color,
                    archived = false,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            queue(id.toString())
        }
        return id
    }

    suspend fun update(id: UUID, name: String, type: AccountType, openingBalance: Long) {
        db.withTransaction {
            val current = dao.getById(id.toString()) ?: return@withTransaction
            val cleanName = name.trim()
            checkName(cleanName, current.id)
            dao.upsert(
                current.copy(
                    name = cleanName,
                    type = type.name,
                    openingBalance = openingBalance,
                    updatedAt = env.now(),
                    syncStatus = SyncStatus.PENDING,
                ),
            )
            queue(current.id)
        }
    }

    suspend fun setArchived(id: UUID, archived: Boolean) {
        db.withTransaction {
            val current = dao.getById(id.toString()) ?: return@withTransaction
            dao.upsert(current.copy(archived = archived, updatedAt = env.now(), syncStatus = SyncStatus.PENDING))
            queue(current.id)
        }
    }

    private suspend fun checkName(name: String, exceptId: String) {
        if (name.isBlank()) throw ValidationException(ValidationException.Reason.NAME_BLANK)
        if (dao.countWithName(name, exceptId) > 0) throw ValidationException(ValidationException.Reason.NAME_TAKEN)
    }

    private suspend fun queue(id: String) = db.outboxDao().enqueue(
        OutboxEntity(entity = OutboxEntity.ACCOUNT, entityId = id, createdAt = env.now()),
    )
}
