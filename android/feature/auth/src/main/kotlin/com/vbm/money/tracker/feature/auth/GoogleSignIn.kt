package com.vbm.money.tracker.feature.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/** What the Google sheet gave back. */
sealed interface GoogleResult {
    data class Token(val idToken: String) : GoogleResult
    data object Cancelled : GoogleResult
    data object Failed : GoogleResult
}

/**
 * Shows the "Sign in with Google" sheet and returns the Google ID token, which the backend checks
 * against [webClientId] (the OAuth client of type "Web application").
 */
suspend fun requestGoogleIdToken(context: Context, webClientId: String): GoogleResult = try {
    val option = GetSignInWithGoogleOption.Builder(serverClientId = webClientId).build()
    val response = CredentialManager.create(context)
        .getCredential(context, GetCredentialRequest.Builder().addCredentialOption(option).build())
    val credential = response.credential
    if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        GoogleResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
    } else {
        GoogleResult.Failed
    }
} catch (e: GetCredentialCancellationException) {
    GoogleResult.Cancelled
} catch (e: Exception) {
    GoogleResult.Failed
}
