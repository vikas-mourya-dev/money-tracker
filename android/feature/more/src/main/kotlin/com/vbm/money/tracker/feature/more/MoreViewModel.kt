package com.vbm.money.tracker.feature.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.datastore.AppearanceRepository
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MoreViewModel @Inject constructor(
    private val appearanceRepository: AppearanceRepository,
) : ViewModel() {
    val appearance: StateFlow<Appearance> = appearanceRepository.appearance
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Appearance())

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { appearanceRepository.setThemeMode(mode) }
    fun setColorTheme(theme: ColorTheme) = viewModelScope.launch { appearanceRepository.setColorTheme(theme) }
    fun setDynamicColor(on: Boolean) = viewModelScope.launch { appearanceRepository.setDynamicColor(on) }
    fun setAmoledBlack(on: Boolean) = viewModelScope.launch { appearanceRepository.setAmoledBlack(on) }
}
