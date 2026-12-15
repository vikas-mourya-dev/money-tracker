package com.vbm.money.tracker.feature.home

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vbm.money.tracker.core.designsystem.component.AmountText
import com.vbm.money.tracker.core.designsystem.component.EmptyState
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import java.time.LocalTime

/** Quick-add shortcuts: backend category icon key and its label. Real usage-based ranking comes in M1. */
private val quickAdd = listOf(
    "utensils" to R.string.feature_home_quick_food,
    "shopping-cart" to R.string.feature_home_quick_groceries,
    "bus" to R.string.feature_home_quick_transport,
    "shopping-bag" to R.string.feature_home_quick_shopping,
    "bolt" to R.string.feature_home_quick_bills,
)

@Composable
fun HomeScreen(
    onAddClick: (categoryKey: String?) -> Unit,
    modifier: Modifier = Modifier,
    hourOfDay: Int = LocalTime.now().hour,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            Text(
                text = stringResource(greetingFor(hourOfDay)),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = Spacing.md),
            )
        }
        item { BalanceCard(modifier = Modifier.padding(horizontal = Spacing.md)) }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(quickAdd, key = { it.first }) { (key, label) ->
                    AssistChip(
                        onClick = { onAddClick(key) },
                        label = { Text(stringResource(label)) },
                        leadingIcon = {
                            ScribbleIcon(ScribbleIcons.forKey(key), contentDescription = null, size = AssistChipDefaults.IconSize)
                        },
                    )
                }
            }
        }
        item {
            EmptyState(
                glyph = ScribbleIcons.Wallet,
                title = stringResource(R.string.feature_home_empty_title),
                message = stringResource(R.string.feature_home_empty_message),
            )
        }
    }
}

@Composable
private fun BalanceCard(modifier: Modifier = Modifier) {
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
            AmountText(minorUnits = 0L, style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.size(Spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                MonthFigure(stringResource(R.string.feature_home_income), MoneyTheme.money.income)
                MonthFigure(stringResource(R.string.feature_home_spent), MoneyTheme.money.expense)
            }
        }
    }
}

@Composable
private fun MonthFigure(label: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AmountText(minorUnits = 0L, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

internal fun greetingFor(hour: Int): Int = when (hour) {
    in 5..11 -> R.string.feature_home_greeting_morning
    in 12..16 -> R.string.feature_home_greeting_afternoon
    else -> R.string.feature_home_greeting_evening
}

@Preview(showBackground = true, widthDp = 400)
@Composable
private fun HomeScreenPreview() {
    MoneyTrackerTheme { HomeScreen(onAddClick = {}) }
}
