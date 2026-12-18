package com.vbm.money.tracker.feature.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.data.Insight
import com.vbm.money.tracker.core.designsystem.chart.BarChart
import com.vbm.money.tracker.core.designsystem.chart.BarGroup
import com.vbm.money.tracker.core.designsystem.chart.DonutChart
import com.vbm.money.tracker.core.designsystem.component.AmountText
import com.vbm.money.tracker.core.designsystem.component.BudgetBar
import com.vbm.money.tracker.core.designsystem.component.budgetColor
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import com.vbm.money.tracker.core.model.BudgetProgress
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.core.model.DebtDirection
import com.vbm.money.tracker.core.model.UpcomingPayment
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.CategoryShareRow
import com.vbm.money.tracker.core.designsystem.component.EmptyState
import com.vbm.money.tracker.core.designsystem.component.PeriodSwitcher
import com.vbm.money.tracker.core.designsystem.component.SectionCard
import com.vbm.money.tracker.core.designsystem.component.categorySlices
import com.vbm.money.tracker.core.designsystem.component.describeShares
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun DashboardScreen(
    onAdd: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenRecurring: () -> Unit,
    onOpenDebts: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state?.let {
        DashboardContent(
            state = it,
            onPrevious = viewModel::previousMonth,
            onNext = viewModel::nextMonth,
            onAdd = onAdd,
            onOpenReports = onOpenReports,
            onOpenBudgets = onOpenBudgets,
            onOpenRecurring = onOpenRecurring,
            onOpenDebts = onOpenDebts,
            modifier = modifier,
        )
    }
}

@Composable
private fun BudgetsCard(budgets: List<BudgetProgress>, onOpen: () -> Unit) {
    SectionCard(
        title = stringResource(R.string.feature_dashboard_budgets),
        trailing = { TextButton(onClick = onOpen) { Text(stringResource(R.string.feature_dashboard_see_all)) } },
    ) {
        budgets.take(3).forEach { p ->
            val name = p.budget.categoryName ?: stringResource(R.string.feature_dashboard_all_spending)
            val spentOf = stringResource(R.string.feature_dashboard_spent_of, formatMoney(p.spent), formatMoney(p.budget.amount))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row {
                    Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(
                        stringResource(R.string.feature_dashboard_percent, p.percentUsed),
                        style = MaterialTheme.typography.titleSmall,
                        color = budgetColor(p),
                    )
                }
                BudgetBar(p, "$name: $spentOf", height = 8.dp)
                Text(spentOf, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun UpcomingCard(upcoming: List<UpcomingPayment>, onOpen: () -> Unit) {
    SectionCard(
        title = stringResource(R.string.feature_dashboard_upcoming),
        trailing = { TextButton(onClick = onOpen) { Text(stringResource(R.string.feature_dashboard_see_all)) } },
    ) {
        upcoming.take(4).forEach { u ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(u.payee ?: stringResource(R.string.feature_dashboard_recurring_payment), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        u.runAt.atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(dayFormat),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AmountText(
                    if (u.type == TransactionType.EXPENSE) -u.amount else u.amount,
                    color = if (u.type == TransactionType.EXPENSE) MoneyTheme.money.expense else MoneyTheme.money.income,
                )
            }
        }
    }
}

/** Lent and borrowed, kept apart from spending and income. */
@Composable
private fun DebtsCard(state: DashboardUiState, onOpen: () -> Unit) {
    SectionCard(
        title = stringResource(R.string.feature_dashboard_debts),
        trailing = { TextButton(onClick = onOpen) { Text(stringResource(R.string.feature_dashboard_see_all)) } },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Figure(stringResource(R.string.feature_dashboard_owed_to_you), state.debtTotals.owedToYou, MoneyTheme.money.income, Modifier.weight(1f))
            Figure(stringResource(R.string.feature_dashboard_you_owe), state.debtTotals.youOwe, MoneyTheme.money.expense, Modifier.weight(1f))
        }
        state.openDebts.take(3).forEach { d ->
            val lent = d.direction == DebtDirection.LENT
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(d.person, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(if (lent) R.string.feature_dashboard_owes_you else R.string.feature_dashboard_you_owe_them),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AmountText(d.outstanding, color = if (lent) MoneyTheme.money.income else MoneyTheme.money.expense)
            }
        }
    }
}

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val dayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

@Composable
internal fun DashboardContent(
    state: DashboardUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onAdd: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenBudgets: () -> Unit = {},
    onOpenRecurring: () -> Unit = {},
    onOpenDebts: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val report = state.report
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.md, end = Spacing.md, top = Spacing.md, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            Text(
                stringResource(R.string.feature_dashboard_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = Spacing.xs).semantics { heading() },
            )
        }
        item { NetWorthCard(state.netWorth, state.accounts) }
        if (state.budgets.isNotEmpty()) item(key = "budgets") { BudgetsCard(state.budgets, onOpenBudgets) }
        if (state.upcoming.isNotEmpty()) item(key = "upcoming") { UpcomingCard(state.upcoming, onOpenRecurring) }
        if (state.openDebts.isNotEmpty()) item(key = "debts") { DebtsCard(state, onOpenDebts) }
        item {
            PeriodSwitcher(
                label = state.month.format(monthFormat),
                onPrevious = onPrevious,
                onNext = onNext,
                canGoBack = state.canGoBack,
                canGoForward = state.canGoForward,
                previousLabel = stringResource(R.string.feature_dashboard_previous_month),
                nextLabel = stringResource(R.string.feature_dashboard_next_month),
            )
        }
        if (report.transactionCount == 0) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    EmptyState(
                        glyph = ScribbleIcons.Dashboard,
                        title = stringResource(R.string.feature_dashboard_empty_title),
                        message = stringResource(R.string.feature_dashboard_empty_message),
                    )
                    Button(onClick = onAdd) { Text(stringResource(R.string.feature_dashboard_add_first)) }
                }
            }
            return@LazyColumn
        }
        item { MonthSummaryCard(state) }
        if (report.expenseByCategory.isNotEmpty()) item { WhereItWentCard(state) }
        item { DailySpendingCard(state) }
        if (state.insights.isNotEmpty()) item { InsightsCard(state.insights) }
        item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(onClick = onOpenReports) { Text(stringResource(R.string.feature_dashboard_see_reports)) }
            }
        }
    }
}

@Composable
private fun NetWorthCard(netWorth: Long, accounts: List<Account>) {
    SectionCard(title = null) {
        Text(
            stringResource(R.string.feature_dashboard_net_worth),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountText(
            netWorth,
            style = MaterialTheme.typography.displaySmall,
            color = if (netWorth < 0) MoneyTheme.money.expense else Color.Unspecified,
        )
        if (accounts.isNotEmpty()) {
            Text(
                pluralStringResource(R.plurals.feature_dashboard_across_sources, accounts.size, accounts.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(accounts, key = { it.id }) { SourceChip(it) }
            }
        }
    }
}

@Composable
private fun SourceChip(account: Account) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            CategoryIcon(account.icon, account.color, size = 32.dp, glyph = account.type.glyph())
            Column(Modifier.width(IntrinsicWidthLimit)) {
                Text(account.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                AmountText(
                    account.currentBalance,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (account.currentBalance < 0) MoneyTheme.money.expense else Color.Unspecified,
                )
            }
        }
    }
}

private val IntrinsicWidthLimit = 112.dp

private fun AccountType.glyph() = when (this) {
    AccountType.CASH -> ScribbleIcons.Cash
    AccountType.BANK, AccountType.LOAN -> ScribbleIcons.Bank
    AccountType.CARD -> ScribbleIcons.Card
    AccountType.WALLET -> ScribbleIcons.Wallet
    AccountType.INVESTMENT -> ScribbleIcons.Investment
}

@Composable
private fun MonthSummaryCard(state: DashboardUiState) {
    val report = state.report
    SectionCard(title = null) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Figure(stringResource(R.string.feature_dashboard_income), report.totals.income, MoneyTheme.money.income, Modifier.weight(1f))
            Figure(stringResource(R.string.feature_dashboard_spent), report.totals.expense, MoneyTheme.money.expense, Modifier.weight(1f))
            Figure(
                stringResource(R.string.feature_dashboard_net),
                report.net,
                if (report.net < 0) MoneyTheme.money.expense else MaterialTheme.colorScheme.onSurface,
                Modifier.weight(1f),
            )
        }
        val rate = report.savingsRatePercent
        val prev = report.previousTotals.expense
        val lines = buildList {
            when {
                rate != null && rate >= 0 -> add(stringResource(R.string.feature_dashboard_saved, rate))
                rate != null -> add(stringResource(R.string.feature_dashboard_overspent))
            }
            if (prev > 0) {
                val change = (((report.totals.expense - prev) * 100) / prev).toInt()
                if (change > 0) add(stringResource(R.string.feature_dashboard_vs_last_month_up, change))
                if (change < 0) add(stringResource(R.string.feature_dashboard_vs_last_month_down, -change))
            }
        }
        if (lines.isNotEmpty()) {
            Text(
                lines.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
private fun WhereItWentCard(state: DashboardUiState) {
    val report = state.report
    val shares = report.expenseByCategory
    val total = report.totals.expense
    val slices = categorySlices(shares, stringResource(R.string.feature_dashboard_other))
    SectionCard(title = stringResource(R.string.feature_dashboard_where_it_went)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            DonutChart(
                slices = slices,
                description = stringResource(R.string.feature_dashboard_spend_chart, describeShares(shares, total)),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AmountText(total, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.feature_dashboard_spent_total),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        shares.take(5).forEach { share ->
            CategoryShareRow(
                share,
                total,
                pluralStringResource(R.plurals.feature_dashboard_entries, share.count, share.count),
            )
        }
    }
}

@Composable
private fun DailySpendingCard(state: DashboardUiState) {
    val report = state.report
    val days = report.daily
    val elapsed = days.filter { !it.date.isAfter(state.today) }
    val average = if (elapsed.isEmpty()) 0L else elapsed.sumOf { it.expense } / elapsed.size
    val peak = days.maxByOrNull { it.expense }
    val todayIndex = days.indexOfFirst { it.date == state.today }.takeIf { it >= 0 }
    val monthName = state.month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    SectionCard(title = stringResource(R.string.feature_dashboard_daily)) {
        BarChart(
            groups = days.map { BarGroup(it.date.dayOfMonth.toString(), listOf(it.expense)) },
            colors = listOf(MoneyTheme.money.expense),
            description = stringResource(
                R.string.feature_dashboard_daily_chart,
                monthName,
                formatMoney(peak?.expense ?: 0),
                peak?.date?.format(dayFormat) ?: "",
                formatMoney(average),
            ),
            highlight = todayIndex,
            average = average,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Box(Modifier.size(width = 14.dp, height = 2.dp).padding(0.dp)) {
                Surface(color = MoneyTheme.money.expense.copy(alpha = 0.6f), modifier = Modifier.fillMaxSize()) {}
            }
            Text(
                stringResource(R.string.feature_dashboard_average, formatMoney(average)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InsightsCard(insights: List<Insight>) {
    SectionCard(title = stringResource(R.string.feature_dashboard_insights)) {
        insights.forEach { insight ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                InsightIcon(insight)
                Text(insightText(insight), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun InsightIcon(insight: Insight) {
    when (insight) {
        is Insight.CategoryChange -> CategoryIcon(insight.icon, insight.color, size = 36.dp)
        is Insight.TopCategory -> CategoryIcon(insight.icon, insight.color, size = 36.dp)
        is Insight.SpendingChange -> {
            val up = insight.percent > 0
            CategoryIcon(
                null,
                null,
                size = 36.dp,
                glyph = if (up) ScribbleIcons.TrendUp else ScribbleIcons.TrendDown,
            )
        }
        is Insight.NoSpendDays -> CategoryIcon(null, null, size = 36.dp, glyph = ScribbleIcons.Calendar)
        is Insight.DailyPace -> CategoryIcon(null, null, size = 36.dp, glyph = ScribbleIcons.Idea)
    }
}

@Composable
internal fun insightText(insight: Insight): String = when (insight) {
    is Insight.CategoryChange ->
        if (insight.percent > 0) {
            stringResource(R.string.feature_dashboard_insight_category_up, insight.category, insight.percent)
        } else {
            stringResource(R.string.feature_dashboard_insight_category_down, insight.category, -insight.percent)
        }
    is Insight.SpendingChange ->
        if (insight.percent > 0) {
            stringResource(R.string.feature_dashboard_insight_spending_up, insight.percent)
        } else {
            stringResource(R.string.feature_dashboard_insight_spending_down, -insight.percent)
        }
    is Insight.TopCategory -> stringResource(R.string.feature_dashboard_insight_top, insight.category, insight.sharePercent)
    is Insight.NoSpendDays -> stringResource(R.string.feature_dashboard_insight_no_spend, insight.days)
    is Insight.DailyPace ->
        insight.projected?.let {
            stringResource(R.string.feature_dashboard_insight_pace_projected, formatMoney(insight.averagePerDay), formatMoney(it))
        } ?: stringResource(R.string.feature_dashboard_insight_pace, formatMoney(insight.averagePerDay))
}

