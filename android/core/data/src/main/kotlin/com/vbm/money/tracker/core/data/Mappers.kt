package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.database.dao.AccountWithBalance
import com.vbm.money.tracker.core.database.dao.TransactionRow
import com.vbm.money.tracker.core.database.entity.CategoryEntity
import com.vbm.money.tracker.core.database.entity.TransactionEntity
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.Transaction
import com.vbm.money.tracker.core.model.TransactionListItem
import com.vbm.money.tracker.core.model.TransactionType
import java.time.Instant
import java.util.UUID

internal fun String.toUuid(): UUID = UUID.fromString(this)

internal fun AccountWithBalance.toModel() = Account(
    id = account.id.toUuid(),
    name = account.name,
    type = AccountType.valueOf(account.type),
    currency = account.currency,
    openingBalance = account.openingBalance,
    currentBalance = currentBalance,
    icon = account.icon,
    color = account.color,
    archived = account.archived,
)

internal fun CategoryEntity.toModel() = Category(
    id = id.toUuid(),
    name = name,
    type = CategoryType.valueOf(type),
    icon = icon,
    color = color,
    isSystem = isSystem,
    parentId = parentId?.toUuid(),
    archived = archived,
)

internal fun TransactionEntity.toModel() = Transaction(
    id = id.toUuid(),
    type = TransactionType.valueOf(type),
    amount = amount,
    currency = currency,
    sourceAccountId = sourceAccountId?.toUuid(),
    destinationAccountId = destinationAccountId?.toUuid(),
    categoryId = categoryId?.toUuid(),
    occurredAt = Instant.ofEpochMilli(occurredAt),
    payee = payee,
    note = note,
    debtId = debtId?.toUuid(),
)

internal fun TransactionRow.toModel() = TransactionListItem(
    transaction = transaction.toModel(),
    categoryName = categoryName,
    categoryIcon = categoryIcon,
    categoryColor = categoryColor,
    sourceName = sourceName,
    destinationName = destinationName,
)
