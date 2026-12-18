package com.vbm.money.tracker.feature.debts

import com.vbm.money.tracker.core.designsystem.component.MoneyFormat
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.data.ValidationException
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.EmptyState
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.designsystem.theme.tabular
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.Debt
import com.vbm.money.tracker.core.model.DebtDirection
import com.vbm.money.tracker.core.model.Transaction
import com.vbm.money.tracker.core.model.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

@Composable
fun DebtsScreen(onBack: () -> Unit, onAddSource: () -> Unit, viewModel: DebtsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    DebtsContent(
        state,
        DebtActions(
            onBack = onBack,
            onAddSource = onAddSource,
            onAdd = { viewModel.add() },
            onOpen = viewModel::open,
            onCloseDetail = viewModel::closeDetail,
            onChange = viewModel::change,
            onSave = { viewModel.save() },
            onCloseEditor = viewModel::closeEditor,
            onEdit = viewModel::edit,
            onRepay = { viewModel.startRepayment(it) },
            onChangeRepayment = viewModel::changeRepayment,
            onSaveRepayment = { viewModel.saveRepayment() },
            onCloseRepayment = viewModel::closeRepayment,
            onSettled = { d, s -> viewModel.setSettled(d, s) },
            onAskDelete = viewModel::askDelete,
            onCancelDelete = viewModel::cancelDelete,
            onDelete = { viewModel.delete(it) },
        ),
    )
}

data class DebtActions(
    val onBack: () -> Unit = {},
    val onAddSource: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onOpen: (Debt) -> Unit = {},
    val onCloseDetail: () -> Unit = {},
    val onChange: ((DebtEditor) -> DebtEditor) -> Unit = {},
    val onSave: () -> Unit = {},
    val onCloseEditor: () -> Unit = {},
    val onEdit: (Debt) -> Unit = {},
    val onRepay: (Debt) -> Unit = {},
    val onChangeRepayment: ((RepaymentEditor) -> RepaymentEditor) -> Unit = {},
    val onSaveRepayment: () -> Unit = {},
    val onCloseRepayment: () -> Unit = {},
    val onSettled: (Debt, Boolean) -> Unit = { _, _ -> },
    val onAskDelete: () -> Unit = {},
    val onCancelDelete: () -> Unit = {},
    val onDelete: (Debt) -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtsContent(state: DebtsUiState, actions: DebtActions, zone: ZoneId = ZoneId.systemDefault()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_debts_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) { ScribbleIcon(ScribbleIcons.Back, stringResource(R.string.feature_debts_back)) }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = actions.onAdd,
                icon = { ScribbleIcon(ScribbleIcons.Add, null) },
                text = { Text(stringResource(R.string.feature_debts_add)) },
            )
        },
    ) { padding ->
        val open = state.debts.filter { !it.settled }
        val theyOwe = open.filter { it.direction == DebtDirection.LENT }
        val iOwe = open.filter { it.direction == DebtDirection.BORROWED }
        val settled = state.debts.filter { it.settled }
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.md, Spacing.sm, Spacing.md, 96.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item(key = "totals") { Totals(state) }
            if (!state.loading && state.debts.isEmpty()) {
                item(key = "empty") {
                    EmptyState(ScribbleIcons.Person, stringResource(R.string.feature_debts_empty_title), stringResource(R.string.feature_debts_empty))
                }
            }
            section("owe-you", R.string.feature_debts_they_owe, theyOwe, actions)
            section("you-owe", R.string.feature_debts_you_owe, iOwe, actions)
            section("settled", R.string.feature_debts_settled, settled, actions)
        }
    }
    state.open?.let { DetailSheet(it, state, actions, zone) }
    state.editor?.let { EditorSheet(it, state, actions) }
    state.repayment?.let { RepaymentSheet(it, state.accounts, actions) }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(key: String, title: Int, list: List<Debt>, actions: DebtActions) {
    if (list.isEmpty()) return
    item(key = key) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = Spacing.md),
        )
    }
    items(list, key = { it.id }) { d -> DebtCard(d) { actions.onOpen(d) } }
}

@Composable
private fun Totals(state: DebtsUiState) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        TotalCard(stringResource(R.string.feature_debts_owed_to_you), state.totals.owedToYou, MoneyTheme.money.income, Modifier.weight(1f))
        TotalCard(stringResource(R.string.feature_debts_you_owe_total), state.totals.youOwe, MoneyTheme.money.expense, Modifier.weight(1f))
    }
}

@Composable
private fun TotalCard(label: String, amount: Long, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(Spacing.md)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatMoney(amount), style = MaterialTheme.typography.titleLarge.tabular(), color = color)
        }
    }
}

/** One person: how much is still open, a bar for what came back, and when it's due. */
@Composable
internal fun DebtCard(d: Debt, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryIcon(d.categoryIcon ?: "users", d.categoryColor)
                Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                    Text(d.person, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle(d), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        formatMoney(if (d.settled) d.amount else d.outstanding),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = if (d.settled) MaterialTheme.colorScheme.onSurfaceVariant
                        else if (d.direction == DebtDirection.LENT) MoneyTheme.money.income else MoneyTheme.money.expense,
                    )
                    if (!d.settled && d.repaid > 0) {
                        Text(
                            stringResource(R.string.feature_debts_of, formatMoney(d.amount)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (!d.settled) {
                LinearProgressIndicator(
                    progress = { if (d.amount == 0L) 0f else (d.repaid.toFloat() / d.amount).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
            }
        }
    }
}

@Composable
private fun subtitle(d: Debt): String {
    val due = d.dueDate
    return when {
        d.settled -> stringResource(if (d.direction == DebtDirection.LENT) R.string.feature_debts_was_lent else R.string.feature_debts_was_borrowed)
        due != null && due.isBefore(LocalDate.now()) -> stringResource(R.string.feature_debts_overdue, due.short())
        due != null -> stringResource(R.string.feature_debts_due, due.short())
        else -> stringResource(if (d.direction == DebtDirection.LENT) R.string.feature_debts_lent_on else R.string.feature_debts_borrowed_on, d.occurredAt.atZone(ZoneId.systemDefault()).toLocalDate().short())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailSheet(d: Debt, state: DebtsUiState, actions: DebtActions, zone: ZoneId) {
    ModalBottomSheet(onDismissRequest = actions.onCloseDetail, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(d.person, style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(
                    if (d.direction == DebtDirection.LENT) R.string.feature_debts_detail_lent else R.string.feature_debts_detail_borrowed,
                    formatMoney(d.amount),
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                if (d.settled) stringResource(R.string.feature_debts_all_settled)
                else stringResource(R.string.feature_debts_outstanding, formatMoney(d.outstanding), formatMoney(d.repaid)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            d.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }

            Text(stringResource(R.string.feature_debts_history), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Spacing.sm))
            if (state.moves.isEmpty()) {
                Text(stringResource(R.string.feature_debts_no_moves), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.moves.forEach { m -> MoveRow(m, d, state.accounts, zone) }

            if (!d.settled) {
                Button(onClick = { actions.onRepay(d) }, modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
                    Text(stringResource(if (d.direction == DebtDirection.LENT) R.string.feature_debts_got_back else R.string.feature_debts_paid_back))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedButton(onClick = { actions.onSettled(d, !d.settled) }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(if (d.settled) R.string.feature_debts_reopen else R.string.feature_debts_mark_settled))
                }
                OutlinedButton(onClick = { actions.onEdit(d) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.feature_debts_edit)) }
            }
            TextButton(onClick = actions.onAskDelete, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.feature_debts_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (state.confirmDelete) {
        AlertDialog(
            onDismissRequest = actions.onCancelDelete,
            title = { Text(stringResource(R.string.feature_debts_delete_title, d.person)) },
            text = { Text(stringResource(R.string.feature_debts_delete_message)) },
            confirmButton = { TextButton(onClick = { actions.onDelete(d) }) { Text(stringResource(R.string.feature_debts_delete)) } },
            dismissButton = { TextButton(onClick = actions.onCancelDelete) { Text(stringResource(R.string.feature_debts_cancel)) } },
        )
    }
}

@Composable
private fun MoveRow(m: Transaction, d: Debt, accounts: List<Account>, zone: ZoneId) {
    val out = m.type == TransactionType.LEND
    val first = (d.direction == DebtDirection.LENT) == out
    val account = accounts.firstOrNull { it.id == (m.sourceAccountId ?: m.destinationAccountId) }?.name.orEmpty()
    val noted = m.sourceAccountId == null && m.destinationAccountId == null
    val label = if (noted) {
        stringResource(
            when {
                first && out -> R.string.feature_debts_noted_lent
                first -> R.string.feature_debts_noted_borrowed
                out -> R.string.feature_debts_noted_paid_back
                else -> R.string.feature_debts_noted_got_back
            },
        )
    } else {
        stringResource(
            when {
                first && out -> R.string.feature_debts_move_lent
                first -> R.string.feature_debts_move_borrowed
                out -> R.string.feature_debts_move_paid_back
                else -> R.string.feature_debts_move_got_back
            },
            account,
        )
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(m.occurredAt.atZone(zone).toLocalDate().short(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            (if (out) "-" else "+") + formatMoney(m.amount),
            style = MaterialTheme.typography.bodyLarge.tabular(),
            color = MoneyTheme.money.transfer,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorSheet(e: DebtEditor, state: DebtsUiState, actions: DebtActions) {
    var pickingDate by remember { mutableStateOf(false) }
    var pickingDue by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = actions.onCloseEditor, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(if (e.id == null) R.string.feature_debts_add else R.string.feature_debts_edit),
                style = MaterialTheme.typography.titleLarge,
            )
            if (e.id == null) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    DebtDirection.entries.forEachIndexed { i, dir ->
                        SegmentedButton(
                            selected = e.direction == dir,
                            onClick = { actions.onChange { it.copy(direction = dir) } },
                            shape = SegmentedButtonDefaults.itemShape(i, DebtDirection.entries.size),
                        ) { Text(stringResource(if (dir == DebtDirection.LENT) R.string.feature_debts_i_lent else R.string.feature_debts_i_borrowed)) }
                    }
                }
            }
            OutlinedTextField(
                value = e.person,
                onValueChange = { v -> actions.onChange { it.copy(person = v.take(100)) } },
                label = { Text(stringResource(if (e.direction == DebtDirection.LENT) R.string.feature_debts_to_whom else R.string.feature_debts_from_whom)) },
                singleLine = true,
                isError = e.error == ValidationException.Reason.PERSON_BLANK,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = e.amount,
                onValueChange = { v -> actions.onChange { it.copy(amount = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(14)) } },
                label = { Text(stringResource(R.string.feature_debts_amount)) },
                prefix = { Text(MoneyFormat.symbol) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            if (e.id == null) {
                BalanceSwitch(e.movesMoney) { on -> actions.onChange { it.copy(movesMoney = on) } }
            }
            if (e.id == null && e.movesMoney) {
                Text(
                    stringResource(if (e.direction == DebtDirection.LENT) R.string.feature_debts_paid_from else R.string.feature_debts_received_in),
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    state.accounts.forEach { a ->
                        FilterChip(
                            selected = e.accountId == a.id,
                            onClick = { actions.onChange { it.copy(accountId = a.id) } },
                            label = { Text(a.name) },
                            leadingIcon = { ScribbleIcon(ScribbleIcons.forKey(a.type.name.lowercase()), null, size = 18.dp) },
                        )
                    }
                    AssistChip(
                        onClick = actions.onAddSource,
                        label = { Text(stringResource(R.string.feature_debts_new_source)) },
                        leadingIcon = { ScribbleIcon(ScribbleIcons.Add, null, size = 18.dp) },
                    )
                }
            }
            if (state.categories.isNotEmpty()) {
                Text(stringResource(R.string.feature_debts_category), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    state.categories.forEach { c -> CategoryChip(c, e.categoryId == c.id) { id -> actions.onChange { it.copy(categoryId = if (it.categoryId == id) null else id) } } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (e.id == null) {
                    FilterChip(selected = false, onClick = { pickingDate = true }, label = { Text(e.date.short()) })
                }
                FilterChip(
                    selected = e.dueDate != null,
                    onClick = { pickingDue = true },
                    label = { Text(e.dueDate?.let { stringResource(R.string.feature_debts_due, it.short()) } ?: stringResource(R.string.feature_debts_add_due)) },
                )
            }
            OutlinedTextField(
                value = e.note,
                onValueChange = { v -> actions.onChange { it.copy(note = v.take(500)) } },
                label = { Text(stringResource(R.string.feature_debts_note)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = actions.onSave, enabled = e.canSave, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.feature_debts_save))
            }
        }
    }
    if (pickingDate) DateDialog(e.date, { d -> actions.onChange { it.copy(date = d) } }) { pickingDate = false }
    if (pickingDue) {
        DateDialog(e.dueDate ?: e.date.plusMonths(1), { d -> actions.onChange { it.copy(dueDate = d) } }, onClear = { actions.onChange { it.copy(dueDate = null) } }) { pickingDue = false }
    }
}

@Composable
private fun CategoryChip(c: Category, selected: Boolean, onPick: (UUID) -> Unit) {
    FilterChip(
        selected = selected,
        onClick = { onPick(c.id) },
        label = { Text(c.name) },
        leadingIcon = { CategoryIcon(c.icon, c.color, size = 22.dp) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepaymentSheet(r: RepaymentEditor, accounts: List<Account>, actions: DebtActions) {
    var pickingDate by remember { mutableStateOf(false) }
    val lent = r.debt.direction == DebtDirection.LENT
    ModalBottomSheet(onDismissRequest = actions.onCloseRepayment, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(if (lent) R.string.feature_debts_repay_title_got else R.string.feature_debts_repay_title_paid, r.debt.person),
                style = MaterialTheme.typography.titleLarge,
            )
            OutlinedTextField(
                value = r.amount,
                onValueChange = { v -> actions.onChangeRepayment { it.copy(amount = v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(14)) } },
                label = { Text(stringResource(R.string.feature_debts_amount)) },
                prefix = { Text(MoneyFormat.symbol) },
                supportingText = { Text(stringResource(R.string.feature_debts_left, formatMoney(r.debt.outstanding))) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            BalanceSwitch(r.movesMoney) { on -> actions.onChangeRepayment { it.copy(movesMoney = on) } }
            if (r.movesMoney) {
                Text(stringResource(if (lent) R.string.feature_debts_received_in else R.string.feature_debts_paid_from), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    accounts.forEach { a ->
                        FilterChip(
                            selected = r.accountId == a.id,
                            onClick = { actions.onChangeRepayment { it.copy(accountId = a.id) } },
                            label = { Text(a.name) },
                            leadingIcon = { ScribbleIcon(ScribbleIcons.forKey(a.type.name.lowercase()), null, size = 18.dp) },
                        )
                    }
                }
            }
            FilterChip(selected = false, onClick = { pickingDate = true }, label = { Text(r.date.short()) })
            Button(onClick = actions.onSaveRepayment, enabled = r.canSave, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.feature_debts_save))
            }
        }
    }
    if (pickingDate) DateDialog(r.date, { d -> actions.onChangeRepayment { it.copy(date = d) } }) { pickingDate = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onClear: (() -> Unit)? = null, onDismiss: () -> Unit) {
    val picker = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                picker.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            if (onClear != null) {
                TextButton(onClick = { onClear(); onDismiss() }) { Text(stringResource(R.string.feature_debts_no_due)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
            }
        },
    ) { DatePicker(state = picker) }
}

private val shortDay = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
internal fun LocalDate.short(): String = format(shortDay)

/** "Count in my balance": on, the money goes through a source; off, it is only a note. */
@Composable
private fun BalanceSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.feature_debts_counts_in_balance), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(if (on) R.string.feature_debts_counts_in_balance_on else R.string.feature_debts_counts_in_balance_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = on, onCheckedChange = null)
    }
}
