package com.vbm.money.tracker.feature.debts

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.data.DebtTotals
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.Debt
import com.vbm.money.tracker.core.model.DebtDirection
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
@Config(sdk = [36], qualifiers = "w400dp-h1000dp-xhdpi")
class DebtsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun debt(n: Long, person: String, dir: DebtDirection, amount: Long, repaid: Long, icon: String, color: String, due: LocalDate? = null, settled: Boolean = false) =
        Debt(
            UUID(0, n), person, dir, amount, repaid, UUID(1, n), null, icon, color,
            Instant.parse("2026-12-01T06:00:00Z"), due, null, if (settled) Instant.parse("2026-12-10T06:00:00Z") else null,
        )

    private val list = listOf(
        debt(1, "Ravi", DebtDirection.LENT, 5_000_00, 2_000_00, "users", "#00897B", LocalDate.of(2027, 1, 31)),
        debt(2, "Priya", DebtDirection.LENT, 1_200_00, 0, "users", "#00897B"),
        debt(3, "Mom", DebtDirection.BORROWED, 30_000_00, 10_000_00, "home-heart", "#D81B60", LocalDate.of(2026, 12, 10)),
        debt(4, "Arjun", DebtDirection.LENT, 800_00, 800_00, "users", "#00897B", settled = true),
    )

    private fun shot(name: String, state: DebtsUiState, theme: ColorTheme, dark: Boolean) {
        compose.setContent {
            MoneyTrackerTheme(Appearance(colorTheme = theme), darkTheme = dark) {
                Surface { DebtsContent(state, DebtActions(), ZoneId.of("Asia/Kolkata")) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/debts/$name.png")
    }

    @Test fun list() = shot(
        "debts_ocean_light",
        DebtsUiState(loading = false, debts = list, totals = DebtTotals(owedToYou = 4_200_00, youOwe = 20_000_00)),
        ColorTheme.OCEAN,
        false,
    )

    @Test fun empty() = shot("debts_empty_grape_dark", DebtsUiState(loading = false), ColorTheme.GRAPE, true)
}
