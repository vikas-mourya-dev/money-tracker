package com.vbm.money.tracker.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

/** [onStartOver] runs after the account is deleted or the phone erased: back to the first-run screens. */
fun NavGraphBuilder.settingsScreen(onBack: () -> Unit, onStartOver: () -> Unit) {
    composable<SettingsRoute> { SettingsScreen(onBack = onBack, onStartOver = onStartOver) }
}
