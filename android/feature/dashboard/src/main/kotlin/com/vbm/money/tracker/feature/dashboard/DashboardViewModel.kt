package com.vbm.money.tracker.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.AccountRepository
import com.vbm.money.tracker.core.data.Insight
import com.vbm.money.tracker.core.data.ReportRepository
import com.vbm.money.tracker.core.data.insightsFor
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.DateSpan
import com.vbm.money.tracker.core.model.Report
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import com.vbm.money.tracker.core.data.AccountMode
import com.vbm.money.tracker.core.data.BudgetRepository
import com.vbm.money.tracker.core.data.DebtRepository
import com.vbm.money.tracker.core.data.DebtTotals
import com.vbm.money.tracker.core.model.Debt
import com.vbm.money.tracker.core.data.RecurringRepository
import com.vbm.money.tracker.core.model.BudgetProgress
import com.vbm.money.tracker.core.model.UpcomingPayment
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class DashboardUiState(
    val month: YearMonth,
    val today: LocalDate,
    val netWorth: Long,
    val accounts: List<Account>,
    val report: Report,
    val insights: List<Insight>,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    /** Active budgets, the most used first. */
    val budgets: List<BudgetProgress> = emptyList(),
    /** Recurring payments due in the next week (signed in and online only). */
    val upcoming: List<UpcomingPayment> = emptyList(),
    /** Open loans each way, and the open debts with the most left first. */
    val debtTotals: DebtTotals = DebtTotals(0, 0),
    val openDebts: List<Debt> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val reports: ReportRepository,
    accounts: AccountRepository,
    budgets: BudgetRepository,
    private val recurring: RecurringRepository,
    private val accountMode: AccountMode,
    debts: DebtRepository,
) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.from(reports.today()))
    private val upcoming = MutableStateFlow<List<UpcomingPayment>>(emptyList())

    init {
        viewModelScope.launch {
            if (!accountMode.isGuest()) upcoming.value = runCatching { recurring.upcoming(UPCOMING_DAYS) }.getOrDefault(emptyList())
        }
    }

    val state: StateFlow<DashboardUiState?> = combine(
        month.flatMapLatest { m -> reports.observeReport(DateSpan.month(m)) },
        accounts.observeAccounts(),
        reports.observeEarliestAllowed(),
        reports.observeFirstDay(),
    ) { report, list, earliest, firstDay ->
        val m = YearMonth.from(report.requested.start)
        val today = reports.today()
        val floor = listOfNotNull(earliest, firstDay).maxOrNull()
        DashboardUiState(
            month = m,
            today = today,
            netWorth = list.sumOf { it.currentBalance },
            accounts = list,
            report = report,
            insights = insightsFor(report, today),
            canGoBack = floor != null && m.atDay(1).isAfter(floor),
            canGoForward = m < YearMonth.from(today),
        )
    }.combine(budgets.observeProgress()) { s, b -> s.copy(budgets = b.sortedByDescending { it.percentUsed }) }
        .combine(upcoming) { s, u -> s.copy(upcoming = u) }
        .combine(debts.observeDebts()) { s, d ->
            val open = d.filter { !it.settled && it.outstanding > 0 }
            s.copy(
                debtTotals = DebtTotals(
                    owedToYou = open.filter { it.direction == com.vbm.money.tracker.core.model.DebtDirection.LENT }.sumOf { it.outstanding },
                    youOwe = open.filter { it.direction == com.vbm.money.tracker.core.model.DebtDirection.BORROWED }.sumOf { it.outstanding },
                ),
                openDebts = open.sortedByDescending { it.outstanding },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun previousMonth() = month.update { it.minusMonths(1) }

    fun nextMonth() = month.update { minOf(it.plusMonths(1), YearMonth.from(reports.today())) }

    private companion object {
        const val UPCOMING_DAYS = 7
    }
}
