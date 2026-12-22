package com.vbm.money.tracker.feature.planning

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.AccountMode
import com.vbm.money.tracker.core.data.BudgetRepository
import com.vbm.money.tracker.core.data.CategoryRepository
import com.vbm.money.tracker.core.model.BudgetDraft
import com.vbm.money.tracker.core.model.BudgetPeriod
import com.vbm.money.tracker.core.model.BudgetProgress
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.GuestLimitReachedException
import com.vbm.money.tracker.core.network.ApiError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.util.UUID
import javax.inject.Inject

/** The open budget form. Amount is what the person typed, in rupees. */
data class BudgetEditor(
    val id: UUID? = null,
    val categoryId: UUID? = null,
    val period: BudgetPeriod = BudgetPeriod.MONTHLY,
    val amount: String = "",
    val alertThresholdPct: Int = 80,
) {
    val amountPaise: Long? get() = amount.replace(",", "").toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.movePointRight(2)?.toLong()
}

enum class PlanningProblem { OFFLINE, GUEST_LIMIT }

data class BudgetsUiState(
    val loading: Boolean = true,
    val guest: Boolean = true,
    val budgets: List<BudgetProgress> = emptyList(),
    val categories: List<Category> = emptyList(),
    val editor: BudgetEditor? = null,
    val busy: Boolean = false,
    val problem: PlanningProblem? = null,
    val serverMessage: String? = null,
)

@HiltViewModel
class BudgetsViewModel @Inject constructor(
    private val budgets: BudgetRepository,
    categories: CategoryRepository,
    accountMode: AccountMode,
) : ViewModel() {
    private val local = MutableStateFlow(BudgetsUiState())

    val uiState: StateFlow<BudgetsUiState> = combine(
        budgets.observeProgress(),
        categories.observe(CategoryType.EXPENSE),
        accountMode.observeGuest(),
        local,
    ) { progress, cats, guest, l ->
        l.copy(loading = false, guest = guest, budgets = progress, categories = cats.filter { !it.archived })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetsUiState())

    init {
        viewModelScope.launch { runCatching { budgets.refresh() } }
    }

    fun add() = local.update { it.copy(editor = BudgetEditor()) }

    fun edit(p: BudgetProgress) = local.update {
        val b = p.budget
        it.copy(
            editor = BudgetEditor(
                b.id, b.categoryId, b.period,
                BigDecimal.valueOf(b.amount).movePointLeft(2).stripTrailingZeros().toPlainString(),
                b.alertThresholdPct,
            ),
        )
    }

    fun change(f: (BudgetEditor) -> BudgetEditor) = local.update { s ->
        s.copy(editor = s.editor?.let(f), serverMessage = null, problem = s.problem.takeIf { it != PlanningProblem.OFFLINE })
    }

    fun close() = local.update { it.copy(editor = null, serverMessage = null, problem = null) }

    fun save() {
        val e = local.value.editor ?: return
        val paise = e.amountPaise ?: return
        act { budgets.save(BudgetDraft(e.id, e.categoryId, e.period, paise, e.alertThresholdPct)) }
    }

    fun delete() {
        val id = local.value.editor?.id ?: return
        act { budgets.delete(id) }
    }

    fun problemShown() = local.update { it.copy(problem = null, serverMessage = null) }

    private fun act(block: suspend () -> Unit) = viewModelScope.launch {
        local.update { it.copy(busy = true) }
        try {
            block()
            local.update { it.copy(busy = false, editor = null) }
        } catch (e: GuestLimitReachedException) {
            local.update { it.copy(busy = false, editor = null, problem = PlanningProblem.GUEST_LIMIT) }
        } catch (e: ApiError.Server) {
            local.update { it.copy(busy = false, serverMessage = e.message) }
        } catch (e: ApiError) {
            local.update { it.copy(busy = false, problem = PlanningProblem.OFFLINE) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Anything else (a bad reply, a local database problem): say so instead of failing silently.
            android.util.Log.e("Budgets", "Saving the budget failed", e)
            local.update { it.copy(busy = false, serverMessage = e.message ?: e.javaClass.simpleName) }
        }
    }
}
