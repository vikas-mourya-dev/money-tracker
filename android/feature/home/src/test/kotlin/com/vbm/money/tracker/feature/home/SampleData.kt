package com.vbm.money.tracker.feature.home

import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.Transaction
import com.vbm.money.tracker.core.model.TransactionListItem
import com.vbm.money.tracker.core.model.TransactionType
import java.time.Instant
import java.util.UUID

internal fun id(n: Int): UUID = UUID(0L, n.toLong())

internal fun item(
    n: Int,
    type: TransactionType,
    amount: Long,
    at: String,
    category: String? = null,
    icon: String? = null,
    color: String? = null,
    note: String? = null,
    source: String? = "Cash",
    destination: String? = null,
) = TransactionListItem(
    transaction = Transaction(
        id = id(n), type = type, amount = amount, currency = "INR",
        sourceAccountId = if (type == TransactionType.INCOME) null else id(100),
        destinationAccountId = if (type == TransactionType.EXPENSE) null else id(101),
        categoryId = null, occurredAt = Instant.parse(at), payee = null, note = note,
    ),
    categoryName = category, categoryIcon = icon, categoryColor = color,
    sourceName = if (type == TransactionType.INCOME) null else source,
    destinationName = destination,
)

internal val sampleItems = listOf(
    item(1, TransactionType.EXPENSE, 18_000, "2026-12-15T06:30:00Z", "Food and dining", "utensils", "#E53935", "Lunch with team"),
    item(2, TransactionType.EXPENSE, 4_500, "2026-12-15T03:00:00Z", "Transport", "bus", "#3949AB", "Auto"),
    item(3, TransactionType.TRANSFER, 200_000, "2026-12-14T10:00:00Z", source = "HDFC", destination = "Cash"),
    item(4, TransactionType.INCOME, 8_500_000, "2026-12-01T05:00:00Z", "Salary", "briefcase", "#2E7D32", destination = "HDFC"),
)

internal val sampleQuickAdd = listOf(
    Category(id(10), "Food and dining", CategoryType.EXPENSE, "utensils", "#E53935", true, null, false),
    Category(id(11), "Groceries", CategoryType.EXPENSE, "shopping-cart", "#D81B60", true, null, false),
    Category(id(12), "Transport", CategoryType.EXPENSE, "bus", "#3949AB", true, null, false),
    Category(id(13), "Shopping", CategoryType.EXPENSE, "shopping-bag", "#039BE5", true, null, false),
)
