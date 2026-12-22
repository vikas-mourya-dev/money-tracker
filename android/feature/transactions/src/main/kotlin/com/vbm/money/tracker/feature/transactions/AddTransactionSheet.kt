package com.vbm.money.tracker.feature.transactions

import androidx.compose.material3.IconButton
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.imePadding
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
        onAmount = viewModel::setAmountText,
        onCategory = viewModel::pickCategory,
        onSource = viewModel::pickSource,
        onDestination = viewModel::pickDestination,
        onDate = viewModel::pickDate,
        onNote = viewModel::setNote,
        onSave = viewModel::save,
        onAddSource = onAddSource,
        onTogglePin = viewModel::togglePin,
        onUnhide = viewModel::unhide,
        onNoteAlwaysShown = viewModel::setNoteAlwaysShown,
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
    onAmount: (String) -> Unit,
    onCategory: (UUID) -> Unit,
    onSource: (UUID) -> Unit,
    onDestination: (UUID) -> Unit,
    onDate: (LocalDate) -> Unit,
    onNote: (String) -> Unit,
    onSave: () -> Unit,
    onAddSource: () -> Unit = {},
    onTogglePin: (Category) -> Unit = {},
    onUnhide: (Category) -> Unit = {},
    onNoteAlwaysShown: (Boolean) -> Unit = {},
    onPerson: (String) -> Unit = {},
    onMovesMoney: (Boolean) -> Unit = {},
    /** Opens the phone keyboard on the amount for a new entry. Off in screenshot tests. */
    focusAmount: Boolean = true,
) {
    val form = state.form
    // New entries can also be money lent or borrowed; those open as a debt in "Lent and borrowed".
    val types = if (form.editingId == null) TransactionType.everyday + listOf(TransactionType.LEND, TransactionType.BORROW) else TransactionType.everyday
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingCategory by rememberSaveable { mutableStateOf(false) }
    var noteOpened by rememberSaveable { mutableStateOf(false) }
    val showNote = state.noteAlwaysShown || noteOpened || form.note.isNotEmpty()
    val noteFocus = remember { FocusRequester() }
    LaunchedEffect(noteOpened) { if (noteOpened && !state.noteAlwaysShown) noteFocus.requestFocus() }
    val accent by animateColorAsState(
        when (form.type) {
            TransactionType.EXPENSE -> MoneyTheme.money.expense
            TransactionType.INCOME -> MoneyTheme.money.income
            TransactionType.TRANSFER, TransactionType.LEND, TransactionType.BORROW -> MoneyTheme.money.transfer
        },
        label = "type colour",
    )

    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            // Date (and the note button) sit up top, so the keyboard never covers them.
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    stringResource(if (form.editingId == null) R.string.feature_transactions_new else R.string.feature_transactions_edit),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (!showNote) {
                    IconButton(onClick = { noteOpened = true }) {
                        ScribbleIcon(ScribbleIcons.Note, stringResource(R.string.feature_transactions_add_note))
                    }
                }
                AssistChip(
                    onClick = { pickingDate = true },
                    label = { Text(form.date.label()) },
                    leadingIcon = { ScribbleIcon(ScribbleIcons.Calendar, stringResource(R.string.feature_transactions_date), size = 18.dp) },
                )
            }
            SecondaryScrollableTabRow(selectedTabIndex = types.indexOf(form.type).coerceAtLeast(0), edgePadding = Spacing.sm, minTabWidth = 64.dp) {
                types.forEach { t ->
                    Tab(selected = form.type == t, onClick = { onType(t) }, text = { Text(stringResource(t.label), maxLines = 1, softWrap = false) })
                }
            }

            AmountField(form.amountText, form.amount, accent, onAmount, focusAmount && form.editingId == null)

            if (showNote) {
                Column {
                    OutlinedTextField(
                        value = form.note,
                        onValueChange = onNote,
                        label = { Text(stringResource(R.string.feature_transactions_note_label)) },
                        placeholder = { Text(stringResource(R.string.feature_transactions_note_hint)) },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).focusRequester(noteFocus),
                    )
                    // Offered right after the note button was used, for people who want it every time.
                    if (noteOpened && !state.noteAlwaysShown) {
                        TextButton(onClick = { onNoteAlwaysShown(true) }, modifier = Modifier.padding(horizontal = Spacing.xs)) {
                            Text(stringResource(R.string.feature_transactions_note_always))
                        }
                    }
                }
            }

            if (form.type.isDebtMove) {
                Section(stringResource(if (form.type == TransactionType.LEND) R.string.feature_transactions_to_whom else R.string.feature_transactions_from_whom)) {
                    OutlinedTextField(
                        value = form.person,
                        onValueChange = onPerson,
                        placeholder = { Text(stringResource(R.string.feature_transactions_person_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
                    )
                }
            }

            if (state.categories.isNotEmpty()) {
                Section(stringResource(R.string.feature_transactions_category)) {
                    CategoryRow(state.categories, form.categoryId, state.fallbackCategoryId, onCategory, onShowAll = { pickingCategory = true })
                    val fallback = state.fallbackCategory
                    if (form.categoryId == null && fallback != null) {
                        Text(
                            stringResource(R.string.feature_transactions_category_fallback, fallback.name),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Spacing.md),
                        )
                    }
                }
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


            form.error?.let {
                Text(
                    stringResource(it.message),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = Spacing.lg),
                )
            }
            Spacer(Modifier.height(Spacing.xs))
        }

        // Always in view, above the keyboard when it is open.
        Button(
            onClick = onSave,
            enabled = state.canSave,
            modifier = Modifier.fillMaxWidth().padding(Spacing.md).height(52.dp),
        ) { Text(stringResource(R.string.feature_transactions_save)) }
    }

    if (pickingCategory) {
        CategoryPicker(
            categories = state.categories,
            selected = form.categoryId,
            onPick = {
                onCategory(it)
                pickingCategory = false
            },
            onTogglePin = onTogglePin,
            onUnhide = onUnhide,
            onDismiss = { pickingCategory = false },
        )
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

/** A small label over each part of the form, so it is clear what goes where. */
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.md),
        )
        content()
    }
}

/**
 * The amount, typed with the phone's own number keyboard. Big, in the type's colour, with the
 * currency symbol in front. "120+45" still works where the keyboard has + and -; the sum shows
 * underneath.
 */
@Composable
private fun AmountField(text: String, amount: Long?, accent: androidx.compose.ui.graphics.Color, onAmount: (String) -> Unit, autoFocus: Boolean) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) focus.requestFocus() }
    // Keep the cursor where the user put it, but when the text changes from outside (the + button,
    // or the view model cleaning it up), put the cursor at the end so the next digit goes after it.
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    val value = if (field.text == text) field else TextFieldValue(text, TextRange(text.length))
    Section(stringResource(R.string.feature_transactions_amount)) {
        OutlinedTextField(
            value = value,
            onValueChange = { field = it; onAmount(it.text) },
            placeholder = { Text("0", style = MaterialTheme.typography.headlineLarge.tabular()) },
            prefix = { Text(MoneyFormat.symbol, style = MaterialTheme.typography.headlineLarge, color = accent) },
            textStyle = MaterialTheme.typography.headlineLarge.tabular().copy(color = accent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            // Many number keyboards have "-" but no "+": this adds one, for sums like 120+45.
            trailingIcon = {
                IconButton(onClick = { onAmount("$text+") }, enabled = text.isNotEmpty()) {
                    ScribbleIcon(ScribbleIcons.Add, stringResource(R.string.feature_transactions_add_another))
                }
            },
            supportingText = if (AmountExpression.hasOperator(text)) {
                { Text("= " + formatMoney(amount ?: 0), style = MaterialTheme.typography.titleSmall.tabular()) }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).focusRequester(focus),
        )
    }
}

/**
 * One roomy row of categories that scrolls sideways: the chosen one, then pinned, then the rest
 * (hidden ones left out). "All" opens every category in a sheet with space to breathe.
 */
@Composable
private fun CategoryRow(categories: List<Category>, selected: UUID?, fallback: UUID?, onPick: (UUID) -> Unit, onShowAll: () -> Unit) {
    // The chosen one, then pinned, then "Other expense"/"Other income" (where an unpicked entry goes), then the rest.
    val visible = categories.filter { !it.hidden || it.id == selected || it.id == fallback }.pinnedFirst()
    val pinned = visible.filter { it.pinned && it.id != selected }
    val ordered = visible.filter { it.id == selected } + pinned +
        visible.filter { it.id == fallback && it.id != selected && !it.pinned } +
        visible.filter { it.id != selected && !it.pinned && it.id != fallback }
    val rowState = rememberLazyListState()
    // A list keeps its first item in place when items move; start from the front when the order changes.
    LaunchedEffect(ordered.firstOrNull()?.id) { rowState.scrollToItem(0) }
    LazyRow(
        state = rowState,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        contentPadding = PaddingValues(horizontal = Spacing.md),
    ) {
        items(ordered.take(CATEGORY_ROW_MAX), key = { it.id }) { c ->
            FilterChip(
                selected = c.id == selected,
                onClick = { onPick(c.id) },
                label = { Text(c.name, maxLines = 1) },
                leadingIcon = { CategoryIcon(c.icon, c.color, size = 22.dp) },
                modifier = Modifier.height(40.dp),
            )
        }
        item(key = "all") {
            AssistChip(
                onClick = onShowAll,
                label = { Text(stringResource(R.string.feature_transactions_all_categories, categories.size)) },
                leadingIcon = { ScribbleIcon(ScribbleIcons.More, null, size = 18.dp) },
                modifier = Modifier.height(40.dp),
            )
        }
    }
}

private const val CATEGORY_ROW_MAX = 10

/** Every category in a grid with room around each one. A long press pins or unpins. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPicker(
    categories: List<Category>,
    selected: UUID?,
    onPick: (UUID) -> Unit,
    onTogglePin: (Category) -> Unit,
    onUnhide: (Category) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val matching = categories.pinnedFirst().filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
    val (hidden, shown) = matching.partition { it.hidden && it.id != selected }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Text(
                stringResource(R.string.feature_transactions_choose_category),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.feature_transactions_search_categories)) },
                leadingIcon = { ScribbleIcon(ScribbleIcons.Search, null, size = 20.dp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
            )
            Text(
                stringResource(R.string.feature_transactions_pin_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(CATEGORY_TILE_MIN_WIDTH),
                contentPadding = PaddingValues(Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.heightIn(max = 520.dp),
            ) {
                items(shown, key = { it.id }) { c -> CategoryTile(c, c.id == selected, onPick, onTogglePin) }
                if (hidden.isNotEmpty()) {
                    // Hidden ones stay out of the quick row; here they sit apart, a long press brings one back.
                    item(key = "hidden", span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.padding(top = Spacing.sm)) {
                            Text(
                                stringResource(R.string.feature_transactions_hidden_title, hidden.size),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                stringResource(R.string.feature_transactions_unhide_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(hidden, key = { it.id }) { c ->
                        CategoryTile(c, false, onPick, onUnhide, Modifier.alpha(0.6f), R.string.feature_transactions_unhide)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CategoryTile(
    c: Category,
    isSelected: Boolean,
    onPick: (UUID) -> Unit,
    onLongPress: (Category) -> Unit,
    modifier: Modifier = Modifier,
    longPressLabel: Int? = null,
) {
    val haptics = LocalHapticFeedback.current
    val border by animateColorAsState(
        if (isSelected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
        label = "category border",
    )
    val pinLabel = stringResource(longPressLabel ?: if (c.pinned) R.string.feature_transactions_unpin else R.string.feature_transactions_pin)
    Surface(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(2.dp, border),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .height(CATEGORY_TILE_HEIGHT)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = { onPick(c.id) },
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onLongPress(c) },
                onLongClickLabel = pinLabel,
            ),
    ) {
        Box {
            Column(
                Modifier.fillMaxSize().padding(Spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CategoryIcon(c.icon, c.color, size = 34.dp)
                Text(
                    c.name,
                    style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph),
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = Spacing.xs),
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

private val CATEGORY_TILE_HEIGHT = 96.dp
private val CATEGORY_TILE_MIN_WIDTH = 92.dp
@Composable
private fun SourceRow(
    label: Int,
    accounts: List<Account>,
    selected: UUID?,
    exclude: UUID?,
    onPick: (UUID) -> Unit,
    onAddSource: () -> Unit,
) {
    Section(stringResource(label)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), contentPadding = PaddingValues(horizontal = Spacing.md)) {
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
