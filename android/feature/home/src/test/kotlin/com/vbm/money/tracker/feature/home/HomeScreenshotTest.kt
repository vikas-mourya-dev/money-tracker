package com.vbm.money.tracker.feature.home

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.PeriodTotals
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h900dp-xhdpi")
class HomeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, appearance: Appearance, dark: Boolean, empty: Boolean) {
        val page = if (empty) PagingData.empty() else PagingData.from(sampleItems).withDayHeaders(ZoneId.of("Asia/Kolkata"))
        val state = if (empty) {
            HomeUiState(quickAdd = sampleQuickAdd)
        } else {
            HomeUiState(
                totalBalance = 4_215_050,
                month = PeriodTotals(income = 8_500_000, expense = 1_942_000),
                quickAdd = sampleQuickAdd,
                transactionCount = sampleItems.size,
            )
        }
        compose.setContent {
            MoneyTrackerTheme(appearance, darkTheme = dark) {
                Surface {
                    HomeContent(
                        state = state,
                        filter = HomeFilter(),
                        items = flowOf(page).collectAsLazyPagingItems(),
                        onAdd = {}, onEdit = {}, onQuery = {}, onType = {}, onDelete = {},
                        hourOfDay = 9,
                        today = java.time.LocalDate.of(2026, 12, 15),
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/home/home_$name.png")
    }

    @Test
    fun withTransactions() = shot("mint_light", Appearance(colorTheme = ColorTheme.MINT), dark = false, empty = false)

    @Test
    fun withTransactionsDark() = shot("ocean_dark", Appearance(colorTheme = ColorTheme.OCEAN), dark = true, empty = false)

    @Test
    fun firstRun() = shot("empty_light", Appearance(colorTheme = ColorTheme.MINT), dark = false, empty = true)
}
