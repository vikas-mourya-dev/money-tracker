package com.vbm.money.tracker.feature.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.ServerAddressSource
import com.vbm.money.tracker.core.data.SessionRepository
import com.vbm.money.tracker.core.data.SyncEngine
import com.vbm.money.tracker.core.data.SyncScheduler
import com.vbm.money.tracker.core.datastore.AppearanceRepository
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MoreViewModel @Inject constructor(
    private val appearanceRepository: AppearanceRepository,
    private val sessions: SessionRepository,
    private val scheduler: SyncScheduler,
    private val server: ServerAddressSource,
    private val sync: SyncEngine,
) : ViewModel() {
    val appearance: StateFlow<Appearance> = appearanceRepository.appearance
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Appearance())

    val account: StateFlow<AccountUi> = combine(sessions.user, sync.status, server.address) { user, status, address ->
        AccountUi(user, status.takeIf { user != null }, address?.toString())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountUi())

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { appearanceRepository.setThemeMode(mode) }
    fun setColorTheme(theme: ColorTheme) = viewModelScope.launch { appearanceRepository.setColorTheme(theme) }
    fun setDynamicColor(on: Boolean) = viewModelScope.launch { appearanceRepository.setDynamicColor(on) }
    fun setAmoledBlack(on: Boolean) = viewModelScope.launch { appearanceRepository.setAmoledBlack(on) }

    fun syncNow() = scheduler.syncNow()

    fun signOut(then: () -> Unit) = viewModelScope.launch {
        // Send waiting changes first: with a long sync interval there may be many.
        runCatching { sync.sync() }
        sessions.signOut()
        then()
    }

    suspend fun setServerAddress(text: String): Boolean = server.set(text)
}
