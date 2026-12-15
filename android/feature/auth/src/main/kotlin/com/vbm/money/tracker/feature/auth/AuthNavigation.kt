package com.vbm.money.tracker.feature.auth

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.vbm.money.tracker.core.data.SignInOutcome
import kotlinx.serialization.Serializable

@Serializable
data class AuthRoute(val signUp: Boolean = false)

/** "What should happen to the data on this phone?" after signing in with guest data. */
@Serializable
data object GuestDataRoute

fun NavGraphBuilder.authScreens(
    googleWebClientId: String,
    onBack: () -> Unit,
    onSignedIn: (SignInOutcome) -> Unit,
    onGuestDataDone: () -> Unit,
) {
    composable<AuthRoute> { entry ->
        AuthScreen(
            startWithSignUp = entry.toRoute<AuthRoute>().signUp,
            onBack = onBack,
            onSignedIn = onSignedIn,
            googleWebClientId = googleWebClientId,
        )
    }
    composable<GuestDataRoute> { GuestDataScreen(onDone = onGuestDataDone) }
}
