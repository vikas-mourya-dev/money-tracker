package com.vbm.money.tracker.feature.planning

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object BudgetsRoute

@Serializable
data object RecurringRoute

fun NavGraphBuilder.planningScreens(onBack: () -> Unit, onSignIn: () -> Unit) {
    composable<BudgetsRoute> { BudgetsScreen(onBack = onBack, onSignIn = onSignIn) }
    composable<RecurringRoute> { RecurringScreen(onBack = onBack, onSignIn = onSignIn) }
}
