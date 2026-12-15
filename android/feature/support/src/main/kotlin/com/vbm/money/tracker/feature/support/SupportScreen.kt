package com.vbm.money.tracker.feature.support

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.designsystem.icon.ScribbleGlyph
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.TicketKind

internal val faq = listOf(
    R.string.feature_support_q1 to R.string.feature_support_a1,
    R.string.feature_support_q2 to R.string.feature_support_a2,
    R.string.feature_support_q3 to R.string.feature_support_a3,
    R.string.feature_support_q4 to R.string.feature_support_a4,
    R.string.feature_support_q5 to R.string.feature_support_a5,
    R.string.feature_support_q6 to R.string.feature_support_a6,
    R.string.feature_support_q7 to R.string.feature_support_a7,
)

@Composable
fun SupportScreen(
    onBack: () -> Unit,
    onContact: (TicketKind) -> Unit,
    onSignIn: () -> Unit,
    viewModel: SupportViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SupportContent(state, onBack, onContact, onSignIn)
}

private enum class Sheet { WHATS_NEW, PRIVACY }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SupportContent(
    state: SupportUiState,
    onBack: () -> Unit,
    onContact: (TicketKind) -> Unit,
    onSignIn: () -> Unit,
    openQuestion: Int? = null,
) {
    var open by rememberSaveable { mutableStateOf(openQuestion) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_support_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { ScribbleIcon(ScribbleIcons.Back, stringResource(R.string.feature_support_back)) }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = Spacing.xl)) {
            item { SectionTitle(stringResource(R.string.feature_support_faq)) }
            faq.forEachIndexed { i, (q, a) ->
                item(key = "faq$i") {
                    FaqItem(stringResource(q), stringResource(a), expanded = open == i, onToggle = { open = if (open == i) null else i })
                }
            }

            item { SectionTitle(stringResource(R.string.feature_support_contact)) }
            if (!state.signedIn) item { Note(stringResource(R.string.feature_support_guest_note)) }
            val contact = { kind: TicketKind -> if (state.signedIn) onContact(kind) else onSignIn() }
            item { Row(ScribbleIcons.Mail, stringResource(R.string.feature_support_ask), stringResource(R.string.feature_support_ask_sub)) { contact(TicketKind.QUESTION) } }
            item { Row(ScribbleIcons.Bug, stringResource(R.string.feature_support_bug), stringResource(R.string.feature_support_bug_sub)) { contact(TicketKind.BUG) } }
            item { Row(ScribbleIcons.Idea, stringResource(R.string.feature_support_feature), stringResource(R.string.feature_support_feature_sub)) { contact(TicketKind.FEATURE) } }

            item { SectionTitle(stringResource(R.string.feature_support_about)) }
            item { Row(ScribbleIcons.Info, stringResource(R.string.feature_support_whats_new), "${stringResource(R.string.feature_support_version)} ${state.appVersion}") { sheet = Sheet.WHATS_NEW } }
            item { Row(ScribbleIcons.Shield, stringResource(R.string.feature_support_privacy), stringResource(R.string.feature_support_privacy_sub)) { sheet = Sheet.PRIVACY } }
        }
    }
    sheet?.let { which ->
        AlertDialog(
            onDismissRequest = { sheet = null },
            title = { Text(stringResource(if (which == Sheet.WHATS_NEW) R.string.feature_support_whats_new else R.string.feature_support_privacy)) },
            text = {
                Text(
                    if (which == Sheet.WHATS_NEW) stringResource(R.string.feature_support_changelog, state.appVersion) else stringResource(R.string.feature_support_privacy_text),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = { TextButton(onClick = { sheet = null }) { Text(stringResource(R.string.feature_support_close)) } },
        )
    }
}

@Composable
private fun FaqItem(question: String, answer: String, expanded: Boolean, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (expanded) 90f else 0f, label = "chevron")
    val described = stringResource(if (expanded) R.string.feature_support_collapse else R.string.feature_support_expand)
    ListItem(
        onClick = onToggle,
        modifier = Modifier.semantics { stateDescription = described },
        supportingContent = {
            AnimatedVisibility(expanded) { Text(answer, modifier = Modifier.padding(top = Spacing.xs)) }
        },
        trailingContent = { ScribbleIcon(ScribbleIcons.ChevronRight, contentDescription = null, modifier = Modifier.rotate(turn)) },
    ) { Text(question, style = MaterialTheme.typography.titleSmall) }
}

@Composable
internal fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = Spacing.md, top = Spacing.lg, bottom = Spacing.xs),
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
    )
}

@Composable
private fun Row(glyph: ScribbleGlyph, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        onClick = onClick,
        supportingContent = { Text(subtitle) },
        leadingContent = { ScribbleIcon(glyph, contentDescription = null) },
    ) { Text(title) }
}
