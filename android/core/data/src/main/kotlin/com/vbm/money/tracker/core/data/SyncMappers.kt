package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.database.entity.AccountEntity
import com.vbm.money.tracker.core.database.entity.CategoryEntity
import com.vbm.money.tracker.core.database.entity.CategoryPrefEntity
import com.vbm.money.tracker.core.database.entity.DebtEntity
import com.vbm.money.tracker.core.database.entity.SyncStatus
import com.vbm.money.tracker.core.database.entity.TransactionEntity
import com.vbm.money.tracker.core.network.AccountDto
import com.vbm.money.tracker.core.network.CategoryDto
import com.vbm.money.tracker.core.network.CategoryPrefDto
import com.vbm.money.tracker.core.network.DebtDto
import com.vbm.money.tracker.core.network.TransactionDto

internal fun AccountEntity.toDto() = AccountDto(
    id = id, version = version, name = name, type = type, currency = currency, openingBalance = openingBalance,
    icon = icon, color = color, archived = archived, createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
)

internal fun CategoryEntity.toDto() = CategoryDto(
    id = id, version = version, name = name, type = type, parentId = parentId, icon = icon, color = color,
    archived = archived, createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
)

internal fun TransactionEntity.toDto() = TransactionDto(
    id = id, version = version, type = type, amount = amount, currency = currency,
    sourceAccountId = sourceAccountId, destinationAccountId = destinationAccountId, categoryId = categoryId,
    occurredAt = occurredAt, payee = payee, note = note, debtId = debtId, createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
)

internal fun AccountDto.toEntity(status: SyncStatus = SyncStatus.SYNCED) = AccountEntity(
    id = id, name = name, type = type, currency = currency, openingBalance = openingBalance, icon = icon,
    color = color, archived = archived, createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
    version = version, syncStatus = status,
)

/** Keeps the phone's own ordering of categories, which the server doesn't store. */
internal fun CategoryDto.toEntity(sortOrder: Int, status: SyncStatus = SyncStatus.SYNCED) = CategoryEntity(
    id = id, isSystem = false, parentId = parentId, name = name, type = type, icon = icon, color = color,
    archived = archived, sortOrder = sortOrder, createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
    version = version, syncStatus = status,
)

internal fun TransactionDto.toEntity(status: SyncStatus = SyncStatus.SYNCED) = TransactionEntity(
    id = id, type = type, amount = amount, currency = currency, sourceAccountId = sourceAccountId,
    destinationAccountId = destinationAccountId, categoryId = categoryId, occurredAt = occurredAt, payee = payee,
    note = note, debtId = debtId, createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt, version = version, syncStatus = status,
)

internal fun DebtEntity.toDto() = DebtDto(
    id = id, version = version, person = person, direction = direction, amount = amount, currency = currency,
    categoryId = categoryId, occurredAt = occurredAt, dueDate = dueDate, note = note, settledAt = settledAt,
    createdAt = createdAt, updatedAt = updatedAt, deletedAt = deletedAt,
)

internal fun DebtDto.toEntity(status: SyncStatus = SyncStatus.SYNCED) = DebtEntity(
    id = id, person = person, direction = direction, amount = amount, currency = currency, categoryId = categoryId,
    occurredAt = occurredAt, dueDate = dueDate, note = note, settledAt = settledAt, createdAt = createdAt,
    updatedAt = updatedAt, deletedAt = deletedAt, version = version, syncStatus = status,
)

internal fun CategoryPrefEntity.toDto() = CategoryPrefDto(
    categoryId = categoryId, version = version, pinned = pinned, pinOrder = pinOrder, hidden = hidden, updatedAt = updatedAt,
)

internal fun CategoryPrefDto.toEntity() = CategoryPrefEntity(
    categoryId = categoryId, pinned = pinned, pinOrder = pinOrder, hidden = hidden, updatedAt = updatedAt,
    version = version, syncStatus = SyncStatus.SYNCED,
)
