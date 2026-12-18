package com.vbm.money.tracker.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vbm.money.tracker.core.designsystem.theme.MoneyTheme
import com.vbm.money.tracker.core.model.BudgetProgress

/** The colour of a budget: theme colour while fine, amber past its alert level, red once over. */
@Composable
fun budgetColor(p: BudgetProgress): Color = when {
    p.exceeded -> MaterialTheme.colorScheme.error
    p.overThreshold -> MoneyTheme.money.warning
    else -> MaterialTheme.colorScheme.primary
}

/** A rounded bar that fills as the budget is used. [description] is read out by screen readers. */
@Composable
fun BudgetBar(p: BudgetProgress, description: String, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val fill by animateFloatAsState((p.spent.toFloat() / p.budget.amount.coerceAtLeast(1)).coerceIn(0f, 1f), label = "budget")
    LinearProgressIndicator(
        progress = { fill },
        color = budgetColor(p),
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
        drawStopIndicator = {},
        modifier = modifier.fillMaxWidth().height(height).semantics { contentDescription = description },
    )
}
