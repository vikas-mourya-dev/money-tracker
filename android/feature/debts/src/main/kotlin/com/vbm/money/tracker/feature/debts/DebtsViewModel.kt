package com.vbm.money.tracker.feature.debts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.vbm.money.tracker.core.data.AccountRepository
import com.vbm.money.tracker.core.data.CategoryRepository
import com.vbm.money.tracker.core.data.DebtDraft
import com.vbm.money.tracker.core.data.DebtRepository
import com.vbm.money.tracker.core.data.DebtTotals
import com.vbm.money.tracker.core.data.Environment
import com.vbm.money.tracker.core.data.ValidationException
import com.vbm.money.tracker.core.datastore.UserPreferencesRepository
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.Debt
import com.vbm.money.tracker.core.model.DebtDirection
import com.vbm.money.tracker.core.model.Transaction
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID
import javax.inject.Inject

/** Parses "1,250.50" into paise; null while it isn't a positive amount. */
internal fun String.toPaise(): Long? =
    replace(",", "").trim().toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.movePointRight(2)?.toLong()

/** The "lent or borrowed" form. [id] is set when editing; then the money moves aren't touched. */
data class DebtEditor(
    val id: UUID? = null,
    val direction: DebtDirection = DebtDirection.LENT,
    val person: String = "",
    val amount: String = "",
    val accountId: UUID? = null,
    /** Off: only a record, so no source balance changes. */
    val movesMoney: Boolean = true,
    val categoryId: UUID? = null,
    val date: LocalDate,
    val dueDate: LocalDate? = null,
    val note: String = "",
    val error: ValidationException.Reason? = null,
) {
    val canSave: Boolean get() = person.isNotBlank() && amount.toPaise() != null && (!movesMoney || id != null || accountId != null)
}

/** "They paid me back" or "I paid them back". */
data class RepaymentEditor(
    val debt: Debt,
    val amount: String,
    val accountId: UUID?,
    val date: LocalDate,
    /** Off: only a record, so no source balance changes. */
    val movesMoney: Boolean = true,
) {
    val canSave: Boolean get() = amount.toPaise() != null && (!movesMoney || accountId != null)
}

data class DebtsUiState(
    val loading: Boolean = true,
    val debts: List<Debt> = emptyList(),
    val totals: DebtTotals = DebtTotals(0, 0),
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    /** The debt open in the detail sheet, with its money moves. */
    val open: Debt? = null,
    val moves: List<Transaction> = emptyList(),
    val editor: DebtEditor? = null,
    val repayment: RepaymentEditor? = null,
    val confirmDelete: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DebtsViewModel @Inject constructor(
    private val debts: DebtRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    private val preferences: UserPreferencesRepository,
    private val env: Environment,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val openId = MutableStateFlow(runCatching { savedState.toRoute<DebtsRoute>().openId?.let(UUID::fromString) }.getOrNull())
    private val editor = MutableStateFlow<DebtEditor?>(null)
    private val repayment = MutableStateFlow<RepaymentEditor?>(null)
    private val confirmDelete = MutableStateFlow(false)

    private val lists = combine(
        debts.observeDebts(),
        debts.observeTotals(),
        accounts.observeAccounts(),
        categories.observe(CategoryType.DEBT),
    ) { d, t, a, c -> Lists(d, t, a, c.filter { !it.hidden }) }

    private val moves = openId.flatMapLatest { id -> id?.let(debts::observeMoves) ?: flowOf(emptyList()) }

    val uiState: StateFlow<DebtsUiState> = combine(
        lists,
        combine(openId, moves) { id, m -> id to m },
        editor,
        repayment,
        confirmDelete,
    ) { l, (id, m), e, r, del ->
        DebtsUiState(
            loading = false, debts = l.debts, totals = l.totals, accounts = l.accounts, categories = l.categories,
            open = l.debts.firstOrNull { it.id == id }, moves = if (id == null) emptyList() else m,
            editor = e, repayment = r, confirmDelete = del,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DebtsUiState())

    private data class Lists(val debts: List<Debt>, val totals: DebtTotals, val accounts: List<Account>, val categories: List<Category>)

    private val today: LocalDate get() = LocalDate.now(env.clock)

    fun add() = viewModelScope.launch {
        val defaults = preferences.defaults.first()
        val ids = uiState.value.accounts.map { it.id }
        val source = defaults.defaultSourceId?.takeIf { it in ids } ?: ids.firstOrNull()
        editor.value = DebtEditor(accountId = source, date = today)
    }

    fun change(update: (DebtEditor) -> DebtEditor) = editor.update { it?.let(update)?.copy(error = null) }
    fun closeEditor() { editor.value = null }

    fun save() = viewModelScope.launch {
        val e = editor.value ?: return@launch
        val amount = e.amount.toPaise() ?: return@launch
        try {
            if (e.id == null) {
                val at = ZonedDateTime.of(e.date, LocalTime.now(env.clock), env.zone).toInstant()
                debts.create(DebtDraft(e.person, e.direction, amount, e.accountId.takeIf { e.movesMoney }, e.categoryId, at, e.dueDate, e.note))
            } else {
                debts.update(e.id, e.person, amount, e.categoryId, e.dueDate, e.note)
            }
            editor.value = null
        } catch (ex: ValidationException) {
            editor.update { it?.copy(error = ex.reason) }
        }
    }

    fun open(d: Debt) { openId.value = d.id }
    fun closeDetail() { openId.value = null; confirmDelete.value = false }

    fun edit(d: Debt) {
        editor.value = DebtEditor(
            id = d.id, direction = d.direction, person = d.person, amount = plain(d.amount), categoryId = d.categoryId,
            date = d.occurredAt.atZone(env.zone).toLocalDate(), dueDate = d.dueDate, note = d.note.orEmpty(),
        )
    }

    fun startRepayment(d: Debt) = viewModelScope.launch {
        val defaults = preferences.defaults.first()
        val ids = uiState.value.accounts.map { it.id }
        val pick = if (d.direction == DebtDirection.LENT) defaults.defaultDestinationId else defaults.defaultSourceId
        repayment.value = RepaymentEditor(d, plain(d.outstanding), pick?.takeIf { it in ids } ?: ids.firstOrNull(), today)
    }

    fun changeRepayment(update: (RepaymentEditor) -> RepaymentEditor) = repayment.update { it?.let(update) }
    fun closeRepayment() { repayment.value = null }

    fun saveRepayment() = viewModelScope.launch {
        val r = repayment.value ?: return@launch
        val amount = r.amount.toPaise() ?: return@launch
        val account = if (r.movesMoney) r.accountId ?: return@launch else null
        debts.recordRepayment(r.debt.id, amount, account, ZonedDateTime.of(r.date, LocalTime.now(env.clock), env.zone).toInstant())
        repayment.value = null
    }

    fun setSettled(d: Debt, settled: Boolean) = viewModelScope.launch { debts.setSettled(d.id, settled) }

    fun askDelete() { confirmDelete.value = true }
    fun cancelDelete() { confirmDelete.value = false }

    fun delete(d: Debt) = viewModelScope.launch {
        debts.delete(d.id)
        closeDetail()
    }

    private fun plain(paise: Long): String = java.math.BigDecimal.valueOf(paise, 2).stripTrailingZeros().toPlainString()
}
