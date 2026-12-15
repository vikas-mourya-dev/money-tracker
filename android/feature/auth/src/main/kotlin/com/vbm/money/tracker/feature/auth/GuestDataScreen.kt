package com.vbm.money.tracker.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.designsystem.component.InfoBanner
import com.vbm.money.tracker.core.designsystem.icon.DrawInScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Spacing

@Composable
fun GuestDataScreen(onDone: () -> Unit, viewModel: GuestDataViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.step, state.report) {
        // Moving shows a short summary first; starting fresh goes straight on.
        if (state.step == GuestDataStep.DONE && state.report == null) onDone()
    }
    GuestDataContent(state, onMove = viewModel::move, onStartFresh = viewModel::startFresh, onDone = onDone)
}

@Composable
internal fun GuestDataContent(
    state: GuestDataUiState,
    onMove: () -> Unit,
    onStartFresh: () -> Unit,
    onDone: () -> Unit,
) {
    var confirmFresh by rememberSaveable { mutableStateOf(false) }
    val busy = state.step == GuestDataStep.MOVING || state.step == GuestDataStep.CLEARING
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.padding(top = Spacing.xl)) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(120.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    DrawInScribbleIcon(
                        if (state.step == GuestDataStep.DONE) ScribbleIcons.Check else ScribbleIcons.Repeat,
                        contentDescription = null,
                        trigger = true,
                        size = 56.dp,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
        val report = state.report
        if (state.step == GuestDataStep.DONE && report != null) {
            Text(
                stringResource(R.string.feature_auth_moved_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                pluralStringResource(R.plurals.feature_auth_moved_count, report.moved + report.alreadyThere, report.moved + report.alreadyThere),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (report.renamed.isNotEmpty()) {
                InfoBanner(stringResource(R.string.feature_auth_renamed, report.renamed.joinToString(", ")))
            }
            if (report.refused > 0) {
                InfoBanner(pluralStringResource(R.plurals.feature_auth_refused, report.refused, report.refused))
            }
            Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text(stringResource(R.string.feature_auth_continue))
            }
            return@Column
        }

        Text(
            stringResource(R.string.feature_auth_guest_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        state.summary?.let { s ->
            Text(
                stringResource(
                    R.string.feature_auth_guest_message,
                    pluralStringResource(R.plurals.feature_auth_transactions, s.transactions, s.transactions),
                    pluralStringResource(R.plurals.feature_auth_sources, s.sources, s.sources),
                    pluralStringResource(R.plurals.feature_auth_categories, s.customCategories, s.customCategories),
                    state.email ?: "",
                ),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        state.problem?.let {
            Text(
                it.text(),
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Button(onClick = onMove, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            if (state.step == GuestDataStep.MOVING) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Text(stringResource(R.string.feature_auth_moving), modifier = Modifier.padding(start = Spacing.sm))
            } else {
                Text(stringResource(R.string.feature_auth_move))
            }
        }
        Text(
            stringResource(R.string.feature_auth_move_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        OutlinedButton(onClick = { confirmFresh = true }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(stringResource(R.string.feature_auth_start_fresh))
        }
    }

    if (confirmFresh) {
        AlertDialog(
            onDismissRequest = { confirmFresh = false },
            title = { Text(stringResource(R.string.feature_auth_fresh_title)) },
            text = { Text(stringResource(R.string.feature_auth_fresh_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmFresh = false
                    onStartFresh()
                }) { Text(stringResource(R.string.feature_auth_fresh_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmFresh = false }) { Text(stringResource(android.R.string.cancel)) } },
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
