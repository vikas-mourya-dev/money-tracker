package com.vbm.money.tracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.datastore.AppearanceRepository
import com.vbm.money.tracker.core.model.Appearance
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface MainUiState {
    data object Loading : MainUiState
    data class Ready(val appearance: Appearance) : MainUiState
}

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    appearanceRepository: AppearanceRepository,
) : ViewModel() {
    val uiState: StateFlow<MainUiState> = appearanceRepository.appearance
        .map<Appearance, MainUiState> { MainUiState.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainUiState.Loading)
}
