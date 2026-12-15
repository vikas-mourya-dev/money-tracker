package com.vbm.money.tracker.feature.more

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object MoreRoute

fun NavGraphBuilder.moreScreen(onOpenSources: () -> Unit, onOpenCategories: () -> Unit) {
    composable<MoreRoute> { MoreScreen(onOpenSources = onOpenSources, onOpenCategories = onOpenCategories) }
}
