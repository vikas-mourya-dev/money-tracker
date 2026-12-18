package com.vbm.money.tracker.feature.sources

import com.vbm.money.tracker.core.designsystem.component.MoneyFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.data.ValidationException
import com.vbm.money.tracker.core.designsystem.component.AmountText
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.GuestLimitDialog
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.GuestLimits
import com.vbm.money.tracker.core.model.MoneyDefaults

@Composable
fun SourcesScreen(onBack: () -> Unit, addNew: Boolean = false, viewModel: SourcesViewModel = hiltViewModel()) {
    androidx.compose.runtime.LaunchedEffect(addNew) { if (addNew) viewModel.startAddOnce() }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SourcesContent(
        state = state,
        onBack = onBack,
        onAdd = viewModel::startAdd,
        onEdit = viewModel::startEdit,
        onDefaultSource = { viewModel.setDefaultSource(it.id) },
        onDefaultDestination = { viewModel.setDefaultDestination(it.id) },
        onArchive = viewModel::setArchived,
    )
    state.editor?.let { editor ->
        SourceEditorSheet(editor, onChange = viewModel::edit, onSave = viewModel::saveEditor, onDismiss = viewModel::closeEditor)
    }
    if (state.limitReached) {
        GuestLimitDialog(
            title = stringResource(R.string.feature_sources_limit_title),
            message = stringResource(R.string.feature_sources_limit_message, GuestLimits.MAX_SOURCES),
            dismissLabel = stringResource(R.string.feature_sources_ok),
            onDismiss = viewModel::dismissLimit,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourcesContent(
    state: SourcesUiState,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Account) -> Unit,
    onDefaultSource: (Account) -> Unit,
    onDefaultDestination: (Account) -> Unit,
    onArchive: (Account, Boolean) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_sources_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        ScribbleIcon(ScribbleIcons.Back, stringResource(R.string.feature_sources_back))
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { ScribbleIcon(ScribbleIcons.Add, null) },
                text = { Text(stringResource(R.string.feature_sources_add)) },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Spacing.md, Spacing.sm, Spacing.md, 96.dp),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            items(state.active, key = { it.id }) { a ->
                SourceCard(a, state.defaults, onEdit, onDefaultSource, onDefaultDestination, onArchive)
            }
            if (state.archived.isNotEmpty()) {
                item(key = "archived") {
                    Text(
                        stringResource(R.string.feature_sources_archived),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.md),
                    )
                }
                items(state.archived, key = { it.id }) { a ->
                    SourceCard(a, state.defaults, onEdit, onDefaultSource, onDefaultDestination, onArchive)
                }
            }
        }
    }
}

@Composable
private fun SourceCard(
    account: Account,
    defaults: MoneyDefaults,
    onEdit: (Account) -> Unit,
    onDefaultSource: (Account) -> Unit,
    onDefaultDestination: (Account) -> Unit,
    onArchive: (Account, Boolean) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = { menu = true },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            CategoryIcon(account.type.name.lowercase(), account.color, size = 48.dp)
            Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                Text(account.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(account.type.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (defaults.defaultSourceId == account.id) {
                        SuggestionChip(onClick = {}, label = { Text(stringResource(R.string.feature_sources_badge_pays)) })
                    }
                    if (defaults.defaultDestinationId == account.id) {
                        SuggestionChip(onClick = {}, label = { Text(stringResource(R.string.feature_sources_badge_receives)) })
                    }
                }
            }
            AmountText(
                account.currentBalance,
                style = MaterialTheme.typography.titleLarge,
                color = if (account.currentBalance < 0) MoneyTheme.money.expense else MaterialTheme.colorScheme.onSurface,
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text(stringResource(R.string.feature_sources_edit)) }, onClick = { menu = false; onEdit(account) })
            if (!account.archived) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.feature_sources_make_default_source)) },
                    onClick = { menu = false; onDefaultSource(account) },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.feature_sources_make_default_destination)) },
                    onClick = { menu = false; onDefaultDestination(account) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(if (account.archived) R.string.feature_sources_unarchive else R.string.feature_sources_archive)) },
                onClick = { menu = false; onArchive(account, !account.archived) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SourceEditorSheet(
    editor: SourceEditor,
    onChange: ((SourceEditor) -> SourceEditor) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(if (editor.id == null) R.string.feature_sources_add else R.string.feature_sources_edit),
                style = MaterialTheme.typography.titleLarge,
            )
            OutlinedTextField(
                value = editor.name,
                onValueChange = { v -> onChange { it.copy(name = v.take(100)) } },
                label = { Text(stringResource(R.string.feature_sources_name)) },
                singleLine = true,
                isError = editor.error != null,
                supportingText = editor.error?.let { { Text(stringResource(it.message)) } },
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                AccountType.entries.forEach { t ->
                    FilterChip(
                        selected = editor.type == t,
                        onClick = { onChange { it.copy(type = t) } },
                        label = { Text(stringResource(t.label)) },
                        leadingIcon = { ScribbleIcon(ScribbleIcons.forKey(t.name.lowercase()), null, size = 18.dp) },
                    )
                }
            }
            OutlinedTextField(
                value = editor.openingBalance,
                onValueChange = { v -> onChange { it.copy(openingBalance = v.filter { c -> c.isDigit() || c == '.' || c == '-' }.take(15)) } },
                label = { Text(stringResource(R.string.feature_sources_opening_balance)) },
                prefix = { Text(MoneyFormat.symbol) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = onSave, enabled = editor.name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.feature_sources_save))
            }
        }
    }
}

internal val AccountType.label: Int
    get() = when (this) {
        AccountType.CASH -> R.string.feature_sources_type_cash
        AccountType.BANK -> R.string.feature_sources_type_bank
        AccountType.CARD -> R.string.feature_sources_type_card
        AccountType.WALLET -> R.string.feature_sources_type_wallet
        AccountType.LOAN -> R.string.feature_sources_type_loan
        AccountType.INVESTMENT -> R.string.feature_sources_type_investment
    }

private val ValidationException.Reason.message: Int
    get() = when (this) {
        ValidationException.Reason.NAME_TAKEN -> R.string.feature_sources_error_taken
        else -> R.string.feature_sources_error_blank
    }
