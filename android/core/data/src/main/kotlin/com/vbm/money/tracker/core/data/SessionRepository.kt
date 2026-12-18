package com.vbm.money.tracker.core.data

import com.vbm.money.tracker.core.datastore.SessionStore
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.Session
import com.vbm.money.tracker.core.model.SignedInUser
import com.vbm.money.tracker.core.network.ApiError
import com.vbm.money.tracker.core.network.AuthApi
import com.vbm.money.tracker.core.network.AuthResponseDto
import com.vbm.money.tracker.core.network.EmailRequest
import com.vbm.money.tracker.core.network.GoogleLoginRequest
import com.vbm.money.tracker.core.network.LoginRequest
import com.vbm.money.tracker.core.network.RefreshRequest
import com.vbm.money.tracker.core.network.SignupRequest
import com.vbm.money.tracker.core.network.TokenSource
import com.vbm.money.tracker.core.network.apiCall
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** What happened after a successful sign-in. */
data class SignInOutcome(
    val user: SignedInUser,
    /** True when guest data on the phone waits for the person to choose what to do with it. */
    val guestDataWaiting: Boolean,
)

/**
 * The signed-in session: sign in, sign up, Google, sign out, and fresh tokens for the network
 * layer. Everyone without a session is a guest.
 */
@Singleton
class SessionRepository @Inject constructor(
    private val api: AuthApi,
    private val store: SessionStore,
    private val prefs: UserPreferencesRepository,
    private val local: LocalDataRepository,
    private val defaults: BuildDefaults,
    private val scheduler: dagger.Lazy<SyncScheduler>,
    private val currency: dagger.Lazy<AccountCurrency>,
    @ApplicationScope private val scope: CoroutineScope,
) : TokenSource, AccountMode {
    private val refreshLock = Mutex()

    @Volatile private var cached: Session? = null

    @Volatile private var loaded = false

    private val signedOutEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Fires when the server ends the session, for example after "sign out everywhere". */
    val sessionExpired: SharedFlow<Unit> = signedOutEvents

    val session: Flow<Session?> = store.session

    val user: Flow<SignedInUser?> = store.session.map { it?.user }.distinctUntilChanged()

    init {
        scope.launch {
            store.session.collect {
                cached = it
                loaded = true
            }
        }
    }

    private fun currentSession(): Session? = if (loaded) cached else runBlocking { store.current() }

    override suspend fun isGuest(): Boolean = store.current() == null

    override fun observeGuest(): Flow<Boolean> = store.session.map { it == null }.distinctUntilChanged()

    override fun accessToken(): String? = currentSession()?.accessToken

    override suspend fun refreshAfter(failed: String): String? = refreshLock.withLock {
        val now = store.current() ?: return null
        // Another request already refreshed while this one waited.
        if (now.accessToken != failed) return now.accessToken
        try {
            val fresh = apiCall { api.refresh(RefreshRequest(now.refreshToken)) }
            val session = fresh.toSession()
            store.save(session)
            cached = session
            session.accessToken
        } catch (e: ApiError.Server) {
            if (e.status == 401) {
                store.clear()
                cached = null
                signedOutEvents.tryEmit(Unit)
            }
            null
        } catch (e: ApiError) {
            null
        }
    }

    suspend fun signIn(email: String, password: String): SignInOutcome =
        finish(apiCall { api.login(LoginRequest(email.trim(), password, defaults.deviceName)) })

    suspend fun signUp(fullName: String, email: String, password: String): SignInOutcome =
        finish(apiCall { api.signup(SignupRequest(email.trim(), password, fullName.trim(), defaults.deviceName)) })

    suspend fun signInWithGoogle(idToken: String): SignInOutcome =
        finish(apiCall { api.google(GoogleLoginRequest(idToken, defaults.deviceName)) })

    /** Returns the server's message, which is the same whether or not the account exists. */
    suspend fun forgotPassword(email: String): String = apiCall { api.forgotPassword(EmailRequest(email.trim())) }.message

    /** Sets a new password with the 6-digit code from the reset email. */
    suspend fun resetPassword(email: String, code: String, newPassword: String): String =
        apiCall { api.resetPassword(com.vbm.money.tracker.core.network.ResetPasswordRequest(email.trim(), code.trim(), newPassword)) }.message

    /**
     * Signs out on this phone and clears its copy of the account's data. The server keeps
     * everything that was synced. Changes not yet synced are lost, so callers warn first.
     */
    suspend fun signOut() {
        store.current()?.let { s -> runCatching { apiCall { api.logout(RefreshRequest(s.refreshToken)) } } }
        endLocally()
    }

    /** Keeps the new tokens the server sent, for example after a password change. */
    internal suspend fun adopt(response: AuthResponseDto) {
        val session = response.toSession()
        store.save(session)
        cached = session
    }

    /** Forgets the session and the phone's copy of the data, without asking the server. */
    internal suspend fun endLocally() {
        store.clear()
        cached = null
        local.wipe()
        prefs.setGuestDataChoicePending(false)
        // Back to the first-run screens: start as a guest again or sign in.
        prefs.setOnboardingDone(false)
    }

    private suspend fun finish(response: AuthResponseDto): SignInOutcome {
        val waiting = local.hasGuestData()
        val session = response.toSession()
        store.save(session)
        cached = session
        // Without real guest data, drop the starter "Cash" source; the first sync brings the account's own.
        if (waiting) {
            prefs.setGuestDataChoicePending(true)
        } else {
            local.wipe()
            currency.get().adoptAccountCurrency()
            scheduler.get().syncNow()
        }
        prefs.setOnboardingDone(true)
        return SignInOutcome(session.user, waiting)
    }

    private fun AuthResponseDto.toSession() = Session(
        user = SignedInUser(UUID.fromString(user.id), user.email, user.fullName, user.emailVerified),
        accessToken = accessToken,
        accessExpiresAt = accessTokenExpiresAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
        refreshToken = refreshToken,
        refreshExpiresAt = refreshTokenExpiresAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
    )
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class SessionBindings {
    @Binds abstract fun tokenSource(impl: SessionRepository): TokenSource

    @Binds abstract fun accountMode(impl: SessionRepository): AccountMode

    @Binds abstract fun serverAddress(impl: ServerAddressSource): com.vbm.money.tracker.core.network.ServerAddress
}
