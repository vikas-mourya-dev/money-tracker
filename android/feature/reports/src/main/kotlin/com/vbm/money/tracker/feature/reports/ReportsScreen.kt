package com.vbm.money.tracker.feature.reports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.vbm.money.tracker.core.designsystem.component.EmptyState
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme

@Composable
fun ReportsScreen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(
            glyph = ScribbleIcons.Reports,
            title = stringResource(R.string.feature_reports_title),
            message = stringResource(R.string.feature_reports_coming_soon),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ReportsScreenPreview() {
    MoneyTrackerTheme { ReportsScreen() }
}
