package com.vbm.money.tracker.feature.planning

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.vbm.money.tracker.core.designsystem.component.MoneyFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.designsystem.component.BudgetBar
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.budgetColor
import com.vbm.money.tracker.core.designsystem.component.EmptyState
import com.vbm.money.tracker.core.designsystem.component.GuestLimitDialog
import com.vbm.money.tracker.core.designsystem.component.InfoBanner
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.BudgetPeriod
import com.vbm.money.tracker.core.model.BudgetProgress
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun BudgetsScreen(onBack: () -> Unit, onSignIn: () -> Unit, viewModel: BudgetsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BudgetsContent(
        state = state,
        actions = BudgetActions(
            onBack = onBack,
            onSignIn = onSignIn,
            onAdd = viewModel::add,
            onEdit = viewModel::edit,
            onChange = viewModel::change,
            onSave = viewModel::save,
            onDelete = viewModel::delete,
            onClose = viewModel::close,
            onProblemShown = viewModel::problemShown,
        ),
    )
}

data class BudgetActions(
    val onBack: () -> Unit = {},
    val onSignIn: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onEdit: (BudgetProgress) -> Unit = {},
    val onChange: ((BudgetEditor) -> BudgetEditor) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onProblemShown: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BudgetsContent(state: BudgetsUiState, actions: BudgetActions) {
    val snackbar = remember { SnackbarHostState() }
    val offline = stringResource(R.string.feature_planning_offline)
    LaunchedEffect(state.problem, state.serverMessage, state.editor == null) {
        val text = state.serverMessage ?: offline.takeIf { state.problem == PlanningProblem.OFFLINE }
        // While the budget form is open, it shows the problem itself.
        if (text != null && state.editor == null) {
            snackbar.showSnackbar(text)
            actions.onProblemShown()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_planning_budgets)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) { ScribbleIcon(ScribbleIcons.Back, stringResource(R.string.feature_planning_back)) }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = actions.onAdd,
                icon = { ScribbleIcon(ScribbleIcons.Add, null) },
                text = { Text(stringResource(R.string.feature_planning_add_budget)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.md, Spacing.sm, Spacing.md, 96.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            if (state.guest) item(key = "guest") { InfoBanner(stringResource(R.string.feature_planning_budgets_guest)) }
            if (!state.loading && state.budgets.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        ScribbleIcons.Investment,
                        stringResource(R.string.feature_planning_budgets_empty_title),
                        stringResource(R.string.feature_planning_budgets_empty),
                    )
                }
            }
            items(state.budgets, key = { it.budget.id }) { p -> BudgetCard(p, onClick = { actions.onEdit(p) }) }
        }
    }
    state.editor?.let { BudgetEditorSheet(it, state, actions) }
    if (state.problem == PlanningProblem.GUEST_LIMIT) {
        GuestLimitDialog(
            title = stringResource(R.string.feature_planning_limit_title),
            message = stringResource(R.string.feature_planning_limit_message),
            dismissLabel = stringResource(R.string.feature_planning_ok),
            onDismiss = actions.onProblemShown,
        )
    }
}

/** One budget: name, period, a bar that fills as money is spent, and what is left. */
@Composable
fun BudgetCard(p: BudgetProgress, onClick: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    val b = p.budget
    val name = b.categoryName ?: stringResource(R.string.feature_planning_all_spending)
    val color = budgetColor(p)
    val content: @Composable () -> Unit = {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryIcon(b.categoryIcon ?: "investment", b.categoryColor, size = 40.dp)
                Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                    Text(name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.feature_planning_period_span, stringResource(b.period.current), p.periodStart.short(), p.periodEnd.short()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(stringResource(R.string.feature_planning_percent, p.percentUsed), style = MaterialTheme.typography.titleMedium, color = color)
            }
            val described = stringResource(R.string.feature_planning_spent_of, formatMoney(p.spent), formatMoney(b.amount))
            BudgetBar(p, described)
            Row {
                Text(described, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (p.exceeded) {
                        stringResource(R.string.feature_planning_over, formatMoney(-p.remaining))
                    } else {
                        stringResource(R.string.feature_planning_left, formatMoney(p.remaining))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (p.exceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    if (onClick != null) {
        Card(onClick = onClick, colors = colors, modifier = modifier.fillMaxWidth()) { content() }
    } else {
        Card(colors = colors, modifier = modifier.fillMaxWidth()) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetEditorSheet(editor: BudgetEditor, state: BudgetsUiState, actions: BudgetActions) {
    ModalBottomSheet(onDismissRequest = actions.onClose) {
        Column(
            // Scrolls and sits above the keyboard, so Save is always reachable while typing the amount.
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg)
                .navigationBarsPadding().imePadding().padding(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(if (editor.id == null) R.string.feature_planning_add_budget else R.string.feature_planning_edit_budget),
                style = MaterialTheme.typography.titleLarge,
            )
            val allSpending = stringResource(R.string.feature_planning_all_spending)
            val chosen = state.categories.firstOrNull { it.id == editor.categoryId }?.name ?: allSpending
            SelectField(
                label = stringResource(R.string.feature_planning_budget_category),
                shown = chosen,
                enabled = !state.guest,
                options = listOf(SelectOption<java.util.UUID?>(null, allSpending)) + state.categories.filter { it.parentId == null }.map { c ->
                    SelectOption<java.util.UUID?>(c.id, c.name) { CategoryIcon(c.icon, c.color, size = 28.dp) }
                },
                onPick = { id -> actions.onChange { it.copy(categoryId = id) } },
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                BudgetPeriod.entries.forEachIndexed { i, period ->
                    SegmentedButton(
                        selected = editor.period == period,
                        onClick = { actions.onChange { it.copy(period = period) } },
                        shape = SegmentedButtonDefaults.itemShape(i, BudgetPeriod.entries.size),
                    ) { Text(stringResource(period.label)) }
                }
            }
            OutlinedTextField(
                value = editor.amount,
                onValueChange = { v -> actions.onChange { it.copy(amount = v.filter { c -> c.isDigit() || c == '.' }.take(13)) } },
                label = { Text(stringResource(R.string.feature_planning_budget_amount)) },
                prefix = { Text(MoneyFormat.symbol) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.feature_planning_budget_alert, editor.alertThresholdPct), style = MaterialTheme.typography.labelLarge)
            Slider(
                value = editor.alertThresholdPct.toFloat(),
                onValueChange = { v -> actions.onChange { it.copy(alertThresholdPct = v.toInt()) } },
                valueRange = 50f..100f,
                steps = 9,
            )
            // The page's snackbar sits behind this sheet, so a failed save is shown here.
            val failure = state.serverMessage
                ?: stringResource(R.string.feature_planning_offline).takeIf { state.problem == PlanningProblem.OFFLINE }
            if (failure != null) {
                Text(failure, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (editor.id != null) {
                    TextButton(onClick = actions.onDelete, enabled = !state.busy) {
                        Text(stringResource(R.string.feature_planning_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                Button(onClick = actions.onSave, enabled = !state.busy && editor.amountPaise != null, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_planning_save))
                }
            }
        }
    }
}

internal val BudgetPeriod.label: Int
    get() = when (this) {
        BudgetPeriod.WEEKLY -> R.string.feature_planning_period_weekly
        BudgetPeriod.MONTHLY -> R.string.feature_planning_period_monthly
        BudgetPeriod.YEARLY -> R.string.feature_planning_period_yearly
    }

private val BudgetPeriod.current: Int
    get() = when (this) {
        BudgetPeriod.WEEKLY -> R.string.feature_planning_this_week
        BudgetPeriod.MONTHLY -> R.string.feature_planning_this_month
        BudgetPeriod.YEARLY -> R.string.feature_planning_this_year
    }

private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

internal fun LocalDate.short(): String = format(dayMonth)
