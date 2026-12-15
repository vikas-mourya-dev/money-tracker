package com.vbm.money.tracker.core.data

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Qualifier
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

/** Whether the person is using the app without an account. Backed by the session. */
interface AccountMode {
    suspend fun isGuest(): Boolean

    /** Emits again when the person signs in or out. */
    fun observeGuest(): Flow<Boolean> = flow { emit(isGuest()) }
}

/** Values the app module sets from its build (BuildConfig). */
interface BuildDefaults {
    /** Server address used until the person types their own; may be empty. */
    val defaultServerAddress: String

    /** OAuth web client id for Sign in with Google; empty hides the Google button. */
    val googleWebClientId: String

    /** Shown in the server's list of signed-in devices, for example "Pixel 9". */
    val deviceName: String

    /** For example "1.0.0 (10)". */
    val appVersion: String get() = ""

    /** Phone model and Android version, for support tickets. */
    val deviceDescription: String get() = deviceName
}

/** Lives as long as the app process, for work that must outlast a screen. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
internal abstract class EnvironmentModule {
    @Binds abstract fun environment(impl: SystemEnvironment): Environment

    companion object {
        @Provides
        @Singleton
        @ApplicationScope
        fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
