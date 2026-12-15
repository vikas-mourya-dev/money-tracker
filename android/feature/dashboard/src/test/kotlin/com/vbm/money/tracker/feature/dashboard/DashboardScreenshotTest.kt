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
import com.vbm.money.tracker.core.model.Budget
import com.vbm.money.tracker.core.model.BudgetPeriod
import com.vbm.money.tracker.core.model.BudgetProgress
import com.vbm.money.tracker.core.model.PeriodTotals
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.core.model.UpcomingPayment
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h2400dp-xhdpi")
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
            budgets = if (empty) emptyList() else sampleBudgets,
            upcoming = if (empty) emptyList() else sampleUpcoming,
        )
    }

    private fun budget(name: String?, icon: String?, amount: Long, spent: Long, period: BudgetPeriod = BudgetPeriod.MONTHLY) =
        BudgetProgress(
            Budget(UUID.randomUUID(), name?.let { UUID.randomUUID() }, name, icon, null, period, amount, 80, true),
            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), spent,
        )

    private val sampleBudgets = listOf(
        budget("Food and dining", "utensils", 8_000_00, 7_400_00),
        budget(null, null, 40_000_00, 26_500_00),
        budget("Shopping", "shopping-bag", 5_000_00, 5_600_00),
    )

    private val sampleUpcoming = listOf(
        UpcomingPayment(UUID.randomUUID(), Instant.parse("2026-12-17T00:30:00Z"), TransactionType.EXPENSE, 649_00, "Netflix"),
        UpcomingPayment(UUID.randomUUID(), Instant.parse("2026-12-20T00:30:00Z"), TransactionType.EXPENSE, 18_000_00, "Rent"),
    )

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
