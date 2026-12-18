package com.vbm.money.tracker.feature.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.ReportRepository
import com.vbm.money.tracker.core.model.DateSpan
import com.vbm.money.tracker.core.model.DayTotals
import com.vbm.money.tracker.core.model.MonthTotals
import com.vbm.money.tracker.core.model.Report
import com.vbm.money.tracker.core.model.ReportPeriod
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import com.vbm.money.tracker.core.data.DebtPeriod
import com.vbm.money.tracker.core.data.DebtRepository
import com.vbm.money.tracker.core.data.DebtTotals
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

enum class ReportTab { SPENDING, INCOME, SOURCES, TREND }

/** One bar group on the income vs expense chart: a day for short periods, a month for long ones. */
data class FlowBar(val label: String, val income: Long, val expense: Long, val isCurrent: Boolean)

data class ReportsUiState(
    val period: ReportPeriod,
    val span: DateSpan,
    val tab: ReportTab,
    val report: Report,
    val bars: List<FlowBar>,
    val trend: List<MonthTotals>,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val earliestAllowed: LocalDate?,
    val today: LocalDate,
    /** Lent, borrowed and paid back in the period; kept apart from income and spending. */
    val lending: DebtPeriod = DebtPeriod(),
    val debtTotals: DebtTotals = DebtTotals(0, 0),
)

data class CsvExport(val fileName: String, val content: String)

/** A PDF to draw and share: the report on screen and its transactions. */
data class PdfExport(val fileName: String, val report: com.vbm.money.tracker.core.model.Report, val lines: List<com.vbm.money.tracker.core.model.ExportLine>)

enum class ExportFormat { CSV, PDF }

private data class Selection(val period: ReportPeriod, val span: DateSpan, val tab: ReportTab)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ReportsViewModel @Inject constructor(
    private val reports: ReportRepository,
    private val debts: DebtRepository,
) : ViewModel() {
    private val selection = MutableStateFlow(
        Selection(ReportPeriod.MONTH, DateSpan.month(YearMonth.from(reports.today())), ReportTab.SPENDING),
    )
    private val exports = Channel<Any>(Channel.BUFFERED)

    /** A [CsvExport] or [PdfExport] ready to share; the screen writes the file and opens the share sheet. */
    val exportEvents: Flow<Any> = exports.receiveAsFlow()

    val state: StateFlow<ReportsUiState?> = selection.flatMapLatest { sel ->
        combine(
            reports.observeReport(sel.span),
            reports.observeMonthlyTrend(YearMonth.from(minOf(sel.span.end, reports.today()))),
            reports.observeEarliestAllowed(),
            reports.observeFirstDay(),
        ) { report, trend, earliest, firstDay ->
            val today = reports.today()
            val floor = listOfNotNull(earliest, firstDay).maxOrNull()
            ReportsUiState(
                period = sel.period,
                span = sel.span,
                tab = sel.tab,
                report = report,
                bars = barsFor(report.daily, sel.span, today),
                trend = trend,
                canGoBack = sel.period != ReportPeriod.CUSTOM && floor != null && sel.span.start.isAfter(floor),
                canGoForward = sel.period != ReportPeriod.CUSTOM && sel.span.end.isBefore(today),
                earliestAllowed = earliest,
                today = today,
            )
        }.combine(debts.observePeriod(sel.span.start, sel.span.end)) { s, l -> s.copy(lending = l) }
            .combine(debts.observeTotals()) { s, t -> s.copy(debtTotals = t) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setPeriod(period: ReportPeriod) = selection.update {
        if (period == ReportPeriod.CUSTOM) return@update it.copy(period = period)
        it.copy(period = period, span = spanFor(period, minOf(it.span.end, reports.today())))
    }

    fun setCustomSpan(span: DateSpan) = selection.update { it.copy(period = ReportPeriod.CUSTOM, span = span) }

    fun previous() = selection.update { it.copy(span = it.span.previous()) }

    fun next() = selection.update { it.copy(span = it.span.next()) }

    fun setTab(tab: ReportTab) = selection.update { it.copy(tab = tab) }

    fun export(format: ExportFormat) {
        val span = selection.value.span
        val report = state.value?.report ?: return
        viewModelScope.launch {
            val name = "money-tracker-${span.start}-to-${span.end}"
            exports.send(
                when (format) {
                    ExportFormat.CSV -> CsvExport("$name.csv", reports.exportCsv(span))
                    ExportFormat.PDF -> PdfExport("$name.pdf", report, reports.exportLines(span))
                },
            )
        }
    }

    internal companion object {
        fun spanFor(period: ReportPeriod, anchor: LocalDate): DateSpan = when (period) {
            ReportPeriod.WEEK -> DateSpan.week(anchor)
            ReportPeriod.MONTH -> DateSpan.month(YearMonth.from(anchor))
            ReportPeriod.YEAR -> DateSpan.year(anchor.year)
            ReportPeriod.CUSTOM -> DateSpan(anchor.minusDays(29), anchor)
        }

        /** Daily bars for up to two months, monthly bars beyond that. */
        fun barsFor(days: List<DayTotals>, span: DateSpan, today: LocalDate): List<FlowBar> =
            if (span.days <= 62) {
                days.map {
                    val label = if (span.days <= 7) {
                        it.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)
                    } else {
                        it.date.dayOfMonth.toString()
                    }
                    FlowBar(label, it.income, it.expense, it.date == today)
                }
            } else {
                days.groupBy { YearMonth.from(it.date) }.map { (month, inMonth) ->
                    FlowBar(
                        month.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH),
                        inMonth.sumOf { it.income },
                        inMonth.sumOf { it.expense },
                        month == YearMonth.from(today),
                    )
                }
            }
    }
}
