package com.vbm.money.tracker.core.designsystem

import com.vbm.money.tracker.core.designsystem.chart.formatCompactMoney
import com.vbm.money.tracker.core.designsystem.chart.labelStride
import com.vbm.money.tracker.core.designsystem.component.percentOf
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartsTest {
    @Test
    fun compactMoneyUsesIndianUnits() {
        assertEquals("₹900", formatCompactMoney(90_000))
        assertEquals("₹4.5k", formatCompactMoney(4_50_000))
        assertEquals("₹45k", formatCompactMoney(45_00_000))
        assertEquals("₹1.2L", formatCompactMoney(1_20_00_000))
        assertEquals("₹2Cr", formatCompactMoney(2_00_00_00_000))
    }

    @Test
    fun labelsThinOutWhenCrowded() {
        assertEquals(1, labelStride(7, 50f, 20f))
        assertEquals(3, labelStride(31, 10f, 20f))
    }

    @Test
    fun percentRoundsAndCaps() {
        assertEquals(33, percentOf(1, 3))
        assertEquals(0, percentOf(5, 0))
        assertEquals(100, percentOf(10, 5))
    }
}
