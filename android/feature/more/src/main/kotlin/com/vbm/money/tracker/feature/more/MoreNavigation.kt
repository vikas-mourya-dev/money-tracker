package com.vbm.money.tracker.feature.more

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object MoreRoute

fun NavGraphBuilder.moreScreen(
    onOpenSources: () -> Unit,
    onOpenCategories: () -> Unit,
    onSignIn: (signUp: Boolean) -> Unit,
    onSignedOut: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenRecurring: () -> Unit,
    onOpenDebts: () -> Unit = {},
) {
    composable<MoreRoute> {
        MoreScreen(
            onOpenSources = onOpenSources,
            onOpenCategories = onOpenCategories,
            onSignIn = onSignIn,
            onSignedOut = onSignedOut,
            onOpenSettings = onOpenSettings,
            onOpenSupport = onOpenSupport,
            onOpenBudgets = onOpenBudgets,
            onOpenRecurring = onOpenRecurring,
            onOpenDebts = onOpenDebts,
        )
    }
}
