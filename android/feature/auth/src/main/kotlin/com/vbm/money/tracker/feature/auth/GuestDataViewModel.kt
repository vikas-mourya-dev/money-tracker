package com.vbm.money.tracker.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.GuestDataSummary
import com.vbm.money.tracker.core.data.GuestImporter
import com.vbm.money.tracker.core.data.ImportReport
import com.vbm.money.tracker.core.data.LocalDataRepository
import com.vbm.money.tracker.core.data.SessionRepository
import com.vbm.money.tracker.core.network.ApiError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class GuestDataStep { CHOOSE, MOVING, CLEARING, DONE }

data class GuestDataUiState(
    val email: String? = null,
    val summary: GuestDataSummary? = null,
    val step: GuestDataStep = GuestDataStep.CHOOSE,
    val report: ImportReport? = null,
    val problem: AuthProblem? = null,
)

@HiltViewModel
class GuestDataViewModel @Inject constructor(
    private val importer: GuestImporter,
    private val local: LocalDataRepository,
    sessions: SessionRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(GuestDataUiState())
    val state: StateFlow<GuestDataUiState> = _state

    init {
        viewModelScope.launch {
            val email = sessions.user.first()?.email
            _state.update { it.copy(email = email, summary = local.guestSummary()) }
        }
    }

    fun move() = run(GuestDataStep.MOVING) { _state.update { s -> s.copy(report = importer.moveToAccount()) } }

    fun startFresh() = run(GuestDataStep.CLEARING) { importer.startFresh() }

    private fun run(step: GuestDataStep, block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(step = step, problem = null) }
            try {
                block()
                _state.update { it.copy(step = GuestDataStep.DONE) }
            } catch (e: ApiError) {
                _state.update { it.copy(step = GuestDataStep.CHOOSE, problem = e.toProblem()) }
            }
        }
    }
}
