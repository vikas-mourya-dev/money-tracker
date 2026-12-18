package com.vbm.money.tracker.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncFrequencyTest {
    @Test
    fun unknownOrMissingMeansRealTime() {
        assertEquals(SyncFrequency.REAL_TIME, SyncFrequency.fromName(null))
        assertEquals(SyncFrequency.REAL_TIME, SyncFrequency.fromName("EVERY_SECOND"))
        assertEquals(SyncFrequency.HOURS_5, SyncFrequency.fromName("HOURS_5"))
    }

    @Test
    fun warnsFromADayAndForManual() {
        assertFalse(SyncFrequency.HOURS_10.isLongGap)
        assertTrue(SyncFrequency.DAYS_1.isLongGap)
        assertTrue(SyncFrequency.MANUAL.isLongGap)
        assertEquals(30L * 24 * 60, SyncFrequency.MONTH_1.minutes)
    }
}
