package com.vbm.money.tracker.core.data

import androidx.room.withTransaction
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.SystemCategories
import com.vbm.money.tracker.core.database.entity.CategoryEntity
import com.vbm.money.tracker.core.database.entity.CategoryPrefEntity
import com.vbm.money.tracker.core.database.entity.OutboxEntity
import com.vbm.money.tracker.core.database.entity.SyncStatus
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.GuestLimitReachedException
import com.vbm.money.tracker.core.model.GuestLimits
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** System categories plus the user's own. Only the user's own can be changed. */
@Singleton
class CategoryRepository @Inject constructor(
    private val db: MoneyDatabase,
    private val env: Environment,
    private val accountMode: AccountMode,
) {
    private val dao = db.categoryDao()
    private val prefs = db.categoryPrefDao()

    /** Categories of [type] with the user's pins and hidden flags, in their usual order. */
    fun observe(type: CategoryType, includeArchived: Boolean = false): Flow<List<Category>> =
        combine(dao.observe(type.name, includeArchived), prefs.observeAll()) { rows, p ->
            val byId = p.associateBy { it.categoryId }
            rows.map { row ->
                val pref = byId[row.id]
                row.toModel().copy(pinned = pref?.pinned == true, pinOrder = pref?.pinOrder ?: 0, hidden = pref?.hidden == true)
            }
        }

    /** Pins [id] at the end of the pinned list, or takes the pin off. A pinned category is never hidden. */
    suspend fun setPinned(id: UUID, pinned: Boolean) = db.withTransaction {
        val current = prefOf(id)
        val order = if (pinned && !current.pinned) prefs.maxPinOrder() + 1 else current.pinOrder
        prefs.upsert(current.copy(pinned = pinned, pinOrder = if (pinned) order else 0, hidden = if (pinned) false else current.hidden, updatedAt = env.now(), syncStatus = SyncStatus.PENDING))
        queuePref(id)
    }

    /** Hides [id] from the add sheet, or shows it again. Hiding takes off its pin. */
    suspend fun setHidden(id: UUID, hidden: Boolean) = db.withTransaction {
        val current = prefOf(id)
        prefs.upsert(current.copy(hidden = hidden, pinned = if (hidden) false else current.pinned, updatedAt = env.now(), syncStatus = SyncStatus.PENDING))
        queuePref(id)
    }

    /** Saves the pinned categories in the order given (first = 1). */
    suspend fun reorderPins(ordered: List<UUID>) = db.withTransaction {
        val now = env.now()
        ordered.forEachIndexed { i, id ->
            prefs.upsert(prefOf(id).copy(pinned = true, hidden = false, pinOrder = i + 1, updatedAt = now, syncStatus = SyncStatus.PENDING))
            queuePref(id)
        }
    }

    private suspend fun prefOf(id: UUID) = prefs.get(id.toString()) ?: CategoryPrefEntity(categoryId = id.toString(), updatedAt = env.now())

    suspend fun get(id: UUID): Category? = dao.getById(id.toString())?.toModel()


    suspend fun create(name: String, type: CategoryType, icon: String?, color: String?, parentId: UUID? = null): UUID {
        val id = env.newId()
        db.withTransaction {
            if (accountMode.isGuest() && dao.countCustom() >= GuestLimits.MAX_CUSTOM_CATEGORIES) {
                throw GuestLimitReachedException(GuestLimitReachedException.Limit.CUSTOM_CATEGORIES)
            }
            val cleanName = name.trim()
            checkName(type, cleanName, id.toString())
            val now = env.now()
            dao.upsert(
                CategoryEntity(
                    id = id.toString(),
                    isSystem = false,
                    parentId = parentId?.toString(),
                    name = cleanName,
                    type = type.name,
                    icon = icon,
                    color = color,
                    archived = false,
                    sortOrder = dao.maxSortOrder(type.name) + 1,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            queue(id.toString())
        }
        return id
    }

    suspend fun update(id: UUID, name: String, icon: String?, color: String?) {
        db.withTransaction {
            val current = editable(id) ?: return@withTransaction
            val cleanName = name.trim()
            checkName(enumValueOf<CategoryType>(current.type), cleanName, current.id)
            dao.upsert(
                current.copy(name = cleanName, icon = icon, color = color, updatedAt = env.now(), syncStatus = SyncStatus.PENDING),
            )
            queue(current.id)
        }
    }

    suspend fun setArchived(id: UUID, archived: Boolean) {
        db.withTransaction {
            val current = editable(id) ?: return@withTransaction
            dao.upsert(current.copy(archived = archived, updatedAt = env.now(), syncStatus = SyncStatus.PENDING))
            queue(current.id)
        }
    }

    private suspend fun editable(id: UUID): CategoryEntity? {
        val current = dao.getById(id.toString()) ?: return null
        if (current.isSystem) throw ValidationException(ValidationException.Reason.SYSTEM_CATEGORY_READ_ONLY)
        return current
    }

    private suspend fun checkName(type: CategoryType, name: String, exceptId: String) {
        if (name.isBlank()) throw ValidationException(ValidationException.Reason.NAME_BLANK)
        if (dao.countWithName(type.name, name, exceptId) > 0) throw ValidationException(ValidationException.Reason.NAME_TAKEN)
    }

    private suspend fun queuePref(id: UUID) = db.outboxDao().enqueue(
        OutboxEntity(entity = OutboxEntity.CATEGORY_PREF, entityId = id.toString(), createdAt = env.now()),
    )

    private suspend fun queue(id: String) = db.outboxDao().enqueue(
        OutboxEntity(entity = OutboxEntity.CATEGORY, entityId = id, createdAt = env.now()),
    )

    companion object {
        /**
         * "Other expense" or "Other income": where an entry goes when no category was picked. Found by
         * its fixed system id, so it works even if renamed or hidden. Null for other types.
         */
        fun fallbackId(type: CategoryType): UUID? = when (type) {
            CategoryType.EXPENSE -> UUID.fromString(SystemCategories.idFor("EXPENSE", "Other expense"))
            CategoryType.INCOME -> UUID.fromString(SystemCategories.idFor("INCOME", "Other income"))
            else -> null
        }
    }
}
