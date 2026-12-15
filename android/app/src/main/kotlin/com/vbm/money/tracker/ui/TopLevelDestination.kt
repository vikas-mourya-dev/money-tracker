package com.vbm.money.tracker.ui

import androidx.annotation.StringRes
import com.vbm.money.tracker.R
import com.vbm.money.tracker.core.designsystem.icon.ScribbleGlyph
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.feature.dashboard.DashboardRoute
import com.vbm.money.tracker.feature.home.HomeRoute
import com.vbm.money.tracker.feature.more.MoreRoute
import com.vbm.money.tracker.feature.reports.ReportsRoute

/** The four tabs of the bottom bar. The raised Add button sits between Dashboard and Reports. */
enum class TopLevelDestination(
    val route: Any,
    val glyph: ScribbleGlyph,
    @StringRes val label: Int,
) {
    HOME(HomeRoute, ScribbleIcons.Home, R.string.nav_home),
    DASHBOARD(DashboardRoute, ScribbleIcons.Dashboard, R.string.nav_dashboard),
    REPORTS(ReportsRoute, ScribbleIcons.Reports, R.string.nav_reports),
    MORE(MoreRoute, ScribbleIcons.More, R.string.nav_more),
}
