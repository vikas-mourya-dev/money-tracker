package com.vbm.money.tracker.feature.home

import androidx.paging.PagingData
import androidx.paging.testing.asSnapshot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DayHeadersTest {
    @Test
    fun oneHeaderPerDayInTheUsersZone() = runTest {
        val list = flowOf(PagingData.from(sampleItems).withDayHeaders(ZoneId.of("Asia/Kolkata"))).asSnapshot()
        val days = list.filterIsInstance<HomeListItem.Day>().map { it.date }
        assertEquals(
            listOf(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 1)),
            days,
        )
        assertEquals(sampleItems.size + days.size, list.size)
        assertEquals(HomeListItem.Day(LocalDate.of(2026, 12, 15)), list.first())
    }
}
