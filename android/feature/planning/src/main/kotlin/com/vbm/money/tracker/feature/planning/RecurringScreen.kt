package com.vbm.money.tracker.feature.planning

import com.vbm.money.tracker.core.designsystem.component.MoneyFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.designsystem.component.AmountText
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.EmptyState
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.Frequency
import com.vbm.money.tracker.core.model.RecurringRule
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.core.model.UpcomingPayment
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

@Composable
fun RecurringScreen(onBack: () -> Unit, onSignIn: () -> Unit, viewModel: RecurringViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RecurringContent(
        state,
        RecurringActions(
            onBack = onBack, onSignIn = onSignIn, onRetry = { viewModel.load() }, onAdd = viewModel::add,
            onEdit = viewModel::edit, onActive = { r, on -> viewModel.setActive(r, on) }, onChange = viewModel::change,
            onSave = viewModel::save, onDelete = viewModel::delete, onClose = viewModel::close, onProblemShown = viewModel::problemShown,
        ),
    )
}

data class RecurringActions(
    val onBack: () -> Unit = {},
    val onSignIn: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onEdit: (RecurringRule) -> Unit = {},
    val onActive: (RecurringRule, Boolean) -> Unit = { _, _ -> },
    val onChange: ((RecurringEditor) -> RecurringEditor) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onProblemShown: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecurringContent(state: RecurringUiState, actions: RecurringActions, zone: ZoneId = ZoneId.systemDefault()) {
    val snackbar = remember { SnackbarHostState() }
    val offline = stringResource(R.string.feature_planning_offline)
    LaunchedEffect(state.problem, state.serverMessage) {
        val text = state.serverMessage ?: offline.takeIf { state.problem == PlanningProblem.OFFLINE }
        if (text != null) {
            snackbar.showSnackbar(text)
            actions.onProblemShown()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_planning_recurring)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) { ScribbleIcon(ScribbleIcons.Back, stringResource(R.string.feature_planning_back)) }
                },
            )
        },
        floatingActionButton = {
            if (!state.guest && !state.loadFailed) {
                ExtendedFloatingActionButton(
                    onClick = actions.onAdd,
                    icon = { ScribbleIcon(ScribbleIcons.Add, null) },
                    text = { Text(stringResource(R.string.feature_planning_add_recurring)) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (state.guest) {
            Column(Modifier.fillMaxSize().padding(padding), verticalArrangement = Arrangement.Center) {
                EmptyState(
                    ScribbleIcons.Repeat,
                    stringResource(R.string.feature_planning_recurring_guest_title),
                    stringResource(R.string.feature_planning_recurring_guest),
                )
                Button(onClick = actions.onSignIn, modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xl)) {
                    Text(stringResource(R.string.feature_planning_sign_in))
                }
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 96.dp),
        ) {
            if (state.loading || state.busy) item(key = "busy") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            when {
                state.loadFailed -> item(key = "failed") {
                    ListItem(
                        onClick = actions.onRetry,
                        leadingContent = { ScribbleIcon(ScribbleIcons.Info, null) },
                    ) { Text(stringResource(R.string.feature_planning_load_failed)) }
                }
                !state.loading && state.rules.isEmpty() -> item(key = "empty") {
                    EmptyState(
                        ScribbleIcons.Repeat,
                        stringResource(R.string.feature_planning_recurring_empty_title),
                        stringResource(R.string.feature_planning_recurring_empty),
                    )
                }
                else -> {
                    if (state.upcoming.isNotEmpty()) {
                        item(key = "upcoming-title") { Title(stringResource(R.string.feature_planning_upcoming)) }
                        items(state.upcoming.take(6), key = { "u" + it.ruleId + it.runAt }) { UpcomingRow(it, zone) }
                    }
                    item(key = "rules-title") { Title(stringResource(R.string.feature_planning_rules)) }
                    items(state.rules, key = { it.id }) { rule ->
                        RuleRow(rule, state, zone, onClick = { actions.onEdit(rule) }, onActive = { actions.onActive(rule, it) })
                    }
                }
            }
        }
    }
    state.editor?.let { RecurringEditorSheet(it, state, actions) }
}

@Composable
private fun Title(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Spacing.md, top = Spacing.lg, bottom = Spacing.xs),
    )
}

@Composable
private fun UpcomingRow(p: UpcomingPayment, zone: ZoneId) {
    ListItem(
        leadingContent = { ScribbleIcon(ScribbleIcons.Calendar, null) },
        supportingContent = { Text(p.runAt.atZone(zone).toLocalDate().long()) },
        trailingContent = { AmountText(p.amount.signedFor(p.type), color = p.type.color()) },
    ) { Text(p.payee ?: stringResource(p.type.label)) }
}

@Composable
private fun RuleRow(rule: RecurringRule, state: RecurringUiState, zone: ZoneId, onClick: () -> Unit, onActive: (Boolean) -> Unit) {
    val category = (state.expenseCategories + state.incomeCategories).firstOrNull { it.id == rule.categoryId }
    val title = rule.payee ?: category?.name ?: stringResource(rule.type.label)
    val next = rule.nextRunAt?.atZone(zone)?.toLocalDate()
    val pauseLabel = stringResource(R.string.feature_planning_pause, title)
    ListItem(
        onClick = onClick,
        leadingContent = { CategoryIcon(category?.icon ?: "repeat", category?.color, size = 40.dp) },
        supportingContent = {
            Text(
                listOfNotNull(
                    everyText(rule.frequency, rule.interval),
                    if (!rule.active) stringResource(R.string.feature_planning_paused) else next?.let { stringResource(R.string.feature_planning_next, it.long()) },
                ).joinToString(" · "),
            )
        },
        trailingContent = {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                AmountText(rule.amount.signedFor(rule.type), color = rule.type.color())
                Switch(checked = rule.active, onCheckedChange = onActive, modifier = Modifier.semantics { contentDescription = pauseLabel })
            }
        },
    ) { Text(title) }
}

@Composable
private fun everyText(f: Frequency, n: Int): String = when (f) {
    Frequency.DAILY -> pluralStringResource(R.plurals.feature_planning_every_days, n, n)
    Frequency.WEEKLY -> pluralStringResource(R.plurals.feature_planning_every_weeks, n, n)
    Frequency.MONTHLY -> pluralStringResource(R.plurals.feature_planning_every_months, n, n)
    Frequency.YEARLY -> pluralStringResource(R.plurals.feature_planning_every_years, n, n)
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RecurringEditorSheet(editor: RecurringEditor, state: RecurringUiState, actions: RecurringActions) {
    var pickDate by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = actions.onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg)
                .navigationBarsPadding()
                .padding(bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(if (editor.id == null) R.string.feature_planning_add_recurring else R.string.feature_planning_edit_recurring),
                style = MaterialTheme.typography.titleLarge,
            )
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                val types = listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER)
                types.forEachIndexed { i, t ->
                    SegmentedButton(
                        selected = editor.type == t,
                        onClick = { actions.onChange { it.copy(type = t, categoryId = null) } },
                        shape = SegmentedButtonDefaults.itemShape(i, types.size),
                    ) { Text(stringResource(t.label)) }
                }
            }
            OutlinedTextField(
                value = editor.amount,
                onValueChange = { v -> actions.onChange { it.copy(amount = v.filter { c -> c.isDigit() || c == '.' }.take(13)) } },
                label = { Text(stringResource(R.string.feature_planning_amount)) },
                prefix = { Text(MoneyFormat.symbol) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = editor.payee,
                onValueChange = { v -> actions.onChange { it.copy(payee = v.take(150)) } },
                label = { Text(stringResource(R.string.feature_planning_payee)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val accounts = state.accounts.map { it.id to it.name }
            if (editor.type != TransactionType.INCOME) {
                Picker(stringResource(R.string.feature_planning_from), accounts, editor.sourceId) { id -> actions.onChange { it.copy(sourceId = id) } }
            }
            if (editor.type != TransactionType.EXPENSE) {
                Picker(stringResource(R.string.feature_planning_to), accounts, editor.destinationId) { id -> actions.onChange { it.copy(destinationId = id) } }
            }
            if (editor.type != TransactionType.TRANSFER) {
                val cats = if (editor.type == TransactionType.INCOME) state.incomeCategories else state.expenseCategories
                Picker(stringResource(R.string.feature_planning_category), cats.map { it.id to it.name }, editor.categoryId) { id ->
                    actions.onChange { it.copy(categoryId = id) }
                }
            }
            Text(stringResource(R.string.feature_planning_repeat), style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Frequency.entries.forEachIndexed { i, f ->
                    SegmentedButton(
                        selected = editor.frequency == f,
                        onClick = { actions.onChange { it.copy(frequency = f) } },
                        shape = SegmentedButtonDefaults.itemShape(i, Frequency.entries.size),
                    ) { Text(stringResource(f.label)) }
                }
            }
            OutlinedTextField(
                value = editor.interval.toString(),
                onValueChange = { v -> v.filter(Char::isDigit).take(3).toIntOrNull()?.let { n -> actions.onChange { it.copy(interval = n.coerceIn(1, 365)) } } },
                label = { Text(stringResource(R.string.feature_planning_interval)) },
                supportingText = { Text(everyText(editor.frequency, editor.interval)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            if (editor.id == null) {
                Row {
                    Text(
                        stringResource(R.string.feature_planning_first, editor.firstDate.long()),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f).padding(top = Spacing.sm),
                    )
                    TextButton(onClick = { pickDate = true }) { Text(stringResource(R.string.feature_planning_pick_date)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (editor.id != null) {
                    TextButton(onClick = actions.onDelete, enabled = !state.busy) {
                        Text(stringResource(R.string.feature_planning_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                Button(onClick = actions.onSave, enabled = !state.busy && editor.canSave, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_planning_save))
                }
            }
        }
    }
    if (pickDate) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = editor.firstDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let { ms ->
                        val day = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        actions.onChange { it.copy(firstDate = day) }
                    }
                    pickDate = false
                }) { Text(stringResource(R.string.feature_planning_save)) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text(stringResource(R.string.feature_planning_cancel)) } },
        ) { DatePicker(picker) }
    }
}

@Composable
private fun Picker(label: String, options: List<Pair<UUID, String>>, selected: UUID?, onPick: (UUID) -> Unit) = SelectField(
    label = label,
    shown = options.firstOrNull { it.first == selected }?.second ?: stringResource(R.string.feature_planning_choose),
    options = options.map { (id, name) -> SelectOption(id, name) },
    onPick = onPick,
)

internal val TransactionType.label: Int
    get() = when (this) {
        TransactionType.EXPENSE -> R.string.feature_planning_type_expense
        TransactionType.INCOME -> R.string.feature_planning_type_income
        // Recurring rules can't lend or borrow; these only label rows from the server.
        TransactionType.TRANSFER, TransactionType.LEND, TransactionType.BORROW -> R.string.feature_planning_type_transfer
    }

private val Frequency.label: Int
    get() = when (this) {
        Frequency.DAILY -> R.string.feature_planning_freq_daily
        Frequency.WEEKLY -> R.string.feature_planning_freq_weekly
        Frequency.MONTHLY -> R.string.feature_planning_freq_monthly
        Frequency.YEARLY -> R.string.feature_planning_freq_yearly
    }

@Composable
private fun TransactionType.color() = when (this) {
    TransactionType.INCOME -> MoneyTheme.money.income
    TransactionType.EXPENSE -> MoneyTheme.money.expense
    TransactionType.TRANSFER, TransactionType.LEND, TransactionType.BORROW -> MoneyTheme.money.transfer
}

private fun Long.signedFor(type: TransactionType) = if (type == TransactionType.EXPENSE) -this else this

private val longDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

internal fun LocalDate.long(): String = format(longDay)
