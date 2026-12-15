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
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val reports: ReportRepository,
    accounts: AccountRepository,
) : ViewModel() {
    private val month = MutableStateFlow(YearMonth.from(reports.today()))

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun previousMonth() = month.update { it.minusMonths(1) }

    fun nextMonth() = month.update { minOf(it.plusMonths(1), YearMonth.from(reports.today())) }
}
