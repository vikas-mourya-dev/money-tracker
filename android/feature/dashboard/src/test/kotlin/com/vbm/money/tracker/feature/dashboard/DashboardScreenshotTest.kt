package com.vbm.money.tracker.feature.dashboard

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.data.insightsFor
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.PeriodTotals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h2200dp-xhdpi")
class DashboardScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun state(empty: Boolean = false): DashboardUiState {
        val report = if (empty) {
            sampleReport().copy(
                totals = PeriodTotals(0, 0), expenseByCategory = emptyList(), incomeByCategory = emptyList(), transactionCount = 0,
            )
        } else {
            sampleReport()
        }
        return DashboardUiState(
            month = YearMonth.of(2026, 12),
            today = sampleToday,
            netWorth = sampleAccounts.sumOf { it.currentBalance },
            accounts = sampleAccounts,
            report = report,
            insights = insightsFor(report, sampleToday),
            canGoBack = true,
            canGoForward = false,
        )
    }

    private fun shot(name: String, state: DashboardUiState, theme: ColorTheme, dark: Boolean) {
        compose.setContent {
            MoneyTrackerTheme(Appearance(colorTheme = theme), darkTheme = dark) {
                Surface { DashboardContent(state, {}, {}, {}, {}) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/dashboard/$name.png")
    }

    @Test fun mintLight() = shot("dashboard_mint_light", state(), ColorTheme.MINT, dark = false)

    @Test fun sunsetDark() = shot("dashboard_sunset_dark", state(), ColorTheme.SUNSET, dark = true)

    @Test fun emptyMonth() = shot("dashboard_empty_light", state(empty = true), ColorTheme.OCEAN, dark = false)

}
