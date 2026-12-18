package com.vbm.money.tracker.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data object HomeRoute

/**
 * [onAdd] opens the add sheet, optionally with a category already picked.
 * [onEdit] opens it for an existing transaction.
 */
fun NavGraphBuilder.homeScreen(
    onAdd: (categoryId: UUID?) -> Unit,
    onEdit: (UUID) -> Unit,
    onSignIn: () -> Unit,
    onOpenDebt: (UUID) -> Unit = {},
) {
    composable<HomeRoute> { HomeScreen(onAdd = onAdd, onEdit = onEdit, onSignIn = onSignIn, onOpenDebt = onOpenDebt) }
}
