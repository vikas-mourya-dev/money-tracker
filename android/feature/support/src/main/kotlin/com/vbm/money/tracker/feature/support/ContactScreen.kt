package com.vbm.money.tracker.feature.support

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.toggleable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.data.SupportRepository
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.TicketKind

@Composable
fun ContactScreen(onBack: () -> Unit, viewModel: ContactViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ContactContent(state, onBack, viewModel::edit, viewModel::send)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContactContent(
    state: ContactUiState,
    onBack: () -> Unit,
    onEdit: ((ContactForm) -> ContactForm) -> Unit,
    onSend: () -> Unit,
) {
    val form = state.form
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(form.kind.title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { ScribbleIcon(ScribbleIcons.Back, stringResource(R.string.feature_support_back)) }
                },
            )
        },
    ) { padding ->
        val sent = state.sentId
        if (sent != null) {
            Sent(state.email, sent, onBack, Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TicketKind.entries.forEach { kind ->
                    FilterChip(
                        selected = form.kind == kind,
                        onClick = { onEdit { it.copy(kind = kind) } },
                        label = { Text(stringResource(kind.short)) },
                    )
                }
            }
            OutlinedTextField(
                value = form.subject,
                onValueChange = { text -> onEdit { it.copy(subject = text.take(SupportRepository.MAX_SUBJECT)) } },
                label = { Text(stringResource(R.string.feature_support_subject)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.message,
                onValueChange = { text -> onEdit { it.copy(message = text.take(SupportRepository.MAX_MESSAGE)) } },
                label = { Text(stringResource(R.string.feature_support_message)) },
                placeholder = {
                    Text(stringResource(if (form.kind == TicketKind.BUG) R.string.feature_support_message_hint_bug else R.string.feature_support_message_hint))
                },
                supportingText = {
                    Text(
                        stringResource(R.string.feature_support_count, form.message.length, SupportRepository.MAX_MESSAGE),
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                minLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
            )
            var showDiagnostics by rememberSaveable { mutableStateOf(false) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(form.includeDiagnostics, role = Role.Checkbox) { on -> onEdit { it.copy(includeDiagnostics = on) } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = form.includeDiagnostics, onCheckedChange = null)
                Column(Modifier.padding(start = Spacing.sm).weight(1f)) {
                    Text(stringResource(R.string.feature_support_diagnostics), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.feature_support_diagnostics_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (form.includeDiagnostics) {
                TextButton(onClick = { showDiagnostics = !showDiagnostics }) { Text(stringResource(R.string.feature_support_diagnostics_show)) }
                AnimatedVisibility(showDiagnostics) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = MaterialTheme.shapes.medium) {
                        Text(
                            state.diagnostics.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(Spacing.md).fillMaxWidth(),
                        )
                    }
                }
            }
            state.problem?.let { problem ->
                Text(
                    when (problem) {
                        ContactProblem.Offline -> stringResource(R.string.feature_support_offline)
                        is ContactProblem.Server -> problem.message
                    },
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Button(onClick = onSend, enabled = state.canSend, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                if (state.sending) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(R.string.feature_support_send))
                }
            }
        }
    }
}

@Composable
private fun Sent(email: String?, reference: String, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(96.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            ScribbleIcon(ScribbleIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, size = 40.dp)
        }
        Text(stringResource(R.string.feature_support_sent_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.feature_support_sent_body, email.orEmpty(), reference.take(8)),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.feature_support_done)) }
    }
}

private val TicketKind.title: Int
    get() = when (this) {
        TicketKind.QUESTION -> R.string.feature_support_contact_ask
        TicketKind.BUG -> R.string.feature_support_contact_bug
        TicketKind.FEATURE -> R.string.feature_support_contact_feature
    }

private val TicketKind.short: Int
    get() = when (this) {
        TicketKind.QUESTION -> R.string.feature_support_kind_question
        TicketKind.BUG -> R.string.feature_support_kind_bug
        TicketKind.FEATURE -> R.string.feature_support_kind_idea
    }
