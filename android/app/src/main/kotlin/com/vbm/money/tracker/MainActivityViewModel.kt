package com.vbm.money.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.datastore.AppearanceRepository
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.data.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.vbm.money.tracker.core.data.ServerAlerts
import com.vbm.money.tracker.core.designsystem.component.MoneyFormat
import javax.inject.Inject

sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(
        val appearance: Appearance,
        val showOnboarding: Boolean,
        /** Signed in with guest data whose fate the person hasn't chosen yet. */
        val showGuestDataChoice: Boolean,
        val appLockOn: Boolean = false,
    ) : MainUiState
}

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    appearanceRepository: AppearanceRepository,
    preferences: UserPreferencesRepository,
    sessions: SessionRepository,
    private val alerts: ServerAlerts,
) : ViewModel() {
    val uiState: StateFlow<MainUiState> = combine(
        combine(
            appearanceRepository.appearance,
            preferences.onboardingDone,
            preferences.guestDataChoicePending,
            sessions.user,
            preferences.appLock,
        ) { a, done, choosing, user, lock ->
            MainUiState.Ready(a, showOnboarding = !done, showGuestDataChoice = choosing && user != null, appLockOn = lock.enabled)
        },
        preferences.currency,
    ) { ready, currency ->
        // Set before the first frame, so amounts never flash in the wrong currency.
        MoneyFormat.currencyCode = currency
        ready as MainUiState
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState.Loading)

    /** The person opened a phone notification: mark it read on the server too. */
    fun alertOpened(id: String) {
        viewModelScope.launch { alerts.markRead(id) }
    }
}
