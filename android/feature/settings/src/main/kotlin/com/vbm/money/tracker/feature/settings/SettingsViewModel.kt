package com.vbm.money.tracker.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.AccountSettingsRepository
import com.vbm.money.tracker.core.data.CurrencyRepository
import com.vbm.money.tracker.core.data.LocalDataRepository
import com.vbm.money.tracker.core.data.ReportRepository
import com.vbm.money.tracker.core.data.SessionRepository
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.AlertSettings
import com.vbm.money.tracker.core.model.AppLockSettings
import com.vbm.money.tracker.core.model.Profile
import com.vbm.money.tracker.core.model.SignedInUser
import com.vbm.money.tracker.core.model.SyncFrequency
import com.vbm.money.tracker.core.model.EngagementSettings
import com.vbm.money.tracker.core.network.ApiError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** A short message after an action, shown in a snackbar. */
sealed interface SettingsNotice {
    data object Saved : SettingsNotice
    data class CurrencyChanged(val code: String) : SettingsNotice
    data object PasswordChanged : SettingsNotice
    data object Offline : SettingsNotice
    data class Server(val message: String) : SettingsNotice
}

/** Things the screen does once: share a file, or go back to the start after the data is gone. */
sealed interface SettingsEvent {
    data class Share(val fileName: String, val content: String, val mimeType: String) : SettingsEvent
    data object StartOver : SettingsEvent
}

/** Server-side settings, loaded when signed in. */
data class AccountPart(
    val profile: Profile? = null,
    val alerts: AlertSettings? = null,
    val loading: Boolean = false,
    val loadFailed: Boolean = false,
)

data class SettingsUiState(
    val user: SignedInUser? = null,
    val account: AccountPart = AccountPart(),
    val appLock: AppLockSettings = AppLockSettings(),
    val phoneNotifications: Boolean = true,
    /** ISO code of the currency amounts are shown in. */
    val currency: String = com.vbm.money.tracker.core.model.Currencies.DEFAULT,
    val syncFrequency: SyncFrequency = SyncFrequency.DEFAULT,
    val engagement: EngagementSettings = EngagementSettings(),
    /** Add form: the note box always shows, rather than behind a note button. */
    val noteAlwaysShown: Boolean = false,
    val busy: Boolean = false,
    val notice: SettingsNotice? = null,
    /** Set when deleting the account failed because of the password, shown in the dialog. */
    val deleteError: String? = null,
) {
    val signedIn: Boolean get() = user != null
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val sessions: SessionRepository,
    private val account: AccountSettingsRepository,
    private val prefs: UserPreferencesRepository,
    private val reports: ReportRepository,
    private val local: LocalDataRepository,
    private val currency: CurrencyRepository,
) : ViewModel() {
    private val server = MutableStateFlow(AccountPart())
    private val transient = MutableStateFlow(Transient())
    private val events = Channel<SettingsEvent>(Channel.BUFFERED)

    val eventFlow: Flow<SettingsEvent> = events.receiveAsFlow()

    private data class Transient(val busy: Boolean = false, val notice: SettingsNotice? = null, val deleteError: String? = null)

    val uiState: StateFlow<SettingsUiState> = combine(
        combine(sessions.user, server, prefs.appLock, prefs.phoneNotifications, currency.current) { user, part, lock, phone, code ->
            SettingsUiState(user, if (user == null) AccountPart() else part, lock, phone, code)
        },
        transient,
        prefs.syncFrequency,
        prefs.engagement,
        prefs.noteAlwaysShown,
    ) { base, t, frequency, engagement, noteAlways ->
        base.copy(
            syncFrequency = frequency, engagement = engagement, noteAlwaysShown = noteAlways,
            busy = t.busy, notice = t.notice, deleteError = t.deleteError,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        viewModelScope.launch {
            sessions.user.distinctUntilChanged { a, b -> a?.id == b?.id }.filterNotNull().collect { load() }
        }
    }

    fun setNoteAlwaysShown(on: Boolean) = viewModelScope.launch { prefs.setNoteAlwaysShown(on) }

    fun load() = viewModelScope.launch {
        server.update { it.copy(loading = true, loadFailed = false) }
        try {
            val profile = account.profile()
            val alerts = account.alerts()
            server.value = AccountPart(profile, alerts)
        } catch (e: ApiError) {
            server.update { it.copy(loading = false, loadFailed = true) }
        }
    }

    fun rename(name: String) = act {
        val profile = account.rename(name)
        server.update { it.copy(profile = profile) }
        SettingsNotice.Saved
    }

    fun changePassword(current: String?, new: String) = act {
        account.changePassword(current, new)
        server.update { it.copy(profile = it.profile?.copy(hasPassword = true)) }
        SettingsNotice.PasswordChanged
    }

    fun updateAlerts(change: (AlertSettings) -> AlertSettings) {
        val now = server.value.alerts ?: return
        val wanted = change(now)
        // Show the change at once; put it back if the server refuses.
        server.update { it.copy(alerts = wanted) }
        viewModelScope.launch {
            try {
                server.update { it.copy(alerts = account.updateAlerts(wanted)) }
            } catch (e: ApiError) {
                server.update { it.copy(alerts = now) }
                transient.update { it.copy(notice = e.toNotice()) }
            }
        }
    }

    /** Relabels every amount in the new currency; numbers stay as they are, nothing is converted. */
    fun changeCurrency(code: String) {
        if (code == uiState.value.currency) return
        act {
            currency.change(code)
            SettingsNotice.CurrencyChanged(code)
        }
    }

    fun setQuickAdd(on: Boolean) = viewModelScope.launch { prefs.setQuickAdd(on) }

    fun setDailyReminder(on: Boolean) = viewModelScope.launch { prefs.setDailyReminder(on) }

    fun setReminderHour(hour: Int) = viewModelScope.launch { prefs.setReminderHour(hour) }

    fun setSyncFrequency(frequency: SyncFrequency) = viewModelScope.launch { prefs.setSyncFrequency(frequency) }

    fun setAppLock(on: Boolean) = viewModelScope.launch { prefs.setAppLock(on) }

    fun setAppLockAfter(seconds: Int) = viewModelScope.launch { prefs.setAppLockAfter(seconds) }

    fun setPhoneNotifications(on: Boolean) = viewModelScope.launch { prefs.setPhoneNotifications(on) }

    /** Signed in: the server's full JSON export. Guest: every transaction on the phone as CSV. */
    fun exportData() = act {
        val today = LocalDate.now()
        val share = if (uiState.value.signedIn) {
            SettingsEvent.Share("money-tracker-export-$today.json", account.exportJson(), "application/json")
        } else {
            SettingsEvent.Share("money-tracker-all-$today.csv", reports.exportAllCsv(), "text/csv")
        }
        events.send(share)
        null
    }

    fun deleteAccount(password: String?, confirm: String?) = viewModelScope.launch {
        transient.update { it.copy(busy = true, deleteError = null) }
        try {
            account.deleteAccount(password, confirm)
            transient.update { Transient() }
            events.send(SettingsEvent.StartOver)
        } catch (e: ApiError.Server) {
            transient.update { it.copy(busy = false, deleteError = e.message) }
        } catch (e: ApiError) {
            transient.update { it.copy(busy = false, notice = e.toNotice()) }
        }
    }

    /** Guest only: removes everything on the phone and goes back to the first-run screens. */
    fun eraseThisPhone() = viewModelScope.launch {
        local.wipe()
        prefs.setOnboardingDone(false)
        events.send(SettingsEvent.StartOver)
    }

    fun clearDeleteError() = transient.update { it.copy(deleteError = null) }

    fun noticeShown() = transient.update { it.copy(notice = null) }

    /** Runs a server call with the busy flag on and turns the outcome into a notice. */
    private fun act(block: suspend () -> SettingsNotice?) = viewModelScope.launch {
        transient.update { it.copy(busy = true) }
        val notice = try {
            block()
        } catch (e: ApiError) {
            e.toNotice()
        }
        transient.update { it.copy(busy = false, notice = notice) }
    }
}

internal fun ApiError.toNotice(): SettingsNotice = when (this) {
    is ApiError.Server -> SettingsNotice.Server(message ?: "")
    else -> SettingsNotice.Offline
}
