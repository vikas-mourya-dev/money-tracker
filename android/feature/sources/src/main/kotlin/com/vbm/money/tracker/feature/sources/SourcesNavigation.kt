package com.vbm.money.tracker.feature.sources

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

/** [addNew] opens the "add source" form straight away (from the add sheet's "New source" chip). */
@Serializable
data class SourcesRoute(val addNew: Boolean = false)

fun NavGraphBuilder.sourcesScreen(onBack: () -> Unit) {
    composable<SourcesRoute> { entry -> SourcesScreen(onBack = onBack, addNew = entry.toRoute<SourcesRoute>().addNew) }
}
