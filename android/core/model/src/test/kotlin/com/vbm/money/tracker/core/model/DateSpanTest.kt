package com.vbm.money.tracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class DateSpanTest {
    @Test
    fun monthsStepByCalendarMonth() {
        val feb = DateSpan.month(YearMonth.of(2026, 2))
        assertEquals(28, feb.days)
        assertTrue(feb.isWholeMonth)
        assertEquals(DateSpan.month(YearMonth.of(2026, 1)), feb.previous())
        assertEquals(DateSpan.month(YearMonth.of(2026, 3)), feb.next())
    }

    @Test
    fun weeksStartOnMonday() {
        val week = DateSpan.week(LocalDate.of(2026, 12, 15)) // a Tuesday
        assertEquals(LocalDate.of(2026, 12, 14), week.start)
        assertEquals(LocalDate.of(2026, 12, 20), week.end)
        assertEquals(DateSpan(LocalDate.of(2026, 12, 7), LocalDate.of(2026, 12, 13)), week.previous())
    }

    @Test
    fun yearsAndCustomSpans() {
        assertEquals(DateSpan.year(2025), DateSpan.year(2026).previous())
        val custom = DateSpan(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10))
        assertEquals(DateSpan(LocalDate.of(2026, 11, 21), LocalDate.of(2026, 11, 30)), custom.previous())
        assertEquals(10, custom.dates().count())
    }
}
