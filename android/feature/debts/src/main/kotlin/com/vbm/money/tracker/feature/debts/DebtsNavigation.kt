package com.vbm.money.tracker.feature.debts

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Lent and borrowed money. [openId] opens one debt straight away (from a Home row). */
@Serializable
data class DebtsRoute(val openId: String? = null)

fun NavGraphBuilder.debtsScreen(onBack: () -> Unit, onAddSource: () -> Unit) {
    composable<DebtsRoute> { DebtsScreen(onBack = onBack, onAddSource = onAddSource) }
}
