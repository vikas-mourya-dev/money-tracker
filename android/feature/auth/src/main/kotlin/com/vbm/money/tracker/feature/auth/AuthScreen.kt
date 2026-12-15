package com.vbm.money.tracker.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.data.SignInOutcome
import com.vbm.money.tracker.core.designsystem.component.InfoBanner
import com.vbm.money.tracker.core.designsystem.component.TextInputDialog
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(
    startWithSignUp: Boolean,
    onBack: () -> Unit,
    onSignedIn: (SignInOutcome) -> Unit,
    googleWebClientId: String,
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(startWithSignUp) { if (startWithSignUp) viewModel.setMode(AuthMode.SIGN_UP) }
    LaunchedEffect(viewModel) { viewModel.signedIn.collect(onSignedIn) }
    AuthContent(
        state = state,
        onBack = onBack,
        onMode = viewModel::setMode,
        onFullName = viewModel::setFullName,
        onEmail = viewModel::setEmail,
        onPassword = viewModel::setPassword,
        onSubmit = viewModel::submit,
        onGoogle = {
            scope.launch {
                when (val result = requestGoogleIdToken(context, googleWebClientId)) {
                    is GoogleResult.Token -> viewModel.signInWithGoogle(result.idToken)
                    GoogleResult.Cancelled -> Unit
                    GoogleResult.Failed -> viewModel.googleFailed()
                }
            }
        },
        onForgot = viewModel::forgotPassword,
        onServerAddress = viewModel::setServerAddress,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AuthContent(
    state: AuthUiState,
    onBack: () -> Unit,
    onMode: (AuthMode) -> Unit,
    onFullName: (String) -> Unit,
    onEmail: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    onGoogle: () -> Unit,
    onForgot: (String) -> Unit,
    onServerAddress: suspend (String) -> Boolean,
) {
    val form = state.form
    val signUp = form.mode == AuthMode.SIGN_UP
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var forgotOpen by rememberSaveable { mutableStateOf(false) }
    var serverOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        ScribbleIcon(ScribbleIcons.Back, contentDescription = stringResource(R.string.feature_auth_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                stringResource(if (signUp) R.string.feature_auth_sign_up_title else R.string.feature_auth_sign_in_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.feature_auth_why),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (state.googleAvailable) {
                OutlinedButton(onClick = onGoogle, enabled = !form.busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    GoogleMark()
                    Text(stringResource(R.string.feature_auth_google), modifier = Modifier.padding(start = Spacing.sm))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f))
                    Text(
                        stringResource(R.string.feature_auth_or),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Spacing.sm),
                    )
                    HorizontalDivider(Modifier.weight(1f))
                }
            }

            AnimatedVisibility(signUp) {
                OutlinedTextField(
                    value = form.fullName,
                    onValueChange = onFullName,
                    label = { Text(stringResource(R.string.feature_auth_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.PersonFullName },
                )
            }
            OutlinedTextField(
                value = form.email,
                onValueChange = onEmail,
                label = { Text(stringResource(R.string.feature_auth_email)) },
                singleLine = true,
                isError = state.emailError,
                supportingText = if (state.emailError) {
                    { Text(stringResource(R.string.feature_auth_email_invalid)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().semantics { contentType = ContentType.EmailAddress + ContentType.Username },
            )
            val passwordState = rememberTextFieldState(form.password)
            LaunchedEffect(passwordState) { snapshotFlow { passwordState.text.toString() }.collect(onPassword) }
            OutlinedSecureTextField(
                state = passwordState,
                label = { Text(stringResource(R.string.feature_auth_password)) },
                isError = state.passwordTooShort,
                supportingText = if (signUp) {
                    { Text(stringResource(R.string.feature_auth_password_rule, AuthUiState.MIN_PASSWORD)) }
                } else {
                    null
                },
                textObfuscationMode = if (showPassword) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                trailingIcon = {
                    TextButton(onClick = { showPassword = !showPassword }) {
                        Text(stringResource(if (showPassword) R.string.feature_auth_hide else R.string.feature_auth_show))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                onKeyboardAction = { onSubmit() },
                modifier = Modifier.fillMaxWidth().semantics {
                    contentType = if (signUp) ContentType.NewPassword else ContentType.Password
                },
            )

            form.problem?.let { problem ->
                Text(
                    problem.text(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            form.notice?.let { InfoBanner(it, glyph = ScribbleIcons.Check) }

            Button(onClick = onSubmit, enabled = state.canSubmit, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (form.busy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(stringResource(if (signUp) R.string.feature_auth_create else R.string.feature_auth_sign_in))
                }
            }
            if (!signUp) {
                TextButton(onClick = { forgotOpen = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(stringResource(R.string.feature_auth_forgot))
                }
            }
            TextButton(
                onClick = { onMode(if (signUp) AuthMode.SIGN_IN else AuthMode.SIGN_UP) },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(stringResource(if (signUp) R.string.feature_auth_have_account else R.string.feature_auth_new_here))
            }
            Spacer(Modifier.height(Spacing.md))
            TextButton(onClick = { serverOpen = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(
                    state.serverAddress?.let { stringResource(R.string.feature_auth_server_is, it) }
                        ?: stringResource(R.string.feature_auth_server_missing),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    if (forgotOpen) {
        TextInputDialog(
            title = stringResource(R.string.feature_auth_forgot_title),
            message = stringResource(R.string.feature_auth_forgot_message),
            label = stringResource(R.string.feature_auth_email),
            initial = form.email,
            confirm = stringResource(R.string.feature_auth_forgot_send),
            keyboardType = KeyboardType.Email,
            onDismiss = { forgotOpen = false },
            onConfirm = {
                forgotOpen = false
                onForgot(it)
            },
        )
    }
    if (serverOpen) {
        var invalid by rememberSaveable { mutableStateOf(false) }
        TextInputDialog(
            title = stringResource(R.string.feature_auth_server_title),
            message = stringResource(R.string.feature_auth_server_message),
            label = stringResource(R.string.feature_auth_server_label),
            initial = state.serverAddress.orEmpty(),
            confirm = stringResource(R.string.feature_auth_save),
            keyboardType = KeyboardType.Uri,
            error = if (invalid) stringResource(R.string.feature_auth_server_invalid) else null,
            onDismiss = { serverOpen = false },
            onConfirm = { text ->
                scope.launch {
                    if (onServerAddress(text)) serverOpen = false else invalid = true
                }
            },
        )
    }
}

@Composable
private fun AuthProblem.text(): String = when (this) {
    is AuthProblem.Server -> message.ifBlank { stringResource(R.string.feature_auth_failed) }
    AuthProblem.Offline -> stringResource(R.string.feature_auth_offline)
    AuthProblem.NoServer -> stringResource(R.string.feature_auth_no_server)
    AuthProblem.GoogleFailed -> stringResource(R.string.feature_auth_google_failed)
}

/** A plain "G" in Google's blue; the official logo needs their artwork, which can come with branding. */
@Composable
private fun GoogleMark() {
    Text("G", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

