package com.vbm.money.tracker.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.BuildDefaults
import com.vbm.money.tracker.core.data.ServerAddressSource
import com.vbm.money.tracker.core.data.SessionRepository
import com.vbm.money.tracker.core.data.SignInOutcome
import com.vbm.money.tracker.core.network.ApiError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AuthMode { SIGN_IN, SIGN_UP }

/** Why a sign-in failed, mapped to a message on screen. */
sealed interface AuthProblem {
    data class Server(val message: String) : AuthProblem
    data object Offline : AuthProblem
    data object NoServer : AuthProblem
    data object GoogleFailed : AuthProblem
}

data class AuthForm(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val fullName: String = "",
    val email: String = "",
    val password: String = "",
    val busy: Boolean = false,
    val problem: AuthProblem? = null,
    /** Shown after "forgot password" was sent. */
    val notice: String? = null,
)

data class AuthUiState(
    val form: AuthForm,
    val googleAvailable: Boolean,
    val serverAddress: String?,
) {
    private val emailLooksRight get() = EMAIL.matches(form.email.trim())

    val emailError: Boolean get() = form.email.isNotBlank() && !emailLooksRight

    val passwordTooShort: Boolean get() = form.mode == AuthMode.SIGN_UP && form.password.isNotEmpty() && form.password.length < MIN_PASSWORD

    val canSubmit: Boolean
        get() = !form.busy && emailLooksRight && form.password.isNotEmpty() &&
            (form.mode == AuthMode.SIGN_IN || (form.fullName.isNotBlank() && form.password.length >= MIN_PASSWORD))

    companion object {
        /** The backend's rule: 8 to 72 characters. */
        const val MIN_PASSWORD = 8
        private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    }
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val sessions: SessionRepository,
    private val server: ServerAddressSource,
    defaults: BuildDefaults,
) : ViewModel() {
    private val form = MutableStateFlow(AuthForm())
    private val events = Channel<SignInOutcome>(Channel.BUFFERED)

    val signedIn: Flow<SignInOutcome> = events.receiveAsFlow()

    val state: StateFlow<AuthUiState> = combine(form, server.address) { f, address ->
        AuthUiState(f, defaults.googleWebClientId.isNotBlank(), address?.toString())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AuthUiState(AuthForm(), false, null))

    fun setMode(mode: AuthMode) = form.update { it.copy(mode = mode, problem = null, notice = null) }

    fun setFullName(v: String) = form.update { it.copy(fullName = v, problem = null) }

    fun setEmail(v: String) = form.update { it.copy(email = v, problem = null) }

    fun setPassword(v: String) = form.update { it.copy(password = v, problem = null) }

    fun submit() {
        val s = state.value
        if (!s.canSubmit) return
        run {
            when (s.form.mode) {
                AuthMode.SIGN_IN -> sessions.signIn(s.form.email, s.form.password)
                AuthMode.SIGN_UP -> sessions.signUp(s.form.fullName, s.form.email, s.form.password)
            }
        }
    }

    fun signInWithGoogle(idToken: String) = run { sessions.signInWithGoogle(idToken) }

    fun googleFailed() = form.update { it.copy(busy = false, problem = AuthProblem.GoogleFailed) }

    fun forgotPassword(email: String) {
        viewModelScope.launch {
            form.update { it.copy(busy = true, problem = null) }
            try {
                val message = sessions.forgotPassword(email)
                form.update { it.copy(busy = false, notice = message) }
            } catch (e: ApiError) {
                form.update { it.copy(busy = false, problem = e.toProblem()) }
            }
        }
    }

    /** Returns false when the text isn't a valid address. */
    suspend fun setServerAddress(text: String): Boolean = server.set(text)

    private fun run(call: suspend () -> SignInOutcome) {
        viewModelScope.launch {
            form.update { it.copy(busy = true, problem = null, notice = null) }
            try {
                val outcome = call()
                form.update { it.copy(busy = false, password = "") }
                events.send(outcome)
            } catch (e: ApiError) {
                form.update { it.copy(busy = false, problem = e.toProblem()) }
            }
        }
    }
}

internal fun ApiError.toProblem(): AuthProblem = when (this) {
    is ApiError.Server -> AuthProblem.Server(message ?: "")
    is ApiError.Unreachable -> AuthProblem.Offline
    is ApiError.NoServer -> AuthProblem.NoServer
}
