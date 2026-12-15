package com.vbm.money.tracker.feature.transactions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountExpressionTest {
    private fun type(keys: String) = keys.fold("") { acc, k -> AmountExpression.press(acc, k) }

    @Test
    fun evaluatesSums() {
        assertEquals(16550L, AmountExpression.evaluate("120+45.5"))
        assertEquals(11000L, AmountExpression.evaluate("120-10"))
        assertEquals(1L, AmountExpression.evaluate("0.01"))
        assertNull(AmountExpression.evaluate(""))
        assertEquals(12000L, AmountExpression.evaluate("120+"))
    }

    @Test
    fun keypadKeepsInputValid() {
        assertEquals("12.5", type("12.5"))
        assertEquals("12.50", type("12.505"))
        assertEquals("0.5", type(".5"))
        assertEquals("5", type("05"))
        assertEquals("12-", type("12+-"))
        assertEquals("", type("+"))
        assertEquals("1.2", type("1.2."))
    }

    @Test
    fun roundTripsSavedAmounts() {
        assertEquals("123.45", AmountExpression.fromMinor(12345))
        assertEquals("123", AmountExpression.fromMinor(12300))
        assertEquals("0.5", AmountExpression.fromMinor(50))
    }
}
