package com.vbm.money.tracker.feature.planning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.AccountMode
import com.vbm.money.tracker.core.data.AccountRepository
import com.vbm.money.tracker.core.data.CategoryRepository
import com.vbm.money.tracker.core.data.Environment
import com.vbm.money.tracker.core.data.RecurringRepository
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.Frequency
import com.vbm.money.tracker.core.model.RecurringDraft
import com.vbm.money.tracker.core.model.RecurringRule
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.core.model.UpcomingPayment
import com.vbm.money.tracker.core.network.ApiError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import javax.inject.Inject

data class RecurringEditor(
    val id: UUID? = null,
    val type: TransactionType = TransactionType.EXPENSE,
    val amount: String = "",
    val payee: String = "",
    val sourceId: UUID? = null,
    val destinationId: UUID? = null,
    val categoryId: UUID? = null,
    val frequency: Frequency = Frequency.MONTHLY,
    val interval: Int = 1,
    val firstDate: LocalDate,
    val active: Boolean = true,
) {
    val amountPaise: Long? get() = amount.replace(",", "").toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.movePointRight(2)?.toLong()

    val canSave: Boolean
        get() = amountPaise != null && when (type) {
            TransactionType.EXPENSE -> sourceId != null
            TransactionType.INCOME -> destinationId != null
            TransactionType.TRANSFER -> sourceId != null && destinationId != null && sourceId != destinationId
            TransactionType.LEND, TransactionType.BORROW -> false
        }
}

data class RecurringUiState(
    val guest: Boolean = false,
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val rules: List<RecurringRule> = emptyList(),
    val upcoming: List<UpcomingPayment> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val expenseCategories: List<Category> = emptyList(),
    val incomeCategories: List<Category> = emptyList(),
    val editor: RecurringEditor? = null,
    val busy: Boolean = false,
    val problem: PlanningProblem? = null,
    val serverMessage: String? = null,
)

@HiltViewModel
class RecurringViewModel @Inject constructor(
    private val recurring: RecurringRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    private val accountMode: AccountMode,
    private val env: Environment,
) : ViewModel() {
    private val local = MutableStateFlow(RecurringUiState())

    val uiState: StateFlow<RecurringUiState> = combine(
        local,
        accountMode.observeGuest(),
        accounts.observeAccounts(),
        categories.observe(CategoryType.EXPENSE),
        categories.observe(CategoryType.INCOME),
    ) { l, guest, accs, exp, inc ->
        l.copy(guest = guest, loading = l.loading && !guest, accounts = accs, expenseCategories = exp, incomeCategories = inc)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecurringUiState())

    init {
        load()
    }

    fun load() = viewModelScope.launch {
        if (accountMode.observeGuest().first()) return@launch
        local.update { it.copy(loading = true, loadFailed = false) }
        try {
            val rules = recurring.rules()
            val upcoming = runCatching { recurring.upcoming(30) }.getOrDefault(emptyList())
            local.update { it.copy(loading = false, rules = rules, upcoming = upcoming) }
        } catch (e: ApiError) {
            local.update { it.copy(loading = false, loadFailed = true) }
        }
    }

    fun add() = local.update { s ->
        s.copy(editor = RecurringEditor(firstDate = LocalDate.now(env.clock).plusDays(1), sourceId = uiState.value.accounts.firstOrNull()?.id))
    }

    fun edit(rule: RecurringRule) = local.update {
        it.copy(
            editor = RecurringEditor(
                id = rule.id, type = rule.type,
                amount = BigDecimal.valueOf(rule.amount).movePointLeft(2).stripTrailingZeros().toPlainString(),
                payee = rule.payee.orEmpty(), sourceId = rule.sourceAccountId, destinationId = rule.destinationAccountId,
                categoryId = rule.categoryId, frequency = rule.frequency, interval = rule.interval,
                firstDate = (rule.nextRunAt?.atZone(env.zone)?.toLocalDate() ?: LocalDate.now(env.clock)), active = rule.active,
            ),
        )
    }

    fun change(f: (RecurringEditor) -> RecurringEditor) = local.update { s -> s.copy(editor = s.editor?.let(f)) }

    fun close() = local.update { it.copy(editor = null) }

    fun save() {
        val e = local.value.editor ?: return
        val paise = e.amountPaise ?: return
        act {
            recurring.save(
                RecurringDraft(
                    id = e.id,
                    type = e.type,
                    amount = paise,
                    sourceAccountId = e.sourceId.takeIf { e.type != TransactionType.INCOME },
                    destinationAccountId = e.destinationId.takeIf { e.type != TransactionType.EXPENSE },
                    categoryId = e.categoryId.takeIf { e.type != TransactionType.TRANSFER },
                    payee = e.payee,
                    frequency = e.frequency,
                    interval = e.interval,
                    // Runs early in the morning of the chosen day, in the person's time zone.
                    startAt = e.firstDate.atTime(LocalTime.of(6, 0)).atZone(env.zone).toInstant(),
                    active = e.active,
                ),
            )
        }
    }

    fun setActive(rule: RecurringRule, active: Boolean) = act { recurring.setActive(rule, active) }

    fun delete() {
        val id = local.value.editor?.id ?: return
        act { recurring.delete(id) }
    }

    fun problemShown() = local.update { it.copy(problem = null, serverMessage = null) }

    private fun act(block: suspend () -> Unit) = viewModelScope.launch {
        local.update { it.copy(busy = true) }
        try {
            block()
            local.update { it.copy(busy = false, editor = null) }
            load()
        } catch (e: ApiError.Server) {
            local.update { it.copy(busy = false, serverMessage = e.message) }
        } catch (e: ApiError) {
            local.update { it.copy(busy = false, problem = PlanningProblem.OFFLINE) }
        }
    }
}
