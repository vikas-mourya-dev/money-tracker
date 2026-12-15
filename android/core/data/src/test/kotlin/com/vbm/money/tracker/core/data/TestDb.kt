package com.vbm.money.tracker.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.vbm.money.tracker.core.database.MoneyDatabase
import com.vbm.money.tracker.core.database.SeedCallback
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** 15 Dec 2026, 10:00 in India. */
val FIXED_NOW: Instant = Instant.parse("2026-12-15T04:30:00Z")

class FakeEnvironment(var instant: Instant = FIXED_NOW) : Environment {
    override val clock: Clock get() = Clock.fixed(instant, ZoneId.of("Asia/Kolkata"))
}

class FakeAccountMode(var guest: Boolean = true) : AccountMode {
    override suspend fun isGuest() = guest
}

fun inMemoryDb(): MoneyDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), MoneyDatabase::class.java)
        .addCallback(SeedCallback)
        .allowMainThreadQueries()
        .build()
