package com.vbm.money.tracker.feature.planning

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Account
import com.vbm.money.tracker.core.model.AccountType
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.Budget
import com.vbm.money.tracker.core.model.BudgetPeriod
import com.vbm.money.tracker.core.model.BudgetProgress
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.Frequency
import com.vbm.money.tracker.core.model.RecurringRule
import com.vbm.money.tracker.core.model.TransactionType
import com.vbm.money.tracker.core.model.UpcomingPayment
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h1400dp-xhdpi")
class PlanningScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val zone = ZoneId.of("Asia/Kolkata")

    private fun budget(name: String?, icon: String?, amount: Long, spent: Long, period: BudgetPeriod = BudgetPeriod.MONTHLY) =
        BudgetProgress(
            Budget(UUID.randomUUID(), name?.let { UUID.randomUUID() }, name, icon, null, period, amount, 80, true),
            period.startOf(LocalDate.of(2026, 12, 15)),
            period.endAfter(period.startOf(LocalDate.of(2026, 12, 15))).minusDays(1),
            spent,
        )

    private val bank = Account(UUID.randomUUID(), "HDFC", AccountType.BANK, "INR", 0, 0, null, null, false)

    private fun rule(payee: String, amount: Long, frequency: Frequency, next: String, active: Boolean = true, type: TransactionType = TransactionType.EXPENSE) =
        RecurringRule(
            UUID.randomUUID(), type, amount,
            if (type == TransactionType.INCOME) null else bank.id, if (type == TransactionType.INCOME) bank.id else null,
            null, payee, null, frequency, 1, Instant.parse(next), null, active,
        )

    private fun shot(name: String, theme: ColorTheme, dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            MoneyTrackerTheme(Appearance(colorTheme = theme), darkTheme = dark) { Surface { content() } }
        }
        compose.onRoot().captureRoboImage("screenshots/planning/$name.png")
    }

    @Test fun budgetsSignedIn() = shot("budgets_ocean_light", ColorTheme.OCEAN, false) {
        BudgetsContent(
            BudgetsUiState(
                loading = false, guest = false,
                budgets = listOf(
                    budget("Shopping", "shopping-bag", 5_000_00, 5_600_00),
                    budget("Food and dining", "utensils", 8_000_00, 6_900_00),
                    budget(null, null, 40_000_00, 21_500_00),
                    budget("Fuel", "gas-pump", 1_500_00, 300_00, BudgetPeriod.WEEKLY),
                ),
            ),
            BudgetActions(),
        )
    }

    @Test fun budgetsGuestEmpty() = shot("budgets_guest_grape_dark", ColorTheme.GRAPE, true) {
        BudgetsContent(BudgetsUiState(loading = false, guest = true), BudgetActions())
    }

    @Test fun recurringList() = shot("recurring_mint_light", ColorTheme.MINT, false) {
        RecurringContent(
            RecurringUiState(
                loading = false,
                accounts = listOf(bank),
                rules = listOf(
                    rule("Netflix", 649_00, Frequency.MONTHLY, "2026-12-17T00:30:00Z"),
                    rule("Rent", 18_000_00, Frequency.MONTHLY, "2026-12-20T00:30:00Z"),
                    rule("Salary", 85_000_00, Frequency.MONTHLY, "2027-01-01T00:30:00Z", type = TransactionType.INCOME),
                    rule("Gym", 1_200_00, Frequency.MONTHLY, "2027-01-05T00:30:00Z", active = false),
                ),
                upcoming = listOf(
                    UpcomingPayment(UUID.randomUUID(), Instant.parse("2026-12-17T00:30:00Z"), TransactionType.EXPENSE, 649_00, "Netflix"),
                    UpcomingPayment(UUID.randomUUID(), Instant.parse("2026-12-20T00:30:00Z"), TransactionType.EXPENSE, 18_000_00, "Rent"),
                ),
            ),
            RecurringActions(),
            zone,
        )
    }

    @Test fun recurringGuest() = shot("recurring_guest_sunset_light", ColorTheme.SUNSET, false) {
        RecurringContent(RecurringUiState(guest = true, loading = false), RecurringActions(), zone)
    }

    @Test fun budgetEditor() = shot("budget_editor_ocean_dark", ColorTheme.OCEAN, true) {
        BudgetsContent(
            BudgetsUiState(
                loading = false, guest = false,
                editor = BudgetEditor(period = BudgetPeriod.MONTHLY, amount = "8000", alertThresholdPct = 80),
            ),
            BudgetActions(),
        )
    }
}
