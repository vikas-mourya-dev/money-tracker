package com.vbm.money.tracker.feature.dashboard

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

fun NavGraphBuilder.dashboardScreen(
    onAdd: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenRecurring: () -> Unit,
    onOpenDebts: () -> Unit = {},
) {
    composable<DashboardRoute> {
        DashboardScreen(onAdd = onAdd, onOpenReports = onOpenReports, onOpenBudgets = onOpenBudgets, onOpenRecurring = onOpenRecurring, onOpenDebts = onOpenDebts)
    }
}
