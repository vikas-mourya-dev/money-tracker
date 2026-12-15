package com.vbm.money.tracker.feature.home

import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {
    @Test
    fun greetingFollowsTheClock() {
        assertEquals(R.string.feature_home_greeting_morning, greetingFor(8))
        assertEquals(R.string.feature_home_greeting_afternoon, greetingFor(14))
        assertEquals(R.string.feature_home_greeting_evening, greetingFor(21))
        assertEquals(R.string.feature_home_greeting_evening, greetingFor(2))
    }
}
