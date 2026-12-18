package com.vbm.money.tracker.feature.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.AccountRepository
import com.vbm.money.tracker.core.data.ValidationException
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.GuestLimitReachedException
import com.vbm.money.tracker.core.model.MoneyDefaults
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** The add / edit form. [id] is null when adding. Amounts are typed as rupees text. */
data class SourceEditor(
    val id: UUID? = null,
    val name: String = "",
    val type: AccountType = AccountType.CASH,
    val openingBalance: String = "",
    val error: ValidationException.Reason? = null,
)

data class SourcesUiState(
    val active: List<Account> = emptyList(),
    val archived: List<Account> = emptyList(),
    val defaults: MoneyDefaults = MoneyDefaults(),
    val editor: SourceEditor? = null,
    val limitReached: Boolean = false,
)

@HiltViewModel
class SourcesViewModel @Inject constructor(
    private val accounts: AccountRepository,
    private val preferences: UserPreferencesRepository,
) : ViewModel() {
    private val editor = MutableStateFlow<SourceEditor?>(null)
    private val limitReached = MutableStateFlow(false)

    val uiState: StateFlow<SourcesUiState> = combine(
        accounts.observeAccounts(includeArchived = true),
        preferences.defaults,
        editor,
        limitReached,
    ) { all, defaults, e, limit ->
        SourcesUiState(all.filterNot { it.archived }, all.filter { it.archived }, defaults, e, limit)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SourcesUiState())

    fun startAdd() { editor.value = SourceEditor() }

    private var openedFromRoute = false

    /** Opens the add form once, not again after rotation or coming back to the screen. */
    fun startAddOnce() {
        if (openedFromRoute) return
        openedFromRoute = true
        startAdd()
    }

    fun startEdit(account: Account) {
        editor.value = SourceEditor(
            id = account.id,
            name = account.name,
            type = account.type,
            openingBalance = formatRupees(account.openingBalance),
        )
    }

    fun edit(change: (SourceEditor) -> SourceEditor) = editor.update { it?.let(change)?.copy(error = null) }
    fun closeEditor() { editor.value = null }
    fun dismissLimit() { limitReached.value = false }

    fun saveEditor() = viewModelScope.launch {
        val e = editor.value ?: return@launch
        val opening = parseRupees(e.openingBalance) ?: 0L
        try {
            if (e.id == null) {
                val id = accounts.create(e.name, e.type, opening)
                // The first source becomes the default for both paying and receiving.
                val d = uiState.value.defaults
                if (d.defaultSourceId == null) preferences.setDefaultSource(id)
                if (d.defaultDestinationId == null) preferences.setDefaultDestination(id)
            } else {
                accounts.update(e.id, e.name, e.type, opening)
            }
            editor.value = null
        } catch (ex: ValidationException) {
            editor.update { it?.copy(error = ex.reason) }
        } catch (ex: GuestLimitReachedException) {
            editor.value = null
            limitReached.value = true
        }
    }

    fun setDefaultSource(id: UUID) = viewModelScope.launch { preferences.setDefaultSource(id) }
    fun setDefaultDestination(id: UUID) = viewModelScope.launch { preferences.setDefaultDestination(id) }

    fun setArchived(account: Account, archived: Boolean) = viewModelScope.launch {
        accounts.setArchived(account.id, archived)
        val d = uiState.value.defaults
        if (archived && d.defaultSourceId == account.id) preferences.setDefaultSource(null)
        if (archived && d.defaultDestinationId == account.id) preferences.setDefaultDestination(null)
    }
}

/** "1,250.50" or "1250.5" -> 125050 paise. Negative is allowed for loans and cards in debt. */
internal fun parseRupees(text: String): Long? {
    val clean = text.replace(",", "").trim()
    if (clean.isEmpty()) return null
    return clean.toBigDecimalOrNull()?.setScale(2, java.math.RoundingMode.HALF_UP)?.movePointRight(2)?.toLong()
}

internal fun formatRupees(minor: Long): String =
    java.math.BigDecimal.valueOf(minor, 2).stripTrailingZeros().toPlainString()
