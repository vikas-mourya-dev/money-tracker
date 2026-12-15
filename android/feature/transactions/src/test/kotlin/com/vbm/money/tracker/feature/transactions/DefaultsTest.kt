package com.vbm.money.tracker.feature.transactions

import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.MoneyDefaults
import com.vbm.money.tracker.core.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class DefaultsTest {
    private fun id(n: Int) = UUID(0, n.toLong())
    private val accounts = listOf(id(1), id(2), id(3)).map {
        Account(it, "A$it", AccountType.BANK, "INR", 0, 0, null, null, false)
    }
    private val defaults = MoneyDefaults(defaultSourceId = id(2), defaultDestinationId = id(3))
    private val blank = AddForm(date = LocalDate.of(2026, 12, 15))

    @Test
    fun expenseUsesDefaultSource() {
        val f = blank.withDefaults(TransactionType.EXPENSE, defaults, accounts)
        assertEquals(id(2), f.sourceId)
        assertNull(f.destinationId)
    }

    @Test
    fun incomeUsesDefaultDestination() {
        val f = blank.withDefaults(TransactionType.INCOME, defaults, accounts)
        assertEquals(id(3), f.destinationId)
        assertNull(f.sourceId)
    }

    @Test
    fun transferPicksTwoDifferentSources() {
        val f = blank.withDefaults(TransactionType.TRANSFER, defaults, accounts)
        assertEquals(id(2), f.sourceId)
        assertEquals(id(1), f.destinationId)
    }

    @Test
    fun missingDefaultFallsBackToFirstSource() {
        val f = blank.withDefaults(TransactionType.EXPENSE, MoneyDefaults(defaultSourceId = id(99)), accounts)
        assertEquals(id(1), f.sourceId)
    }
}
