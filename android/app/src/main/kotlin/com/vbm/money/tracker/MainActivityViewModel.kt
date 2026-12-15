package com.vbm.money.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.datastore.AppearanceRepository
import com.vbm.money.tracker.core.model.Appearance
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(val appearance: Appearance, val showOnboarding: Boolean) : MainUiState
}

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    appearanceRepository: AppearanceRepository,
    preferences: UserPreferencesRepository,
) : ViewModel() {
    val uiState: StateFlow<MainUiState> = combine(appearanceRepository.appearance, preferences.onboardingDone) { a, done ->
        MainUiState.Ready(a, showOnboarding = !done) as MainUiState
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState.Loading)
}
