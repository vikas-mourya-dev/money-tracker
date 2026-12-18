package com.vbm.money.tracker.core.database

import com.vbm.money.tracker.core.database.entity.CategoryEntity
import com.vbm.money.tracker.core.database.entity.SyncStatus
import java.util.UUID

/**
 * The categories every user starts with: the same list, icons and colours as the backend's
 * V3__seed_default_categories.sql. IDs are derived from type and name, so they are the same on
 * every phone; sync matches them to the server's system categories by type and name.
 */
object SystemCategories {
    private val income = listOf(
        Triple("Salary", "briefcase", "#2E7D32"),
        Triple("Business", "store", "#388E3C"),
        Triple("Interest", "percent", "#43A047"),
        Triple("Gifts received", "gift", "#66BB6A"),
        Triple("Refunds", "undo", "#81C784"),
        Triple("Other income", "plus-circle", "#A5D6A7"),
    )
    private val expense = listOf(
        Triple("Food and dining", "utensils", "#E53935"),
        Triple("Groceries", "shopping-cart", "#D81B60"),
        Triple("Rent", "home", "#8E24AA"),
        Triple("Bills and utilities", "bolt", "#5E35B1"),
        Triple("Transport", "bus", "#3949AB"),
        Triple("Fuel", "gas-pump", "#1E88E5"),
        Triple("Shopping", "shopping-bag", "#039BE5"),
        Triple("Health", "heart-pulse", "#00ACC1"),
        Triple("Education", "graduation-cap", "#00897B"),
        Triple("Entertainment", "film", "#FB8C00"),
        Triple("Travel", "plane", "#F4511E"),
        Triple("Subscriptions", "repeat", "#6D4C41"),
        Triple("EMI and loans", "landmark", "#757575"),
        Triple("Insurance", "shield", "#546E7A"),
        Triple("Gifts and donations", "hand-heart", "#C0CA33"),
        Triple("Other expense", "ellipsis", "#9E9E9E"),
    )

    private val transfer = listOf(
        Triple("Savings", "piggy-bank", "#2E7D32"),
        Triple("Investment", "chart-line", "#1565C0"),
        Triple("Credit card bill", "credit-card", "#6A1B9A"),
        Triple("Cash withdrawal", "wallet", "#EF6C00"),
    )
    private val debt = listOf(
        Triple("Friends", "users", "#00897B"),
        Triple("Family", "home-heart", "#D81B60"),
        Triple("Personal loan", "landmark", "#5D4037"),
    )

    fun idFor(type: String, name: String): String =
        UUID.nameUUIDFromBytes("system-category:$type:${name.lowercase()}".toByteArray()).toString()

    fun all(now: Long): List<CategoryEntity> =
        income.toEntities("INCOME", now) + expense.toEntities("EXPENSE", now) + transfer.toEntities("TRANSFER", now) +
            debt.toEntities("DEBT", now)

    private fun List<Triple<String, String, String>>.toEntities(type: String, now: Long) =
        mapIndexed { i, (name, icon, color) ->
            CategoryEntity(
                id = idFor(type, name),
                isSystem = true,
                parentId = null,
                name = name,
                type = type,
                icon = icon,
                color = color,
                archived = false,
                sortOrder = i,
                createdAt = now,
                updatedAt = now,
                // System rows already exist on the server, so they never go in the outbox.
                syncStatus = SyncStatus.SYNCED,
            )
        }
}
