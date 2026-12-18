package com.vbm.money.tracker.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import com.vbm.money.tracker.core.designsystem.component.AmountText
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.EmptyState
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.designsystem.theme.tabular
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.TransactionListItem
import com.vbm.money.tracker.core.model.TransactionType
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

@Composable
fun HomeScreen(
    onAdd: (categoryId: UUID?) -> Unit,
    onEdit: (UUID) -> Unit,
    onOpenDebt: (UUID) -> Unit = {},
    onSignIn: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val items = viewModel.list.collectAsLazyPagingItems()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deletedLabel = stringResource(R.string.feature_home_deleted)
    val undoLabel = stringResource(R.string.feature_home_undo)

    Box(Modifier.fillMaxSize()) {
        HomeContent(
            state = state,
            filter = filter,
            items = items,
            onAdd = onAdd,
            onEdit = onEdit,
            onOpenDebt = onOpenDebt,
            onSignIn = onSignIn,
            onQuery = viewModel::setQuery,
            onType = viewModel::setType,
            onDelete = { id ->
                viewModel.delete(id)
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(deletedLabel, undoLabel, duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete(id)
                }
            },
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
internal fun HomeContent(
    state: HomeUiState,
    filter: HomeFilter,
    items: LazyPagingItems<HomeListItem>,
    onAdd: (UUID?) -> Unit,
    onEdit: (UUID) -> Unit,
    onOpenDebt: (UUID) -> Unit = {},
    onQuery: (String) -> Unit,
    onType: (TransactionType?) -> Unit,
    onDelete: (UUID) -> Unit,
    onSignIn: () -> Unit = {},
    hourOfDay: Int = LocalTime.now().hour,
    today: LocalDate = LocalDate.now(),
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = Spacing.md),
    ) {
        item(key = "greeting", contentType = "header") {
            Text(
                text = stringResource(greetingFor(hourOfDay)),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )
        }
        if (state.isGuest) {
            item(key = "guest", contentType = "header") { GuestBanner(onSignIn, Modifier.padding(Spacing.md, Spacing.sm)) }
        }
        item(key = "balance", contentType = "header") {
            BalanceCard(state, Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm))
        }
        item(key = "quick", contentType = "header") { QuickAdd(state.quickAdd, onAdd) }

        if (state.transactionCount == 0 && filter == HomeFilter()) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    glyph = ScribbleIcons.Wallet,
                    title = stringResource(R.string.feature_home_empty_title),
                    message = stringResource(R.string.feature_home_empty_message),
                )
            }
            return@LazyColumn
        }

        item(key = "filters", contentType = "header") { Filters(filter, onQuery, onType) }

        items(
            count = items.itemCount,
            key = items.itemKey {
                when (it) {
                    is HomeListItem.Day -> "day-${it.date}"
                    is HomeListItem.Row -> it.item.transaction.id.toString()
                }
            },
            contentType = items.itemContentType { if (it is HomeListItem.Day) "day" else "row" },
        ) { index ->
            when (val entry = items[index]) {
                is HomeListItem.Day -> DayHeader(entry.date, today)
                is HomeListItem.Row -> SwipeToDelete(onDelete = { onDelete(entry.item.transaction.id) }) {
                    TransactionRow(entry.item, onClick = {
                        val t = entry.item.transaction
                        t.debtId?.let(onOpenDebt) ?: onEdit(t.id)
                    })
                }
                null -> Spacer(Modifier.size(56.dp))
            }
        }

        if (items.itemCount == 0) {
            item(key = "no-match", contentType = "empty") {
                Text(
                    stringResource(R.string.feature_home_no_match),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Spacing.lg),
                )
            }
        }
    }
}

@Composable
private fun GuestBanner(onSignIn: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onSignIn,
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(Modifier.padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            ScribbleIcon(ScribbleIcons.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
            Text(
                stringResource(R.string.feature_home_guest_banner),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(start = Spacing.sm),
            )
        }
    }
}

@Composable
private fun BalanceCard(state: HomeUiState, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                stringResource(R.string.feature_home_total_balance),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AmountText(minorUnits = state.totalBalance, style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.size(Spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                MonthFigure(stringResource(R.string.feature_home_income), state.month.income, MoneyTheme.money.income)
                MonthFigure(stringResource(R.string.feature_home_spent), state.month.expense, MoneyTheme.money.expense)
            }
        }
    }
}

@Composable
private fun MonthFigure(label: String, amount: Long, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AmountText(minorUnits = amount, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

@Composable
private fun QuickAdd(categories: List<Category>, onAdd: (UUID?) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        items(categories, key = { it.id }) { c ->
            AssistChip(
                onClick = { onAdd(c.id) },
                label = { Text(c.name) },
                leadingIcon = {
                    ScribbleIcon(ScribbleIcons.forKey(c.icon), contentDescription = null, size = AssistChipDefaults.IconSize)
                },
            )
        }
    }
}

@Composable
private fun Filters(filter: HomeFilter, onQuery: (String) -> Unit, onType: (TransactionType?) -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        OutlinedTextField(
            value = filter.query,
            onValueChange = onQuery,
            placeholder = { Text(stringResource(R.string.feature_home_search)) },
            leadingIcon = { ScribbleIcon(ScribbleIcons.Search, contentDescription = null, size = 20.dp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            listOf(
                null to R.string.feature_home_filter_all,
                TransactionType.EXPENSE to R.string.feature_home_filter_expense,
                TransactionType.INCOME to R.string.feature_home_filter_income,
                TransactionType.TRANSFER to R.string.feature_home_filter_transfer,
            ).forEach { (type, label) ->
                FilterChip(selected = filter.type == type, onClick = { onType(type) }, label = { Text(stringResource(label)) })
            }
        }
    }
}

@Composable
private fun DayHeader(date: LocalDate, today: LocalDate) {
    val text = when (date) {
        today -> stringResource(R.string.feature_home_today)
        today.minusDays(1) -> stringResource(R.string.feature_home_yesterday)
        else -> date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    }
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = Spacing.md, top = Spacing.md, bottom = Spacing.xs),
    )
}

@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    // The list keeps a row's saved swipe state by its id, so a row brought back by Undo would come
    // back still swiped away (an empty red strip). Put it back in place whenever it shows again.
    LaunchedEffect(Unit) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) state.snapTo(SwipeToDismissBoxValue.Settled)
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete() },
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = Spacing.lg),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(stringResource(R.string.feature_home_delete), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) { content() }
}

@Composable
internal fun TransactionRow(item: TransactionListItem, onClick: () -> Unit) {
    val t = item.transaction
    val money = MoneyTheme.money
    val (sign, color) = when (t.type) {
        TransactionType.EXPENSE -> "-" to money.expense
        TransactionType.INCOME -> "+" to money.income
        TransactionType.TRANSFER -> "" to money.transfer
        // Lending money moves money but isn't spending or income.
        TransactionType.LEND -> "-" to money.transfer
        TransactionType.BORROW -> "+" to money.transfer
    }
    val title = when (t.type) {
        TransactionType.TRANSFER -> item.categoryName ?: stringResource(R.string.feature_home_transfer)
        TransactionType.LEND -> stringResource(R.string.feature_home_lend, t.payee.orEmpty())
        TransactionType.BORROW -> stringResource(R.string.feature_home_borrow, t.payee.orEmpty())
        else -> item.categoryName ?: stringResource(R.string.feature_home_uncategorised)
    }
    val subtitle = when (t.type) {
        TransactionType.TRANSFER -> "${item.sourceName} → ${item.destinationName}"
        TransactionType.EXPENSE, TransactionType.LEND -> listOfNotNull(t.note, item.sourceName).joinToString(" · ")
        TransactionType.INCOME, TransactionType.BORROW -> listOfNotNull(t.note, item.destinationName).joinToString(" · ")
    }
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (t.type == TransactionType.TRANSFER && item.categoryIcon == null) {
                CategoryIcon(iconKey = null, colorHex = null, glyph = ScribbleIcons.Repeat)
            } else {
                CategoryIcon(item.categoryIcon, item.categoryColor)
            }
            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                sign + formatMoney(t.amount, t.currency),
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = color,
            )
        }
    }
}

internal fun greetingFor(hour: Int): Int = when (hour) {
    in 5..11 -> R.string.feature_home_greeting_morning
    in 12..16 -> R.string.feature_home_greeting_afternoon
    else -> R.string.feature_home_greeting_evening
}
