package com.vbm.money.tracker.feature.reports

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vbm.money.tracker.core.designsystem.theme.MoneyTrackerTheme
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.DateSpan
import com.vbm.money.tracker.core.model.MonthTotals
import com.vbm.money.tracker.core.model.ReportPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w400dp-h2000dp-xhdpi")
class ReportsTest {
    @get:Rule
    val compose = createComposeRule()

    private val december = DateSpan.month(YearMonth.of(2026, 12))
    private val trend = (0 until 12).map { i ->
        val m = YearMonth.of(2026, 1).plusMonths(i.toLong())
        MonthTotals(m, if (i >= 3) 85_000_00 else 0, if (i >= 3) (26_000_00L + (i % 4) * 3_100_00) else 0)
    }

    private fun state(tab: ReportTab, guest: Boolean = false) = ReportsUiState(
        period = ReportPeriod.MONTH,
        span = december,
        tab = tab,
        report = sampleReport(december).copy(limitedForGuest = guest),
        bars = ReportsViewModel.barsFor(sampleReport(december).daily, december, sampleToday),
        trend = trend,
        canGoBack = true,
        canGoForward = false,
        earliestAllowed = if (guest) LocalDate.of(2026, 9, 17) else null,
        today = sampleToday,
    )

    private fun shot(name: String, state: ReportsUiState, theme: ColorTheme, dark: Boolean) {
        compose.setContent {
            MoneyTrackerTheme(Appearance(colorTheme = theme), darkTheme = dark) {
                Surface { ReportsContent(state, {}, {}, {}, {}, {}, {}) }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/reports/$name.png")
    }

    @Test fun spendingLight() = shot("reports_spending_ocean_light", state(ReportTab.SPENDING), ColorTheme.OCEAN, false)

    @Test fun trendDark() = shot("reports_trend_grape_dark", state(ReportTab.TREND, guest = true), ColorTheme.GRAPE, true)

    @Test fun sourcesLight() = shot("reports_sources_rose_light", state(ReportTab.SOURCES), ColorTheme.ROSE, false)

    @Test
    fun barsAreDailyForShortSpansAndMonthlyForLongOnes() {
        val daily = sampleReport(december).daily
        val bars = ReportsViewModel.barsFor(daily, december, sampleToday)
        assertEquals(31, bars.size)
        assertTrue(bars[14].isCurrent)
        val week = DateSpan.week(sampleToday)
        assertEquals("Mon", ReportsViewModel.barsFor(sampleReport(week).daily, week, sampleToday).first().label)
        val year = DateSpan.year(2026)
        val monthly = ReportsViewModel.barsFor(sampleReport(year).daily, year, sampleToday)
        assertEquals(12, monthly.size)
        assertEquals("Dec", monthly.last().label)
    }

    @Test
    fun labelsReadNaturally() {
        assertEquals("December 2026", spanLabel(december))
        assertEquals("2026", spanLabel(DateSpan.year(2026)))
        assertEquals("14 Dec – 20 Dec 2026", spanLabel(DateSpan.week(sampleToday)))
        assertEquals(DateSpan.week(sampleToday), ReportsViewModel.spanFor(ReportPeriod.WEEK, sampleToday))
    }
}
