package com.vbm.money.tracker.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemCategoriesTest {
    private val all = SystemCategories.all(now = 0)

    @Test
    fun matchesBackendSeed() {
        assertEquals(6, all.count { it.type == "INCOME" })
        assertEquals(16, all.count { it.type == "EXPENSE" })
        assertTrue(all.all { it.isSystem })
    }

    @Test
    fun idsAreStableAndUnique() {
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertEquals(SystemCategories.idFor("EXPENSE", "Groceries"), SystemCategories.idFor("EXPENSE", "groceries"))
        assertEquals(all.map { it.id }, SystemCategories.all(now = 99).map { it.id })
    }
}
