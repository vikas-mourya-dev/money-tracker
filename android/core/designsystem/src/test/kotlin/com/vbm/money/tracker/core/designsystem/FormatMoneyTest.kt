package com.vbm.money.tracker.core.designsystem

import com.vbm.money.tracker.core.designsystem.component.MoneyFormat
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatMoneyTest {
    @Test
    fun formatsPaiseAsRupees() {
        val text = formatMoney(123456)
        assertTrue(text, text.startsWith("₹"))
        assertTrue(text, text.endsWith("1,234.56"))
    }

    @Test
    fun usesIndianGrouping() {
        assertTrue(formatMoney(1_234_567_89).endsWith("12,34,567.89"))
    }

    @Test
    fun zero() {
        assertEquals("₹0.00", formatMoney(0))
    }

    @Test
    fun negativeAndOtherCurrencies() {
        assertEquals("-₹5.00", formatMoney(-500))
        assertTrue(formatMoney(123456789, "USD").endsWith("1,234,567.89"))
    }

    @Test
    fun followsTheAppCurrency() {
        MoneyFormat.currencyCode = "USD"
        try {
            assertEquals("$1,234,567.89", formatMoney(123456789))
            assertEquals("$", MoneyFormat.symbol)
        } finally {
            MoneyFormat.currencyCode = "INR"
        }
    }
}
