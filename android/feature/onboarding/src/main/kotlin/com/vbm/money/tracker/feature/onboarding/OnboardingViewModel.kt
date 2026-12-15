package com.vbm.money.tracker.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.AccountRepository
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.AccountType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {
    /** Starts guest mode: makes a Cash source to log against right away, and sets it as the default. */
    fun startAsGuest(cashName: String, onDone: () -> Unit) = viewModelScope.launch {
        if (accounts.observeAccounts(includeArchived = true).first().isEmpty()) {
            val cash = accounts.create(cashName, AccountType.CASH, openingBalance = 0)
            preferences.setDefaultSource(cash)
            preferences.setDefaultDestination(cash)
        }
        preferences.setOnboardingDone()
        onDone()
    }
}
