package com.vbm.money.tracker.feature.more

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vbm.money.tracker.core.data.SyncStatusInfo
import com.vbm.money.tracker.core.designsystem.component.CategoryIcon
import com.vbm.money.tracker.core.designsystem.component.SectionCard
import com.vbm.money.tracker.core.designsystem.component.TextInputDialog
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.model.SignedInUser
import kotlinx.coroutines.launch

data class AccountUi(
    val user: SignedInUser? = null,
    val sync: SyncStatusInfo? = null,
    val serverAddress: String? = null,
)

class AccountActions(
    val onSignIn: () -> Unit = {},
    val onCreateAccount: () -> Unit = {},
    val onSyncNow: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onServerAddress: suspend (String) -> Boolean = { true },
)

/** The top of More: sign-in for guests; for a signed-in person, who they are and how sync is going. */
@Composable
internal fun AccountSection(account: AccountUi, actions: AccountActions, now: Long = System.currentTimeMillis()) {
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var serverOpen by rememberSaveable { mutableStateOf(false) }
    val user = account.user
    SectionCard(title = null, modifier = Modifier.padding(horizontal = Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            CategoryIcon(null, null, size = 44.dp, glyph = if (user == null) ScribbleIcons.Shield else ScribbleIcons.Check)
            Column(Modifier.weight(1f)) {
                Text(
                    user?.fullName ?: user?.email ?: stringResource(R.string.feature_more_guest_title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (user != null) user.email else stringResource(R.string.feature_more_guest_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (user == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button(onClick = actions.onSignIn, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.feature_more_sign_in)) }
                OutlinedButton(onClick = actions.onCreateAccount, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_more_create_account))
                }
            }
        } else {
            account.sync?.let { SyncLine(it, now) }
            if (!user.emailVerified) {
                Text(
                    stringResource(R.string.feature_more_verify_email),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                OutlinedButton(onClick = actions.onSyncNow, enabled = account.sync?.running != true, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_more_sync_now))
                }
                TextButton(onClick = { confirmSignOut = true }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_more_sign_out))
                }
            }
        }
        TextButton(onClick = { serverOpen = true }) {
            Text(
                account.serverAddress?.let { stringResource(R.string.feature_more_server_is, it) }
                    ?: stringResource(R.string.feature_more_server_missing),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }

    if (confirmSignOut) {
        val pending = account.sync?.pending ?: 0
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.feature_more_sign_out_title)) },
            text = {
                Text(
                    if (pending > 0) {
                        pluralStringResource(R.plurals.feature_more_sign_out_pending, pending, pending)
                    } else {
                        stringResource(R.string.feature_more_sign_out_message)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    actions.onSignOut()
                }) { Text(stringResource(R.string.feature_more_sign_out), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
    if (serverOpen) {
        val scope = rememberCoroutineScope()
        var invalid by rememberSaveable { mutableStateOf(false) }
        TextInputDialog(
            title = stringResource(R.string.feature_more_server_title),
            message = stringResource(R.string.feature_more_server_message),
            label = stringResource(R.string.feature_more_server_label),
            initial = account.serverAddress.orEmpty(),
            confirm = stringResource(R.string.feature_more_save),
            keyboardType = KeyboardType.Uri,
            error = if (invalid) stringResource(R.string.feature_more_server_invalid) else null,
            onDismiss = { serverOpen = false },
            onConfirm = { text -> scope.launch { if (actions.onServerAddress(text)) serverOpen = false else invalid = true } },
        )
    }
}

@Composable
private fun SyncLine(sync: SyncStatusInfo, now: Long) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        if (sync.running) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
        val last = sync.lastSyncedAt
        val text = when {
            sync.running -> stringResource(R.string.feature_more_syncing)
            sync.lastError != null -> stringResource(R.string.feature_more_sync_failed)
            sync.pending > 0 -> pluralStringResource(R.plurals.feature_more_sync_pending, sync.pending, sync.pending)
            last != null -> stringResource(
                R.string.feature_more_synced_at,
                DateUtils.getRelativeTimeSpanString(last, now, DateUtils.MINUTE_IN_MILLIS).toString(),
            )
            else -> stringResource(R.string.feature_more_not_synced)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
    if (sync.problems > 0) {
        Text(
            pluralStringResource(R.plurals.feature_more_sync_problems, sync.problems, sync.problems),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}
