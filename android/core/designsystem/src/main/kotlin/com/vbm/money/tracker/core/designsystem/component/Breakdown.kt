package com.vbm.money.tracker.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vbm.money.tracker.core.designsystem.chart.ChartSlice
import com.vbm.money.tracker.core.designsystem.chart.ShareBar
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.CategoryShare

/** Whole-number percent of [part] in [total], never more than 100. */
fun percentOf(part: Long, total: Long): Int = if (total <= 0) 0 else ((part * 100 + total / 2) / total).toInt().coerceIn(0, 100)

/** The top [maxSlices] categories as donut slices, the rest folded into one grey "other" slice. */
@Composable
fun categorySlices(shares: List<CategoryShare>, otherLabel: String, maxSlices: Int = 5): List<ChartSlice> {
    val top = shares.take(maxSlices).map { ChartSlice(it.amount, accentFor(it.color), it.name) }
    val rest = shares.drop(maxSlices).sumOf { it.amount }
    val other = if (rest > 0) listOf(ChartSlice(rest, MaterialTheme.colorScheme.outline, otherLabel)) else emptyList()
    return top + other
}

/** TalkBack text for a breakdown: "Food 42%, Rent 30%, …". */
fun describeShares(shares: List<CategoryShare>, total: Long, limit: Int = 6): String =
    shares.take(limit).joinToString(", ") { "${it.name} ${percentOf(it.amount, total)}%" }

/**
 * One row per category: icon, name, how many entries, amount, share of [total] and a bar.
 * This doubles as the list view of the donut chart for screen reader users.
 */
@Composable
fun CategoryShareRow(
    share: CategoryShare,
    total: Long,
    countLabel: String,
    modifier: Modifier = Modifier,
) {
    val percent = percentOf(share.amount, total)
    val accent = accentFor(share.color)
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs)
            .clearAndSetSemantics { contentDescription = "${share.name}, ${formatMoney(share.amount)}, $percent%, $countLabel" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        CategoryIcon(
            share.icon,
            share.color,
            size = 36.dp,
            glyph = if (share.categoryId == null) ScribbleIcons.More else ScribbleIcons.forKey(share.icon),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    share.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                AmountText(share.amount, style = MaterialTheme.typography.bodyLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    countLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text("$percent%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ShareBar(percent / 100f, accent)
        }
    }
}
