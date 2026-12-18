package com.vbm.money.tracker.core.model

import java.time.Instant
import java.util.UUID

/** The kinds of money source the backend knows (accounts.type). */
enum class AccountType { CASH, BANK, CARD, WALLET, LOAN, INVESTMENT }

/** INCOME arrives in a destination, EXPENSE leaves a source, TRANSFER moves between two sources. */
enum class TransactionType { INCOME, EXPENSE, TRANSFER }

enum class CategoryType { INCOME, EXPENSE }

/** Shown to the user as a "source". Amounts are in minor units (paise for INR). */
data class Account(
    val id: UUID,
    val name: String,
    val type: AccountType,
    val currency: String,
    val openingBalance: Long,
    val currentBalance: Long,
    val icon: String?,
    val color: String?,
    val archived: Boolean,
)

data class Category(
    val id: UUID,
    val name: String,
    val type: CategoryType,
    val icon: String?,
    val color: String?,
    /** System categories come with the app (and the backend); the user can't rename or delete them. */
    val isSystem: Boolean,
    val parentId: UUID?,
    val archived: Boolean,
    /** Pinned categories come first in the add sheet, in [pinOrder]. */
    val pinned: Boolean = false,
    val pinOrder: Int = 0,
    /** Hidden from the add sheet until "Show all"; still counted in reports. */
    val hidden: Boolean = false,
)

/** The add sheet's order: pinned first in the user's order, then the rest in their usual order. */
fun List<Category>.pinnedFirst(): List<Category> {
    val (pinned, rest) = partition { it.pinned }
    return pinned.sortedBy { it.pinOrder } + rest
}

data class Transaction(
    val id: UUID,
    val type: TransactionType,
    val amount: Long,
    val currency: String,
    val sourceAccountId: UUID?,
    val destinationAccountId: UUID?,
    val categoryId: UUID?,
    val occurredAt: Instant,
    val payee: String?,
    val note: String?,
)

/** A transaction joined with the names the list shows, so rows need no extra lookups. */
data class TransactionListItem(
    val transaction: Transaction,
    val categoryName: String?,
    val categoryIcon: String?,
    val categoryColor: String?,
    val sourceName: String?,
    val destinationName: String?,
)

/** Defaults used to pre-fill the add sheet (backend: user_preferences). */
data class MoneyDefaults(
    val defaultSourceId: UUID? = null,
    val defaultDestinationId: UUID? = null,
)

/** Totals for a period, in minor units. */
data class PeriodTotals(val income: Long, val expense: Long)
