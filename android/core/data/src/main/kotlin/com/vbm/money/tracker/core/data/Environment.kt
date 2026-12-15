package com.vbm.money.tracker.core.data

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Time, time zone and ids, injected so tests can fix them. */
interface Environment {
    val clock: Clock
    val zone: ZoneId get() = clock.zone
    fun now(): Long = clock.millis()
    fun newId(): UUID = UUID.randomUUID()
}

@Singleton
class SystemEnvironment @Inject constructor() : Environment {
    override val clock: Clock = Clock.systemDefaultZone()
}

/**
 * Whether the person is using the app without an account. Everyone is a guest until sign-in
 * arrives in milestone M3, which replaces this binding with one backed by the session.
 */
interface AccountMode {
    suspend fun isGuest(): Boolean
}

@Singleton
class GuestOnlyAccountMode @Inject constructor() : AccountMode {
    override suspend fun isGuest() = true
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class EnvironmentModule {
    @Binds abstract fun environment(impl: SystemEnvironment): Environment
    @Binds abstract fun accountMode(impl: GuestOnlyAccountMode): AccountMode
}
