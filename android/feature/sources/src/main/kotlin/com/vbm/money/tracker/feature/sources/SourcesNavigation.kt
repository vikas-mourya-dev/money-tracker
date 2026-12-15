package com.vbm.money.tracker.feature.sources

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object SourcesRoute

fun NavGraphBuilder.sourcesScreen(onBack: () -> Unit) {
    composable<SourcesRoute> { SourcesScreen(onBack = onBack) }
}
