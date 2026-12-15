package com.vbm.money.tracker.feature.more

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.designsystem.icon.ScribbleGlyph
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.designsystem.theme.seed
import com.vbm.money.tracker.core.designsystem.theme.supportsDynamicColor
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.ThemeMode

@Composable
fun MoreScreen(
    onOpenSources: () -> Unit,
    onOpenCategories: () -> Unit,
    onSignIn: (signUp: Boolean) -> Unit,
    onSignedOut: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSupport: () -> Unit,
    viewModel: MoreViewModel = hiltViewModel(),
) {
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    MoreContent(
        appearance = appearance,
        account = account,
        accountActions = AccountActions(
            onSignIn = { onSignIn(false) },
            onCreateAccount = { onSignIn(true) },
            onSyncNow = viewModel::syncNow,
            onSignOut = { viewModel.signOut(onSignedOut) },
            onServerAddress = viewModel::setServerAddress,
        ),
        onOpenSources = onOpenSources,
        onOpenCategories = onOpenCategories,
        onThemeMode = viewModel::setThemeMode,
        onColorTheme = viewModel::setColorTheme,
        onDynamicColor = viewModel::setDynamicColor,
        onAmoledBlack = viewModel::setAmoledBlack,
        onOpenSettings = onOpenSettings,
        onOpenSupport = onOpenSupport,
    )
}

/** Sections that arrive in later milestones; shown so the layout is real, but not tappable yet. */
private val comingSoon = listOf(
    Triple(ScribbleIcons.Investment, R.string.feature_more_budgets, R.string.feature_more_budgets_sub),
    Triple(ScribbleIcons.Bills, R.string.feature_more_recurring, R.string.feature_more_recurring_sub),
)

@Composable
internal fun MoreContent(
    appearance: Appearance,
    account: AccountUi,
    accountActions: AccountActions,
    onOpenSources: () -> Unit,
    onOpenCategories: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onColorTheme: (ColorTheme) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onAmoledBlack: (Boolean) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenSupport: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = Spacing.md)) {
        item(key = "account") { AccountSection(account, accountActions) }
        item { SectionTitle(stringResource(R.string.feature_more_manage)) }
        item(key = "sources") {
            NavRow(ScribbleIcons.Wallet, stringResource(R.string.feature_more_sources), stringResource(R.string.feature_more_sources_sub), onOpenSources)
        }
        item(key = "categories") {
            NavRow(ScribbleIcons.Shopping, stringResource(R.string.feature_more_categories), stringResource(R.string.feature_more_categories_sub), onOpenCategories)
        }
        comingSoon.forEach { (glyph, title, sub) ->
            item(key = title) { ComingSoonRow(glyph, stringResource(title), stringResource(sub)) }
        }
        item { SectionTitle(stringResource(R.string.feature_more_app)) }
        item(key = "settings") {
            NavRow(ScribbleIcons.Settings, stringResource(R.string.feature_more_settings), stringResource(R.string.feature_more_settings_sub), onOpenSettings)
        }
        item(key = "support") {
            NavRow(ScribbleIcons.Support, stringResource(R.string.feature_more_support), stringResource(R.string.feature_more_support_sub), onOpenSupport)
        }

        item { SectionTitle(stringResource(R.string.feature_more_appearance)) }
        item {
            val modes = ThemeMode.entries
            SingleChoiceSegmentedButtonRow(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.md, vertical = Spacing.sm),
            ) {
                modes.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = appearance.themeMode == mode,
                        onClick = { onThemeMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                    ) { Text(stringResource(mode.label)) }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.feature_more_color_theme),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(start = Spacing.md, top = Spacing.md, bottom = Spacing.sm),
            )
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ColorTheme.entries.forEach { theme ->
                    Swatch(
                        color = theme.seed,
                        label = stringResource(theme.label),
                        selected = !appearance.useDynamicColor && appearance.colorTheme == theme,
                        onClick = { onColorTheme(theme) },
                    )
                }
            }
        }
        if (supportsDynamicColor) {
            item {
                SwitchRow(
                    stringResource(R.string.feature_more_dynamic_color),
                    stringResource(R.string.feature_more_dynamic_color_sub),
                    appearance.useDynamicColor,
                    onDynamicColor,
                )
            }
        }
        item {
            SwitchRow(
                stringResource(R.string.feature_more_amoled),
                stringResource(R.string.feature_more_amoled_sub),
                appearance.amoledBlack,
                onAmoledBlack,
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Spacing.md, top = Spacing.lg, bottom = Spacing.xs),
    )
}

@Composable
private fun NavRow(glyph: ScribbleGlyph, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        onClick = onClick,
        supportingContent = { Text(subtitle) },
        leadingContent = { ScribbleIcon(glyph, contentDescription = null) },
    ) { Text(title) }
}

@Composable
private fun ComingSoonRow(glyph: ScribbleGlyph, title: String, subtitle: String) {
    ListItem(
        supportingContent = { Text(subtitle) },
        leadingContent = { ScribbleIcon(glyph, contentDescription = null) },
        trailingContent = {
            Text(
                stringResource(R.string.feature_more_soon),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) { Text(title) }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        onClick = { onChange(!checked) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    ) { Text(title) }
}

@Composable
private fun Swatch(color: Color, label: String, selected: Boolean, onClick: () -> Unit) {
    val ring by animateColorAsState(if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent)
    val inner by animateDpAsState(if (selected) 30.dp else 36.dp)
    Box(
        modifier = Modifier
            .size(44.dp)
            .border(2.dp, ring, CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(inner).background(color, CircleShape), contentAlignment = Alignment.Center) {
            if (selected) ScribbleIcon(ScribbleIcons.Check, contentDescription = label, tint = Color.White, size = 18.dp)
        }
    }
}

private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.feature_more_mode_system
        ThemeMode.LIGHT -> R.string.feature_more_mode_light
        ThemeMode.DARK -> R.string.feature_more_mode_dark
    }

private val ColorTheme.label: Int
    get() = when (this) {
        ColorTheme.MINT -> R.string.feature_more_theme_mint
        ColorTheme.OCEAN -> R.string.feature_more_theme_ocean
        ColorTheme.SUNSET -> R.string.feature_more_theme_sunset
        ColorTheme.GRAPE -> R.string.feature_more_theme_grape
        ColorTheme.GRAPHITE -> R.string.feature_more_theme_graphite
        ColorTheme.ROSE -> R.string.feature_more_theme_rose
    }

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun MorePreview() {
    MoneyTrackerTheme {
        MoreContent(Appearance(), AccountUi(), AccountActions(), {}, {}, {}, {}, {}, {})
    }
}
