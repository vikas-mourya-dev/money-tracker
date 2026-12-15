package com.vbm.money.tracker.feature.support

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vbm.money.tracker.core.model.TicketKind
import kotlinx.serialization.Serializable

@Serializable
data object SupportRoute

@Serializable
data class ContactRoute(val kind: TicketKind = TicketKind.QUESTION)

fun NavGraphBuilder.supportScreens(onBack: () -> Unit, onContact: (TicketKind) -> Unit, onSignIn: () -> Unit) {
    composable<SupportRoute> { SupportScreen(onBack = onBack, onContact = onContact, onSignIn = onSignIn) }
    composable<ContactRoute> { ContactScreen(onBack = onBack) }
}
