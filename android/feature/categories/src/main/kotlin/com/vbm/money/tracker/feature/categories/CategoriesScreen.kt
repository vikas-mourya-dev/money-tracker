package com.vbm.money.tracker.feature.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.IconToggleButton
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.data.ValidationException
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.GuestLimitDialog
import com.vbm.money.tracker.core.designsystem.component.parseHexColor
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.Category
import com.vbm.money.tracker.core.model.CategoryType
import com.vbm.money.tracker.core.model.GuestLimits

@Composable
fun CategoriesScreen(onBack: () -> Unit, viewModel: CategoriesViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    CategoriesContent(
        state, onBack, viewModel::setType, viewModel::startAdd, viewModel::startEdit, viewModel::setArchived,
        CategoryArrangeActions(viewModel::togglePin, viewModel::toggleHidden, viewModel::movePin),
    )
    state.editor?.let { CategoryEditorSheet(it, viewModel::edit, viewModel::saveEditor, viewModel::closeEditor) }
    if (state.limitReached) {
        GuestLimitDialog(
            title = stringResource(R.string.feature_categories_limit_title),
            message = stringResource(R.string.feature_categories_limit_message, GuestLimits.MAX_CUSTOM_CATEGORIES),
            dismissLabel = stringResource(R.string.feature_categories_ok),
            onDismiss = viewModel::dismissLimit,
        )
    }
}

/** Pin, hide and reorder: how the categories show in the add sheet. */
data class CategoryArrangeActions(
    val onTogglePin: (Category) -> Unit = {},
    val onToggleHidden: (Category) -> Unit = {},
    val onMove: (Category, Int) -> Unit = { _, _ -> },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CategoriesContent(
    state: CategoriesUiState,
    onBack: () -> Unit,
    onType: (CategoryType) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Category) -> Unit,
    onArchive: (Category, Boolean) -> Unit,
    arrange: CategoryArrangeActions = CategoryArrangeActions(),
) {
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(stringResource(R.string.feature_categories_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) { ScribbleIcon(ScribbleIcons.Back, stringResource(R.string.feature_categories_back)) }
                    },
                )
                val types = CategoryType.entries
                SecondaryTabRow(selectedTabIndex = types.indexOf(state.type)) {
                    types.forEach { t ->
                        Tab(selected = state.type == t, onClick = { onType(t) }, text = {
                            Text(stringResource(t.label))
                        })
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { ScribbleIcon(ScribbleIcons.Add, null) },
                text = { Text(stringResource(R.string.feature_categories_add)) },
            )
        },
    ) { padding ->
        val pinned = state.categories.filter { it.pinned }.sortedBy { it.pinOrder }
        val (mine, system) = state.categories.filter { !it.pinned }.partition { !it.isSystem }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
            item(key = "hint") {
                Text(
                    stringResource(R.string.feature_categories_arrange_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                )
            }
            if (pinned.isNotEmpty()) {
                item(key = "pinned") { Section(stringResource(R.string.feature_categories_pinned)) }
                itemsIndexed(pinned, key = { _, c -> "p" + c.id }) { i, c ->
                    ListItem(
                        onClick = { onEdit(c) },
                        leadingContent = { CategoryIcon(c.icon, c.color) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { arrange.onMove(c, -1) }, enabled = i > 0) {
                                    ScribbleIcon(ScribbleIcons.ArrowUp, stringResource(R.string.feature_categories_move_up, c.name))
                                }
                                IconButton(onClick = { arrange.onMove(c, 1) }, enabled = i < pinned.lastIndex) {
                                    ScribbleIcon(ScribbleIcons.ArrowDown, stringResource(R.string.feature_categories_move_down, c.name))
                                }
                                PinButton(c, arrange.onTogglePin)
                            }
                        },
                    ) { Text(c.name) }
                }
            }
            if (mine.isNotEmpty()) {
                item(key = "mine") { Section(stringResource(R.string.feature_categories_mine)) }
                items(mine, key = { it.id }) { c ->
                    ListItem(
                        onClick = { onEdit(c) },
                        leadingContent = { CategoryIcon(c.icon, c.color) },
                        supportingContent = status(c),
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!c.archived) {
                                    PinButton(c, arrange.onTogglePin)
                                    HideButton(c, arrange.onToggleHidden)
                                }
                                TextButton(onClick = { onArchive(c, !c.archived) }) {
                                    Text(stringResource(if (c.archived) R.string.feature_categories_restore else R.string.feature_categories_archive))
                                }
                            }
                        },
                    ) { Text(c.name) }
                }
            }
            if (system.isNotEmpty()) {
                item(key = "system") { Section(stringResource(R.string.feature_categories_built_in)) }
                items(system, key = { it.id }) { c ->
                    ListItem(
                        leadingContent = { CategoryIcon(c.icon, c.color) },
                        supportingContent = status(c),
                        trailingContent = {
                            Row {
                                PinButton(c, arrange.onTogglePin)
                                HideButton(c, arrange.onToggleHidden)
                            }
                        },
                    ) { Text(c.name) }
                }
            }
        }
    }
}

private fun status(c: Category): (@Composable () -> Unit)? = when {
    c.archived -> ({ Text(stringResource(R.string.feature_categories_archived)) })
    c.hidden -> ({ Text(stringResource(R.string.feature_categories_hidden)) })
    else -> null
}

@Composable
private fun PinButton(c: Category, onToggle: (Category) -> Unit) {
    IconToggleButton(checked = c.pinned, onCheckedChange = { onToggle(c) }) {
        ScribbleIcon(
            ScribbleIcons.Pin,
            stringResource(if (c.pinned) R.string.feature_categories_unpin else R.string.feature_categories_pin, c.name),
            tint = if (c.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HideButton(c: Category, onToggle: (Category) -> Unit) {
    IconToggleButton(checked = c.hidden, onCheckedChange = { onToggle(c) }) {
        ScribbleIcon(
            if (c.hidden) ScribbleIcons.EyeOff else ScribbleIcons.Eye,
            stringResource(if (c.hidden) R.string.feature_categories_show else R.string.feature_categories_hide, c.name),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val CategoryType.label: Int
    get() = when (this) {
        CategoryType.EXPENSE -> R.string.feature_categories_expense
        CategoryType.INCOME -> R.string.feature_categories_income
        CategoryType.TRANSFER -> R.string.feature_categories_transfer
        CategoryType.DEBT -> R.string.feature_categories_debt
    }

@Composable
private fun Section(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Spacing.md, top = Spacing.lg, bottom = Spacing.xs),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditorSheet(
    editor: CategoryEditor,
    onChange: ((CategoryEditor) -> CategoryEditor) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.lg).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(if (editor.id == null) R.string.feature_categories_add else R.string.feature_categories_edit),
                style = MaterialTheme.typography.titleLarge,
            )
            OutlinedTextField(
                value = editor.name,
                onValueChange = { v -> onChange { it.copy(name = v.take(100)) } },
                label = { Text(stringResource(R.string.feature_categories_name)) },
                leadingIcon = { CategoryIcon(editor.icon, editor.color, size = 32.dp) },
                singleLine = true,
                isError = editor.error != null,
                supportingText = editor.error?.let {
                    { Text(stringResource(if (it == ValidationException.Reason.NAME_TAKEN) R.string.feature_categories_error_taken else R.string.feature_categories_error_blank)) }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.feature_categories_icon), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                ScribbleIcons.pickable.forEach { (key, glyph) ->
                    val selected = editor.icon == key
                    Box(
                        Modifier
                            .size(44.dp)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                RoundedCornerShape(12.dp),
                            )
                            .selectable(selected, role = Role.RadioButton) { onChange { it.copy(icon = key) } },
                        contentAlignment = Alignment.Center,
                    ) { ScribbleIcon(glyph, contentDescription = key) }
                }
            }
            Text(stringResource(R.string.feature_categories_color), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                CATEGORY_COLORS.forEach { hex ->
                    val selected = editor.color == hex
                    Box(
                        Modifier
                            .size(36.dp)
                            .border(2.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                            .padding(4.dp)
                            .background(parseHexColor(hex) ?: Color.Gray, CircleShape)
                            .selectable(selected, role = Role.RadioButton) { onChange { it.copy(color = hex) } },
                    )
                }
            }
            Button(onClick = onSave, enabled = editor.name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.feature_categories_save))
            }
        }
    }
}
