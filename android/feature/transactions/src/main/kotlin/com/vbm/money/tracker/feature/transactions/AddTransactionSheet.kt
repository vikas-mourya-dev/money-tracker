package com.vbm.money.tracker.feature.transactions

import com.vbm.money.tracker.core.designsystem.component.MoneyFormat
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AssistChip
import com.vbm.money.tracker.core.model.pinnedFirst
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
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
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
    /** Changes each time the sheet opens, so every opening gets a fresh form. */
    session: Int = 0,
    /** Open a new entry on this type, for + Income from the notification. */
    presetType: TransactionType? = null,
    viewModel: AddTransactionViewModel = hiltViewModel(key = "add-$session-${transactionId ?: "new"}-$presetCategoryId"),
) {
    LaunchedEffect(Unit) { viewModel.start(transactionId, presetCategoryId, presetType) }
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
        onAddSource = onAddSource,
        onTogglePin = viewModel::togglePin,
        onPerson = viewModel::setPerson,
        onMovesMoney = viewModel::setMovesMoney,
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
    onAddSource: () -> Unit = {},
    onTogglePin: (Category) -> Unit = {},
    onPerson: (String) -> Unit = {},
    onMovesMoney: (Boolean) -> Unit = {},
) {
    val form = state.form
    // New entries can also be money lent or borrowed; those open as a debt in "Lent and borrowed".
    val types = if (form.editingId == null) TransactionType.everyday + listOf(TransactionType.LEND, TransactionType.BORROW) else TransactionType.everyday
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val accent by animateColorAsState(
        when (form.type) {
            TransactionType.EXPENSE -> MoneyTheme.money.expense
            TransactionType.INCOME -> MoneyTheme.money.income
            TransactionType.TRANSFER, TransactionType.LEND, TransactionType.BORROW -> MoneyTheme.money.transfer
        },
        label = "type colour",
    )

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            stringResource(if (form.editingId == null) R.string.feature_transactions_new else R.string.feature_transactions_edit),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )
        SecondaryScrollableTabRow(selectedTabIndex = types.indexOf(form.type).coerceAtLeast(0), edgePadding = Spacing.sm, minTabWidth = 64.dp) {
            types.forEach { t ->
                Tab(selected = form.type == t, onClick = { onType(t) }, text = { Text(stringResource(t.label), maxLines = 1, softWrap = false) })
            }
        }
        if (form.type.isDebtMove) {
            OutlinedTextField(
                value = form.person,
                onValueChange = onPerson,
                label = { Text(stringResource(if (form.type == TransactionType.LEND) R.string.feature_transactions_to_whom else R.string.feature_transactions_from_whom)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
            )
        }

        // Amount, big and in the type's colour; the sum shows under it while typing "120+45".
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg), horizontalAlignment = Alignment.End) {
            Text(
                text = if (form.amountText.isEmpty()) formatMoney(0) else MoneyFormat.symbol + form.amountText,
                style = MaterialTheme.typography.displayMedium.tabular(),
                color = if (form.amountText.isEmpty()) MaterialTheme.colorScheme.outline else accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (form.amountText.isEmpty()) {
                Text(
                    stringResource(R.string.feature_transactions_amount_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (AmountExpression.hasOperator(form.amountText)) {
                Text(
                    "= " + formatMoney(form.amount ?: 0),
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (state.categories.isNotEmpty()) {
            CategoryGrid(state.categories, form.categoryId, onCategory, onTogglePin)
        }
        when (form.type) {
            TransactionType.EXPENSE -> SourceRow(R.string.feature_transactions_paid_from, state.accounts, form.sourceId, null, onSource, onAddSource)
            TransactionType.INCOME -> SourceRow(R.string.feature_transactions_received_in, state.accounts, form.destinationId, null, onDestination, onAddSource)
            TransactionType.LEND -> {
                BalanceSwitch(form.movesMoney, onMovesMoney)
                if (form.movesMoney) SourceRow(R.string.feature_transactions_paid_from, state.accounts, form.sourceId, null, onSource, onAddSource)
            }
            TransactionType.BORROW -> {
                BalanceSwitch(form.movesMoney, onMovesMoney)
                if (form.movesMoney) SourceRow(R.string.feature_transactions_received_in, state.accounts, form.destinationId, null, onDestination, onAddSource)
            }
            TransactionType.TRANSFER -> {
                SourceRow(R.string.feature_transactions_from, state.accounts, form.sourceId, null, onSource, onAddSource)
                SourceRow(R.string.feature_transactions_to, state.accounts, form.destinationId, form.sourceId, onDestination, onAddSource)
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

/**
 * Categories in three rows that scroll sideways: pinned ones first (with a pin), then the rest.
 * Hidden ones wait behind "Show all". A long press pins or unpins.
 */
@Composable
private fun CategoryGrid(categories: List<Category>, selected: UUID?, onPick: (UUID) -> Unit, onTogglePin: (Category) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val hiddenCount = categories.count { it.hidden }
    val shown = categories.filter { showAll || !it.hidden || it.id == selected }.pinnedFirst()
    // A grid that wraps: 5 to 8 a row depending on the screen, as many rows as needed. Past three
    // rows it scrolls inside, so the keypad stays in view. Pinned ones fill the first row.
    val tiles: List<Category?> = shown + if (hiddenCount > 0) listOf(null) else emptyList()
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Spacing.md)) {
        val gap = Spacing.xs
        val columns = ((maxWidth + gap) / (CATEGORY_TILE_MIN_WIDTH + gap)).toInt().coerceIn(5, 8)
        val tileWidth = (maxWidth - gap * (columns - 1)) / columns
        val rows = tiles.chunked(columns)
        val maxHeight = CATEGORY_TILE_HEIGHT * 3 + gap * 2
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .then(if (rows.size > 3) Modifier.verticalScroll(rememberScrollState()) else Modifier),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { c ->
                        if (c == null) {
                            ShowAllTile(showAll, hiddenCount, tileWidth) { showAll = !showAll }
                        } else {
                            CategoryTile(c, c.id == selected, tileWidth, onPick, onTogglePin)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryTile(c: Category, isSelected: Boolean, width: Dp, onPick: (UUID) -> Unit, onTogglePin: (Category) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val border by animateColorAsState(
        if (isSelected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
        label = "category border",
    )
    val pinLabel = stringResource(if (c.pinned) R.string.feature_transactions_unpin else R.string.feature_transactions_pin)
    Surface(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(2.dp, border),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .width(width)
            .height(CATEGORY_TILE_HEIGHT)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = { onPick(c.id) },
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onTogglePin(c) },
                onLongClickLabel = pinLabel,
            ),
    ) {
        Box {
            Column(
                Modifier.fillMaxSize().padding(vertical = Spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CategoryIcon(c.icon, c.color, size = 30.dp)
                // Two lines, so names like "Subscriptions" or "Credit card bill" fit at 8 a row.
                Text(
                    c.name,
                    // Break long single words with a hyphen ("Subscrip-tions") rather than anywhere.
                    style = MaterialTheme.typography.labelSmall.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
                    lineHeight = 13.sp,
                    maxLines = 2,
                    minLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                )
            }
            if (c.pinned) {
                ScribbleIcon(
                    ScribbleIcons.Pin,
                    contentDescription = stringResource(R.string.feature_transactions_pinned),
                    size = 14.dp,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                )
            }
        }
    }
}

@Composable
private fun ShowAllTile(showingAll: Boolean, hiddenCount: Int, width: Dp, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.width(width).height(CATEGORY_TILE_HEIGHT),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                if (showingAll) stringResource(R.string.feature_transactions_show_less)
                else stringResource(R.string.feature_transactions_show_all, hiddenCount),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(Spacing.xs),
            )
        }
    }
}

private val CATEGORY_TILE_HEIGHT = 80.dp
private val CATEGORY_TILE_MIN_WIDTH = 64.dp

// Keys a little shorter than 52dp, so three category rows, the keypad and Save fit a tablet screen.
private val KEY_HEIGHT = 46.dp

@Composable
private fun SourceRow(
    label: Int,
    accounts: List<Account>,
    selected: UUID?,
    exclude: UUID?,
    onPick: (UUID) -> Unit,
    onAddSource: () -> Unit,
) {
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
            item(key = "add-source") {
                AssistChip(
                    onClick = onAddSource,
                    label = { Text(stringResource(R.string.feature_transactions_new_source)) },
                    leadingIcon = { ScribbleIcon(ScribbleIcons.Add, null, size = 18.dp) },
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
                        Modifier.weight(2f).height(KEY_HEIGHT)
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
            .height(KEY_HEIGHT)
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
        TransactionType.LEND -> R.string.feature_transactions_lent
        TransactionType.BORROW -> R.string.feature_transactions_borrowed
    }

/** "Count in my balance": on, the money goes through a source; off, it is only a note. */
@Composable
private fun BalanceSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch, onValueChange = onChange).padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.feature_transactions_counts_in_balance), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(if (on) R.string.feature_transactions_counts_in_balance_on else R.string.feature_transactions_counts_in_balance_off),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = on, onCheckedChange = null)
    }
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
        ValidationException.Reason.PERSON_BLANK -> R.string.feature_transactions_error_person
        else -> R.string.feature_transactions_error_generic
    }
