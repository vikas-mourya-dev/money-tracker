package com.vbm.money.tracker.feature.reports

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.designsystem.util.shareBytes
import com.vbm.money.tracker.core.designsystem.util.shareTextFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.vbm.money.tracker.core.designsystem.chart.BarChart
import com.vbm.money.tracker.core.designsystem.chart.BarGroup
import com.vbm.money.tracker.core.designsystem.chart.DonutChart
import com.vbm.money.tracker.core.designsystem.chart.ShareBar
import com.vbm.money.tracker.core.designsystem.component.AmountText
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.CategoryShareRow
import com.vbm.money.tracker.core.designsystem.component.EmptyState
import com.vbm.money.tracker.core.designsystem.component.InfoBanner
import com.vbm.money.tracker.core.designsystem.component.PeriodSwitcher
import com.vbm.money.tracker.core.designsystem.component.SectionCard
import com.vbm.money.tracker.core.designsystem.component.categorySlices
import com.vbm.money.tracker.core.designsystem.component.describeShares
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.CategoryShare
import com.vbm.money.tracker.core.model.DateSpan
import com.vbm.money.tracker.core.model.ReportPeriod
import com.vbm.money.tracker.core.model.SourceFlow
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ReportsScreen(modifier: Modifier = Modifier, viewModel: ReportsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.feature_reports_share_title)
    val labels = pdfLabels(state?.span)
    LaunchedEffect(viewModel, labels) {
        viewModel.exportEvents.collect { export ->
            when (export) {
                is CsvExport -> shareTextFile(context, export.fileName, export.content, "text/csv", shareTitle)
                is PdfExport -> {
                    val bytes = withContext(Dispatchers.Default) { ReportPdf.write(export.report, export.lines, labels) }
                    shareBytes(context, export.fileName, bytes, "application/pdf", shareTitle)
                }
            }
        }
    }
    state?.let {
        ReportsContent(
            state = it,
            onPeriod = viewModel::setPeriod,
            onCustomSpan = viewModel::setCustomSpan,
            onPrevious = viewModel::previous,
            onNext = viewModel::next,
            onTab = viewModel::setTab,
            onExport = viewModel::export,
            modifier = modifier,
        )
    }
}

@Composable
private fun pdfLabels(span: DateSpan?): PdfLabels {
    val page = stringResource(R.string.feature_reports_pdf_page)
    return PdfLabels(
        title = stringResource(R.string.feature_reports_pdf_title),
        period = span?.let { spanLabel(it) }.orEmpty(),
        income = stringResource(R.string.feature_reports_income),
        spending = stringResource(R.string.feature_reports_pdf_spending),
        net = stringResource(R.string.feature_reports_net),
        byCategory = stringResource(R.string.feature_reports_pdf_by_category),
        bySource = stringResource(R.string.feature_reports_pdf_by_source),
        transactions = stringResource(R.string.feature_reports_pdf_transactions),
        moneyIn = stringResource(R.string.feature_reports_pdf_in),
        moneyOut = stringResource(R.string.feature_reports_pdf_out),
        page = { n -> page.format(n) },
        uncategorised = stringResource(R.string.feature_reports_pdf_uncategorised),
    )
}

private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val monthYear = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

internal fun spanLabel(span: DateSpan): String = when {
    span.isWholeYear -> span.start.year.toString()
    span.isWholeMonth -> span.start.format(monthYear)
    span.start.year == span.end.year -> "${span.start.format(dayMonth)} – ${span.end.format(dayMonthYear)}"
    else -> "${span.start.format(dayMonthYear)} – ${span.end.format(dayMonthYear)}"
}

@Composable
internal fun ReportsContent(
    state: ReportsUiState,
    onPeriod: (ReportPeriod) -> Unit,
    onCustomSpan: (DateSpan) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTab: (ReportTab) -> Unit,
    onExport: (ExportFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickingDates by rememberSaveable { mutableStateOf(false) }
    val report = state.report
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.feature_reports_title),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f).padding(horizontal = Spacing.xs).semantics { heading() },
                )
                Box {
                    var menu by remember { mutableStateOf(false) }
                    IconButton(onClick = { menu = true }, enabled = report.transactionCount > 0) {
                        ScribbleIcon(ScribbleIcons.Share, contentDescription = stringResource(R.string.feature_reports_export))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.feature_reports_export_pdf)) },
                            onClick = { menu = false; onExport(ExportFormat.PDF) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.feature_reports_export_csv)) },
                            onClick = { menu = false; onExport(ExportFormat.CSV) },
                        )
                    }
                }
            }
        }
        item {
            PeriodPicker(state.period) { period ->
                if (period == ReportPeriod.CUSTOM) pickingDates = true else onPeriod(period)
            }
        }
        item {
            if (state.period == ReportPeriod.CUSTOM) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { pickingDates = true }) {
                        ScribbleIcon(ScribbleIcons.Calendar, contentDescription = null, size = 18.dp)
                        Text(spanLabel(state.span), modifier = Modifier.padding(start = Spacing.sm))
                    }
                }
            } else {
                PeriodSwitcher(
                    label = spanLabel(state.span),
                    onPrevious = onPrevious,
                    onNext = onNext,
                    canGoBack = state.canGoBack,
                    canGoForward = state.canGoForward,
                    previousLabel = stringResource(R.string.feature_reports_previous),
                    nextLabel = stringResource(R.string.feature_reports_next),
                )
            }
        }
        if (report.limitedForGuest && state.earliestAllowed != null) {
            item {
                InfoBanner(stringResource(R.string.feature_reports_guest_window, state.earliestAllowed.format(dayMonthYear)))
            }
        }
        if (report.transactionCount == 0) {
            item {
                EmptyState(
                    glyph = ScribbleIcons.Reports,
                    title = stringResource(R.string.feature_reports_empty_title),
                    message = stringResource(R.string.feature_reports_empty_message),
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xl),
                )
            }
        } else {
            item { TotalsCard(state) }
            item { FlowCard(state) }
            item {
                val tabs = ReportTab.entries
                PrimaryScrollableTabRow(selectedTabIndex = tabs.indexOf(state.tab), edgePadding = 0.dp, minTabWidth = 72.dp) {
                    tabs.forEach { tab ->
                        Tab(
                            selected = tab == state.tab,
                            onClick = { onTab(tab) },
                            text = { Text(tab.label(), maxLines = 1) },
                        )
                    }
                }
            }
            item {
                AnimatedContent(state.tab, label = "report tab") { tab ->
                    when (tab) {
                        ReportTab.SPENDING -> CategoriesBlock(
                            report.expenseByCategory,
                            report.totals.expense,
                            stringResource(R.string.feature_reports_no_spending),
                        )
                        ReportTab.INCOME -> CategoriesBlock(
                            report.incomeByCategory,
                            report.totals.income,
                            stringResource(R.string.feature_reports_no_income),
                        )
                        ReportTab.SOURCES -> SourcesBlock(report.bySource)
                        ReportTab.TREND -> TrendBlock(state)
                    }
                }
            }
        }
        if (!state.lending.isEmpty || state.debtTotals.owedToYou > 0 || state.debtTotals.youOwe > 0) {
            item(key = "lending") { LendingCard(state) }
        }
    }

    if (pickingDates) {
        CustomRangeDialog(
            initial = state.span,
            earliest = state.earliestAllowed,
            today = state.today,
            onDismiss = { pickingDates = false },
            onConfirm = {
                pickingDates = false
                onCustomSpan(it)
            },
        )
    }
}

@Composable
private fun ReportTab.label() = stringResource(
    when (this) {
        ReportTab.SPENDING -> R.string.feature_reports_tab_spending
        ReportTab.INCOME -> R.string.feature_reports_tab_income
        ReportTab.SOURCES -> R.string.feature_reports_tab_sources
        ReportTab.TREND -> R.string.feature_reports_tab_trend
    },
)

@Composable
private fun PeriodPicker(selected: ReportPeriod, onPick: (ReportPeriod) -> Unit) {
    val options = ReportPeriod.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, period ->
            SegmentedButton(
                selected = period == selected,
                onClick = { onPick(period) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                label = {
                    Text(
                        stringResource(
                            when (period) {
                                ReportPeriod.WEEK -> R.string.feature_reports_week
                                ReportPeriod.MONTH -> R.string.feature_reports_month
                                ReportPeriod.YEAR -> R.string.feature_reports_year
                                ReportPeriod.CUSTOM -> R.string.feature_reports_custom
                            },
                        ),
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomRangeDialog(
    initial: DateSpan,
    earliest: java.time.LocalDate?,
    today: java.time.LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (DateSpan) -> Unit,
) {
    fun java.time.LocalDate.utcMillis() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    fun Long.date() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
    val minMillis = earliest?.utcMillis()
    val maxMillis = today.utcMillis()
    val picker = rememberDateRangePickerState(
        initialSelectedStartDateMillis = maxOf(initial.start.utcMillis(), minMillis ?: Long.MIN_VALUE),
        initialSelectedEndDateMillis = minOf(initial.end.utcMillis(), maxMillis),
        yearRange = (earliest?.year ?: (today.year - 20))..today.year,
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                utcTimeMillis <= maxMillis && (minMillis == null || utcTimeMillis >= minMillis)
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = picker.selectedStartDateMillis != null,
                onClick = {
                    val start = picker.selectedStartDateMillis?.date() ?: return@TextButton
                    val end = picker.selectedEndDateMillis?.date() ?: start
                    onConfirm(DateSpan(start, end))
                },
            ) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    ) {
        DateRangePicker(
            state = picker,
            title = { Text(stringResource(R.string.feature_reports_pick_dates), Modifier.padding(start = 24.dp, top = 16.dp)) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TotalsCard(state: ReportsUiState) {
    val totals = state.report.totals
    val net = state.report.net
    SectionCard(title = null) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Figure(stringResource(R.string.feature_reports_income), totals.income, MoneyTheme.money.income, Modifier.weight(1f))
            Figure(stringResource(R.string.feature_reports_spent), totals.expense, MoneyTheme.money.expense, Modifier.weight(1f))
            Figure(
                stringResource(R.string.feature_reports_net),
                net,
                if (net < 0) MoneyTheme.money.expense else MaterialTheme.colorScheme.onSurface,
                Modifier.weight(1f),
            )
        }
    }
}

/** Lent and borrowed: not income or spending, so it has its own section. */
@Composable
private fun LendingCard(state: ReportsUiState) {
    val l = state.lending
    SectionCard(title = stringResource(R.string.feature_reports_lending)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Figure(stringResource(R.string.feature_reports_lent), l.lent, MoneyTheme.money.transfer, Modifier.weight(1f))
            Figure(stringResource(R.string.feature_reports_got_back), l.gotBack, MoneyTheme.money.income, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Figure(stringResource(R.string.feature_reports_borrowed), l.borrowed, MoneyTheme.money.transfer, Modifier.weight(1f))
            Figure(stringResource(R.string.feature_reports_paid_back), l.paidBack, MoneyTheme.money.expense, Modifier.weight(1f))
        }
        Text(
            stringResource(R.string.feature_reports_lending_open, formatMoney(state.debtTotals.owedToYou), formatMoney(state.debtTotals.youOwe)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Figure(label: String, amount: Long, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AmountText(amount, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

@Composable
private fun FlowCard(state: ReportsUiState) {
    val totals = state.report.totals
    val colors = listOf(MoneyTheme.money.income, MoneyTheme.money.expense)
    SectionCard(title = stringResource(R.string.feature_reports_flow)) {
        BarChart(
            groups = state.bars.map { BarGroup(it.label, listOf(it.income, it.expense)) },
            colors = colors,
            description = stringResource(
                R.string.feature_reports_flow_chart,
                formatMoney(totals.income),
                formatMoney(totals.expense),
                spanLabel(state.span),
            ),
            highlight = state.bars.indexOfFirst { it.isCurrent }.takeIf { it >= 0 },
        )
        Legend(
            listOf(
                stringResource(R.string.feature_reports_income) to colors[0],
                stringResource(R.string.feature_reports_spent) to colors[1],
            ),
        )
    }
}

@Composable
private fun Legend(entries: List<Pair<String, Color>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        entries.forEach { (label, color) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Surface(color = color, shape = CircleShape, modifier = Modifier.size(10.dp)) {}
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CategoriesBlock(shares: List<CategoryShare>, total: Long, emptyText: String) {
    SectionCard(title = null) {
        if (shares.isEmpty()) {
            Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DonutChart(
                slices = categorySlices(shares, stringResource(R.string.feature_reports_other)),
                description = stringResource(R.string.feature_reports_category_chart, describeShares(shares, total)),
                size = 148.dp,
                thickness = 18.dp,
            ) { AmountText(total, style = MaterialTheme.typography.titleSmall) }
        }
        shares.forEach { share ->
            CategoryShareRow(share, total, pluralStringResource(R.plurals.feature_reports_entries, share.count, share.count))
        }
    }
}

@Composable
private fun SourcesBlock(flows: List<SourceFlow>) {
    SectionCard(title = null) {
        if (flows.isEmpty()) {
            Text(
                stringResource(R.string.feature_reports_no_sources),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }
        val biggest = flows.maxOf { maxOf(it.inflow, it.outflow) }.coerceAtLeast(1L)
        flows.forEach { flow ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                CategoryIcon(null, flow.color, size = 36.dp, glyph = flow.type.glyph())
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Row {
                        Text(flow.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1)
                        AmountText(
                            flow.net,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (flow.net < 0) MoneyTheme.money.expense else MoneyTheme.money.income,
                        )
                    }
                    ShareBar(flow.inflow.toFloat() / biggest, MoneyTheme.money.income)
                    ShareBar(flow.outflow.toFloat() / biggest, MoneyTheme.money.expense)
                    Row {
                        Text(
                            stringResource(R.string.feature_reports_in, formatMoney(flow.inflow)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            stringResource(R.string.feature_reports_out, formatMoney(flow.outflow)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun AccountType.glyph() = when (this) {
    AccountType.CASH -> ScribbleIcons.Cash
    AccountType.BANK, AccountType.LOAN -> ScribbleIcons.Bank
    AccountType.CARD -> ScribbleIcons.Card
    AccountType.WALLET -> ScribbleIcons.Wallet
    AccountType.INVESTMENT -> ScribbleIcons.Investment
}

@Composable
private fun TrendBlock(state: ReportsUiState) {
    val trend = state.trend
    val colors = listOf(MoneyTheme.money.income, MoneyTheme.money.expense)
    val withData = trend.filter { it.income > 0 || it.expense > 0 }
    SectionCard(title = null) {
        BarChart(
            groups = trend.map {
                BarGroup(it.month.month.getDisplayName(java.time.format.TextStyle.NARROW, Locale.ENGLISH), listOf(it.income, it.expense))
            },
            colors = colors,
            description = stringResource(R.string.feature_reports_trend_chart),
            highlight = trend.lastIndex,
        )
        Legend(
            listOf(
                stringResource(R.string.feature_reports_income) to colors[0],
                stringResource(R.string.feature_reports_spent) to colors[1],
            ),
        )
        if (withData.isNotEmpty()) {
            Text(
                stringResource(
                    R.string.feature_reports_trend_average,
                    formatMoney(withData.sumOf { it.income } / withData.size),
                    formatMoney(withData.sumOf { it.expense } / withData.size),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trend.asReversed().filter { it.income > 0 || it.expense > 0 }.forEach { m ->
            Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Text(m.month.format(monthYear), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                AmountText(m.income, style = MaterialTheme.typography.bodyMedium, color = MoneyTheme.money.income)
                Text("  ·  ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                AmountText(m.expense, style = MaterialTheme.typography.bodyMedium, color = MoneyTheme.money.expense)
            }
        }
    }
}

