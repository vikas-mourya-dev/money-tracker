package com.vbm.money.tracker.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.vbm.money.tracker.core.data.SessionRepository
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.network.ApiError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Forgot password: first the email, then the emailed code with the new password twice. */
data class ForgotState(
    val codeSent: Boolean = false,
    val email: String = "",
    val code: String = "",
    val password: String = "",
    val confirm: String = "",
    val busy: Boolean = false,
    val problem: AuthProblem? = null,
    /** Seconds until "Send a new code" works again. */
    val resendIn: Int = 0,
    /** Set once the password is changed; the sign-in form takes it from here. */
    val doneEmail: String? = null,
) {
    val emailLooksRight: Boolean get() = EMAIL.matches(email.trim())
    val codeLooksRight: Boolean get() = CODE.matches(code)
    val passwordTooShort: Boolean get() = password.isNotEmpty() && password.length < AuthUiState.MIN_PASSWORD
    val mismatch: Boolean get() = confirm.isNotEmpty() && confirm != password
    val canSend: Boolean get() = !busy && emailLooksRight
    val canReset: Boolean
        get() = !busy && codeLooksRight && password.length >= AuthUiState.MIN_PASSWORD && password == confirm

    private companion object {
        val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
        val CODE = Regex("^\\d{6}$")
    }
}

@HiltViewModel
class ForgotPasswordViewModel @Inject constructor(private val sessions: SessionRepository) : ViewModel() {
    private val _state = MutableStateFlow(ForgotState())
    val state: StateFlow<ForgotState> = _state.asStateFlow()
    private var started = false

    fun start(email: String) {
        if (started) return
        started = true
        _state.update { it.copy(email = email.trim()) }
    }

    fun setEmail(v: String) = _state.update { it.copy(email = v, problem = null) }
    fun setCode(v: String) = _state.update { it.copy(code = v.filter(Char::isDigit).take(6), problem = null) }
    fun setPassword(v: String) = _state.update { it.copy(password = v.take(72), problem = null) }
    fun setConfirm(v: String) = _state.update { it.copy(confirm = v.take(72), problem = null) }
    fun changeEmail() = _state.update { it.copy(codeSent = false, code = "", problem = null) }

    fun sendCode() {
        if (!_state.value.canSend) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, problem = null) }
            try {
                sessions.forgotPassword(_state.value.email)
                _state.update { it.copy(busy = false, codeSent = true) }
                countDown()
            } catch (e: ApiError) {
                _state.update { it.copy(busy = false, problem = e.toProblem()) }
            }
        }
    }

    fun reset() {
        val s = _state.value
        if (!s.canReset) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, problem = null) }
            try {
                sessions.resetPassword(s.email, s.code, s.password)
                _state.update { it.copy(busy = false, doneEmail = s.email.trim()) }
            } catch (e: ApiError) {
                _state.update { it.copy(busy = false, problem = e.toProblem()) }
            }
        }
    }

    private suspend fun countDown() {
        for (left in RESEND_SECONDS downTo 0) {
            _state.update { it.copy(resendIn = left) }
            if (left > 0) delay(1_000)
        }
    }

    private companion object {
        /** The server sends at most one code a minute. */
        const val RESEND_SECONDS = 60
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ForgotPasswordSheet(
    initialEmail: String,
    onDismiss: () -> Unit,
    onDone: (email: String) -> Unit,
    viewModel: ForgotPasswordViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { viewModel.start(initialEmail) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.doneEmail) { state.doneEmail?.let(onDone) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        ForgotPasswordForm(
            state = state,
            onEmail = viewModel::setEmail,
            onSend = viewModel::sendCode,
            onCode = viewModel::setCode,
            onPassword = viewModel::setPassword,
            onConfirm = viewModel::setConfirm,
            onReset = viewModel::reset,
            onChangeEmail = viewModel::changeEmail,
        )
    }
}

@Composable
internal fun ForgotPasswordForm(
    state: ForgotState,
    onEmail: (String) -> Unit,
    onSend: () -> Unit,
    onCode: (String) -> Unit,
    onPassword: (String) -> Unit,
    onConfirm: (String) -> Unit,
    onReset: () -> Unit,
    onChangeEmail: () -> Unit,
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val hidden = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(stringResource(R.string.feature_auth_forgot_title), style = MaterialTheme.typography.titleLarge)
        if (!state.codeSent) {
            Text(stringResource(R.string.feature_auth_forgot_message), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = state.email,
                onValueChange = onEmail,
                label = { Text(stringResource(R.string.feature_auth_email)) },
                singleLine = true,
                isError = state.email.isNotBlank() && !state.emailLooksRight,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Send),
                modifier = Modifier.fillMaxWidth(),
            )
            Problem(state.problem)
            Button(onClick = onSend, enabled = state.canSend, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.feature_auth_forgot_send))
            }
        } else {
            Text(stringResource(R.string.feature_auth_code_sent, state.email.trim()), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = state.code,
                onValueChange = onCode,
                label = { Text(stringResource(R.string.feature_auth_code)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.password,
                onValueChange = onPassword,
                label = { Text(stringResource(R.string.feature_auth_new_password)) },
                singleLine = true,
                isError = state.passwordTooShort,
                supportingText = { Text(stringResource(R.string.feature_auth_password_rule, AuthUiState.MIN_PASSWORD)) },
                visualTransformation = hidden,
                trailingIcon = {
                    TextButton(onClick = { showPassword = !showPassword }) {
                        Text(stringResource(if (showPassword) R.string.feature_auth_hide else R.string.feature_auth_show))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.confirm,
                onValueChange = onConfirm,
                label = { Text(stringResource(R.string.feature_auth_confirm_password)) },
                singleLine = true,
                isError = state.mismatch,
                supportingText = if (state.mismatch) {
                    { Text(stringResource(R.string.feature_auth_passwords_differ)) }
                } else {
                    null
                },
                visualTransformation = hidden,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            Problem(state.problem)
            Button(onClick = onReset, enabled = state.canReset, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.feature_auth_reset))
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = onSend, enabled = state.resendIn == 0 && !state.busy) {
                    Text(
                        if (state.resendIn > 0) stringResource(R.string.feature_auth_resend_in, state.resendIn)
                        else stringResource(R.string.feature_auth_resend),
                    )
                }
                TextButton(onClick = onChangeEmail) { Text(stringResource(R.string.feature_auth_other_email)) }
            }
        }
    }
}

@Composable
private fun Problem(problem: AuthProblem?) {
    if (problem == null) return
    Text(
        when (problem) {
            is AuthProblem.Server -> problem.message.ifBlank { stringResource(R.string.feature_auth_failed) }
            AuthProblem.Offline -> stringResource(R.string.feature_auth_offline)
            AuthProblem.NoServer -> stringResource(R.string.feature_auth_no_server)
            AuthProblem.GoogleFailed -> stringResource(R.string.feature_auth_google_failed)
        },
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
}
