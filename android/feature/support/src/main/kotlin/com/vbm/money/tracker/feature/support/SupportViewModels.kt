package com.vbm.money.tracker.feature.support

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.vbm.money.tracker.core.data.BuildDefaults
import com.vbm.money.tracker.core.data.SessionRepository
import com.vbm.money.tracker.core.data.SupportRepository
import com.vbm.money.tracker.core.model.TicketKind
import com.vbm.money.tracker.core.network.ApiError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SupportUiState(val signedIn: Boolean = false, val appVersion: String = "")

@HiltViewModel
class SupportViewModel @Inject constructor(sessions: SessionRepository, defaults: BuildDefaults) : ViewModel() {
    val uiState: StateFlow<SupportUiState> = sessions.user
        .map { SupportUiState(it != null, defaults.appVersion) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SupportUiState(appVersion = defaults.appVersion))
}

data class ContactForm(
    val kind: TicketKind = TicketKind.QUESTION,
    val subject: String = "",
    val message: String = "",
    val includeDiagnostics: Boolean = true,
)

sealed interface ContactProblem {
    data object Offline : ContactProblem
    data class Server(val message: String) : ContactProblem
}

data class ContactUiState(
    val form: ContactForm = ContactForm(),
    val email: String? = null,
    val diagnostics: String = "",
    val sending: Boolean = false,
    val problem: ContactProblem? = null,
    /** The ticket's reference once sent. */
    val sentId: String? = null,
) {
    val canSend: Boolean
        get() = !sending && form.subject.isNotBlank() && form.message.trim().length >= MIN_MESSAGE

    companion object {
        const val MIN_MESSAGE = 10
    }
}

@HiltViewModel
class ContactViewModel @Inject constructor(
    savedState: SavedStateHandle,
    sessions: SessionRepository,
    private val support: SupportRepository,
) : ViewModel() {
    private val start = savedState.toRoute<ContactRoute>().kind
    private val local = MutableStateFlow(ContactUiState(form = ContactForm(kind = start)))

    val uiState: StateFlow<ContactUiState> = combine(local, sessions.user) { s, user -> s.copy(email = user?.email) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    init {
        viewModelScope.launch { local.update { it.copy(diagnostics = support.diagnostics()) } }
    }

    fun edit(change: (ContactForm) -> ContactForm) = local.update { it.copy(form = change(it.form), problem = null) }

    fun send() {
        val s = local.value
        if (!s.canSend) return
        local.update { it.copy(sending = true, problem = null) }
        viewModelScope.launch {
            try {
                val id = support.send(s.form.kind, s.form.subject, s.form.message, s.form.includeDiagnostics)
                local.update { it.copy(sending = false, sentId = id) }
            } catch (e: ApiError.Server) {
                local.update { it.copy(sending = false, problem = ContactProblem.Server(e.message ?: "")) }
            } catch (e: ApiError) {
                local.update { it.copy(sending = false, problem = ContactProblem.Offline) }
            }
        }
    }
}

