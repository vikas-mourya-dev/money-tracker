package com.vbm.money.tracker.feature.transactions

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.data.ValidationException
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.designsystem.theme.tabular
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.TransactionType
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

/**
 * The add / edit transaction form, meant to sit inside a bottom sheet.
 * [onDone] is called after a successful save.
 */
@Composable
fun AddTransactionContent(
    transactionId: UUID?,
    presetCategoryId: UUID?,
    onDone: () -> Unit,
    onAddSource: () -> Unit,
    viewModel: AddTransactionViewModel = hiltViewModel(key = "add-${transactionId ?: "new"}-$presetCategoryId"),
) {
    LaunchedEffect(Unit) { viewModel.start(transactionId, presetCategoryId) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            onDone()
        }
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (state.loaded && state.accounts.isEmpty()) {
        NoSourcesYet(onAddSource)
        return
    }
    AddTransactionForm(
        state = state,
        onType = viewModel::setType,
        onKey = { haptics.performHapticFeedback(HapticFeedbackType.KeyboardTap); viewModel.press(it) },
        onBackspace = viewModel::backspace,
        onClear = viewModel::clearAmount,
        onCategory = viewModel::pickCategory,
        onSource = viewModel::pickSource,
        onDestination = viewModel::pickDestination,
        onDate = viewModel::pickDate,
        onNote = viewModel::setNote,
        onSave = viewModel::save,
    )
}

@Composable
private fun NoSourcesYet(onAddSource: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        ScribbleIcon(ScribbleIcons.Wallet, contentDescription = null, size = 48.dp)
        Text(stringResource(R.string.feature_transactions_no_sources), textAlign = TextAlign.Center)
        Button(onClick = onAddSource) { Text(stringResource(R.string.feature_transactions_add_source)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddTransactionForm(
    state: AddUiState,
    onType: (TransactionType) -> Unit,
    onKey: (Char) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCategory: (UUID) -> Unit,
    onSource: (UUID) -> Unit,
    onDestination: (UUID) -> Unit,
    onDate: (LocalDate) -> Unit,
    onNote: (String) -> Unit,
    onSave: () -> Unit,
) {
    val form = state.form
    val types = TransactionType.entries
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val accent by animateColorAsState(
        when (form.type) {
            TransactionType.EXPENSE -> MoneyTheme.money.expense
            TransactionType.INCOME -> MoneyTheme.money.income
            TransactionType.TRANSFER -> MoneyTheme.money.transfer
        },
        label = "type colour",
    )

    Column(Modifier.fillMaxWidth().navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            stringResource(if (form.editingId == null) R.string.feature_transactions_new else R.string.feature_transactions_edit),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        SecondaryTabRow(selectedTabIndex = types.indexOf(form.type)) {
            types.forEach { t ->
                Tab(selected = form.type == t, onClick = { onType(t) }, text = { Text(stringResource(t.label)) })
            }
        }

        // Amount, big and in the type's colour; the sum shows under it while typing "120+45".
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), horizontalAlignment = Alignment.End) {
            Text(
                text = if (form.amountText.isEmpty()) formatMoney(0) else "₹" + form.amountText,
                style = MaterialTheme.typography.displayMedium.tabular(),
                color = if (form.amountText.isEmpty()) MaterialTheme.colorScheme.outline else accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (AmountExpression.hasOperator(form.amountText)) {
                Text(
                    "= " + formatMoney(form.amount ?: 0),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (form.type != TransactionType.TRANSFER) {
            CategoryRow(state.categories, form.categoryId, onCategory)
        }
        when (form.type) {
            TransactionType.EXPENSE -> SourceRow(R.string.feature_transactions_paid_from, state.accounts, form.sourceId, null, onSource)
            TransactionType.INCOME -> SourceRow(R.string.feature_transactions_received_in, state.accounts, form.destinationId, null, onDestination)
            TransactionType.TRANSFER -> {
                SourceRow(R.string.feature_transactions_from, state.accounts, form.sourceId, null, onSource)
                SourceRow(R.string.feature_transactions_to, state.accounts, form.destinationId, form.sourceId, onDestination)
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = false,
                onClick = { pickingDate = true },
                label = { Text(form.date.label()) },
            )
            OutlinedTextField(
                value = form.note,
                onValueChange = onNote,
                placeholder = { Text(stringResource(R.string.feature_transactions_note)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.weight(1f),
            )
        }

        form.error?.let {
            Text(
                stringResource(it.message),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
        }

        Keypad(onKey, onBackspace, onClear, Modifier.padding(horizontal = Spacing.md))

        Button(
            onClick = onSave,
            enabled = state.canSave,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).height(52.dp),
        ) { Text(stringResource(R.string.feature_transactions_save)) }
        androidx.compose.foundation.layout.Spacer(Modifier.height(Spacing.sm))
    }

    if (pickingDate) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = form.date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let {
                        onDate(java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    pickingDate = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(android.R.string.cancel)) } },
        ) { DatePicker(state = picker) }
    }
}

@Composable
private fun CategoryRow(categories: List<Category>, selected: UUID?, onPick: (UUID) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        items(categories, key = { it.id }) { c ->
            val isSelected = c.id == selected
            val border by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
                label = "category border",
            )
            Surface(
                onClick = { onPick(c.id) },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(2.dp, border),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                modifier = Modifier.width(76.dp),
            ) {
                Column(Modifier.padding(vertical = Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                    CategoryIcon(c.icon, c.color)
                    Text(
                        c.name,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = Spacing.xs),
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceRow(label: Int, accounts: List<Account>, selected: UUID?, exclude: UUID?, onPick: (UUID) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.md).width(88.dp),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), contentPadding = PaddingValues(end = Spacing.md)) {
            items(accounts.filter { it.id != exclude }, key = { it.id }) { a ->
                FilterChip(
                    selected = a.id == selected,
                    onClick = { onPick(a.id) },
                    label = { Text(a.name) },
                    leadingIcon = { ScribbleIcon(ScribbleIcons.forKey(a.type.name.lowercase()), null, size = 18.dp) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Keypad(onKey: (Char) -> Unit, onBackspace: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val rows = listOf("789+", "456-", "123", ".0")
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        rows.forEachIndexed { r, keys ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                keys.forEach { k -> Key(k.toString(), Modifier.weight(1f)) { onKey(k) } }
                if (r == 2) Key("", Modifier.weight(1f), enabled = false) {}
                if (r == 3) {
                    val description = stringResource(R.string.feature_transactions_backspace)
                    Box(
                        Modifier.weight(2f).height(52.dp)
                            .semantics { contentDescription = description }
                            .combinedClickable(onClick = onBackspace, onLongClick = onClear),
                        contentAlignment = Alignment.Center,
                    ) { Text("⌫", style = MaterialTheme.typography.titleLarge) }
                }
            }
        }
    }
}

@Composable
private fun Key(label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .height(52.dp)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium))
    }
}

private val TransactionType.label: Int
    get() = when (this) {
        TransactionType.EXPENSE -> R.string.feature_transactions_expense
        TransactionType.INCOME -> R.string.feature_transactions_income
        TransactionType.TRANSFER -> R.string.feature_transactions_transfer
    }

@Composable
private fun LocalDate.label(): String {
    val today = LocalDate.now()
    return when (this) {
        today -> stringResource(R.string.feature_transactions_today)
        today.minusDays(1) -> stringResource(R.string.feature_transactions_yesterday)
        else -> format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
}

internal val ValidationException.Reason.message: Int
    get() = when (this) {
        ValidationException.Reason.AMOUNT_NOT_POSITIVE -> R.string.feature_transactions_error_amount
        ValidationException.Reason.SOURCE_REQUIRED -> R.string.feature_transactions_error_source
        ValidationException.Reason.DESTINATION_REQUIRED -> R.string.feature_transactions_error_destination
        ValidationException.Reason.SAME_SOURCE_AND_DESTINATION -> R.string.feature_transactions_error_same
        ValidationException.Reason.CATEGORY_TYPE_MISMATCH,
        ValidationException.Reason.CATEGORY_NOT_ALLOWED_ON_TRANSFER,
        ValidationException.Reason.UNKNOWN_CATEGORY -> R.string.feature_transactions_error_category
        else -> R.string.feature_transactions_error_generic
    }
