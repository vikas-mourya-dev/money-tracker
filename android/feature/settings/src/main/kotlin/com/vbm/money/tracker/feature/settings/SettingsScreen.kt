package com.vbm.money.tracker.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vbm.money.tracker.core.data.AccountSettingsRepository
import com.vbm.money.tracker.core.designsystem.component.TextInputDialog
import com.vbm.money.tracker.core.designsystem.component.formatMoney
import com.vbm.money.tracker.core.designsystem.icon.ScribbleGlyph
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcon
import com.vbm.money.tracker.core.designsystem.icon.ScribbleIcons
import com.vbm.money.tracker.core.designsystem.theme.Spacing
import com.vbm.money.tracker.core.designsystem.util.shareTextFile
import com.vbm.money.tracker.core.model.AlertSettings
import com.vbm.money.tracker.core.model.AppLockSettings
import com.vbm.money.tracker.core.model.Currencies
import com.vbm.money.tracker.core.model.SyncFrequency
import com.vbm.money.tracker.core.model.EngagementSettings
import com.vbm.money.tracker.core.model.SummaryEmails
import java.math.BigDecimal

/** What the phone itself allows, read by the screen and passed to [SettingsContent]. */
data class DeviceAbilities(
    /** A fingerprint, face or screen lock is set up, so the app lock can work. */
    val canLock: Boolean = true,
    /** Android lets the app post notifications. */
    val notificationsAllowed: Boolean = true,
)

data class SettingsActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRename: (String) -> Unit = {},
    val onChangePassword: (current: String?, new: String) -> Unit = { _, _ -> },
    val onAlerts: ((AlertSettings) -> AlertSettings) -> Unit = {},
    val onAppLock: (Boolean) -> Unit = {},
    val onAppLockAfter: (Int) -> Unit = {},
    val onPhoneNotifications: (Boolean) -> Unit = {},
    val onAllowNotifications: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onDeleteAccount: (password: String?, confirm: String?) -> Unit = { _, _ -> },
    val onClearDeleteError: () -> Unit = {},
    val onErase: () -> Unit = {},
    val onCurrency: (String) -> Unit = {},
    val onSyncFrequency: (SyncFrequency) -> Unit = {},
    val onQuickAdd: (Boolean) -> Unit = {},
    val onDailyReminder: (Boolean) -> Unit = {},
    val onReminderHour: (Int) -> Unit = {},
    val onNoteAlwaysShown: (Boolean) -> Unit = {},
)

@Composable
fun SettingsScreen(onBack: () -> Unit, onStartOver: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var abilities by remember { mutableStateOf(context.deviceAbilities()) }
    LifecycleResumeEffect(Unit) {
        abilities = context.deviceAbilities()
        onPauseOrDispose {}
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        abilities = context.deviceAbilities()
    }
    val shareTitle = stringResource(R.string.feature_settings_export_share)
    LaunchedEffect(viewModel) {
        viewModel.eventFlow.collect { event ->
            when (event) {
                is SettingsEvent.Share -> shareTextFile(context, event.fileName, event.content, event.mimeType, shareTitle)
                SettingsEvent.StartOver -> onStartOver()
            }
        }
    }
    val allow = {
        if (Build.VERSION.SDK_INT >= 33 && !abilities.notificationsAllowed) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }
    SettingsContent(
        state = state,
        abilities = abilities,
        actions = SettingsActions(
            onBack = onBack,
            onRetry = { viewModel.load() },
            onRename = viewModel::rename,
            onChangePassword = viewModel::changePassword,
            onAlerts = viewModel::updateAlerts,
            onAppLock = viewModel::setAppLock,
            onAppLockAfter = viewModel::setAppLockAfter,
            onPhoneNotifications = { on ->
                viewModel.setPhoneNotifications(on)
                if (on && !abilities.notificationsAllowed) allow()
            },
            onAllowNotifications = allow,
            onExport = { viewModel.exportData() },
            onDeleteAccount = viewModel::deleteAccount,
            onClearDeleteError = viewModel::clearDeleteError,
            onErase = { viewModel.eraseThisPhone() },
            onCurrency = viewModel::changeCurrency,
            onSyncFrequency = viewModel::setSyncFrequency,
            onQuickAdd = { on ->
                viewModel.setQuickAdd(on)
                if (on && !abilities.notificationsAllowed) allow()
            },
            onDailyReminder = { on ->
                viewModel.setDailyReminder(on)
                if (on && !abilities.notificationsAllowed) allow()
            },
            onReminderHour = viewModel::setReminderHour,
            onNoteAlwaysShown = viewModel::setNoteAlwaysShown,
        ),
        onNoticeShown = viewModel::noticeShown,
    )
}

private fun Context.deviceAbilities() = DeviceAbilities(
    canLock = BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS,
    notificationsAllowed = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
)

private enum class Dialog { RENAME, PASSWORD, LARGE, DELETE, ERASE, CURRENCY, SYNC }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsContent(
    state: SettingsUiState,
    abilities: DeviceAbilities,
    actions: SettingsActions,
    onNoticeShown: () -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    val notice = state.notice?.let { noticeText(it) }
    LaunchedEffect(notice) {
        if (notice != null) {
            snackbar.showSnackbar(notice)
            onNoticeShown()
        }
    }
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feature_settings_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        ScribbleIcon(ScribbleIcons.Back, stringResource(R.string.feature_settings_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = Spacing.xl),
        ) {
            if (state.busy) item(key = "busy") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (state.signedIn) {
                val profile = state.account.profile
                item { SectionTitle(stringResource(R.string.feature_settings_profile)) }
                when {
                    state.account.loadFailed -> item {
                        Row(ScribbleIcons.Info, stringResource(R.string.feature_settings_load_failed), null, onClick = actions.onRetry)
                    }
                    profile == null -> item { Row(ScribbleIcons.Info, stringResource(R.string.feature_settings_loading), null) }
                    else -> {
                        item {
                            Row(
                                ScribbleIcons.Person,
                                stringResource(R.string.feature_settings_name),
                                profile.fullName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.feature_settings_name_empty),
                                onClick = { dialog = Dialog.RENAME },
                            )
                        }
                        item {
                            Row(
                                ScribbleIcons.Mail,
                                profile.email,
                                stringResource(
                                    if (profile.emailVerified) R.string.feature_settings_email_verified else R.string.feature_settings_email_unverified,
                                ),
                            )
                        }
                        item {
                            Row(
                                ScribbleIcons.Lock,
                                stringResource(if (profile.hasPassword) R.string.feature_settings_password_change_title else R.string.feature_settings_password_set_title),
                                stringResource(if (profile.hasPassword) R.string.feature_settings_password_change else R.string.feature_settings_password_set),
                                onClick = { dialog = Dialog.PASSWORD },
                            )
                        }
                    }
                }
            }

            item { SectionTitle(stringResource(R.string.feature_settings_general)) }
            item {
                val current = Currencies.of(state.currency)
                Row(
                    ScribbleIcons.Cash,
                    stringResource(R.string.feature_settings_currency),
                    stringResource(R.string.feature_settings_currency_value, current.name, current.code, current.symbol.trim()),
                    onClick = { dialog = Dialog.CURRENCY },
                )
            }

            if (state.signedIn) {
                item {
                    Row(
                        ScribbleIcons.Repeat,
                        stringResource(R.string.feature_settings_sync),
                        syncFrequencyLabel(state.syncFrequency),
                        onClick = { dialog = Dialog.SYNC },
                    )
                }
                if (state.syncFrequency.isLongGap) {
                    item { Note(stringResource(R.string.feature_settings_sync_long_gap)) }
                }
            }

            item { SectionTitle(stringResource(R.string.feature_settings_add_form)) }
            item {
                SwitchRow(
                    ScribbleIcons.Note,
                    stringResource(R.string.feature_settings_note_always),
                    stringResource(R.string.feature_settings_note_always_sub),
                    checked = state.noteAlwaysShown,
                    onChange = actions.onNoteAlwaysShown,
                )
            }

            item { SectionTitle(stringResource(R.string.feature_settings_security)) }
            item {
                SwitchRow(
                    ScribbleIcons.Shield,
                    stringResource(R.string.feature_settings_app_lock),
                    stringResource(if (abilities.canLock) R.string.feature_settings_app_lock_sub else R.string.feature_settings_app_lock_unavailable),
                    checked = state.appLock.enabled && abilities.canLock,
                    enabled = abilities.canLock,
                    onChange = actions.onAppLock,
                )
            }
            if (state.appLock.enabled && abilities.canLock) {
                item { LockAfter(state.appLock.afterSeconds, actions.onAppLockAfter) }
            }

            item { SectionTitle(stringResource(R.string.feature_settings_notifications)) }
            item {
                SwitchRow(
                    ScribbleIcons.Bell,
                    stringResource(R.string.feature_settings_phone_notifications),
                    stringResource(R.string.feature_settings_phone_notifications_sub),
                    checked = state.phoneNotifications,
                    onChange = actions.onPhoneNotifications,
                )
            }
            item {
                SwitchRow(
                    ScribbleIcons.Add,
                    stringResource(R.string.feature_settings_quick_add),
                    stringResource(R.string.feature_settings_quick_add_sub),
                    checked = state.engagement.quickAdd,
                    onChange = actions.onQuickAdd,
                )
            }
            item {
                SwitchRow(
                    ScribbleIcons.Calendar,
                    stringResource(R.string.feature_settings_daily_reminder),
                    stringResource(R.string.feature_settings_daily_reminder_sub),
                    checked = state.engagement.dailyReminder,
                    onChange = actions.onDailyReminder,
                )
            }
            if (state.engagement.dailyReminder) {
                item { ReminderTime(state.engagement.reminderHour, actions.onReminderHour) }
            }
            val wantsNotifications = state.phoneNotifications || state.engagement.quickAdd || state.engagement.dailyReminder
            if (wantsNotifications && !abilities.notificationsAllowed) {
                item {
                    Row(ScribbleIcons.Info, stringResource(R.string.feature_settings_phone_notifications_blocked), null, onClick = actions.onAllowNotifications)
                }
            }
            val alerts = state.account.alerts
            if (!state.signedIn) {
                item { Note(stringResource(R.string.feature_settings_guest_alerts)) }
            } else if (alerts != null) {
                item { SectionTitle(stringResource(R.string.feature_settings_email_alerts)) }
                item {
                    SwitchRow(
                        ScribbleIcons.Mail,
                        stringResource(R.string.feature_settings_budget_alerts),
                        stringResource(R.string.feature_settings_budget_alerts_sub),
                        checked = alerts.budgetAlerts,
                        onChange = { on -> actions.onAlerts { it.copy(budgetAlerts = on) } },
                    )
                }
                item {
                    Row(
                        ScribbleIcons.Mail,
                        stringResource(R.string.feature_settings_large),
                        alerts.largeTransactionAbove?.let { stringResource(R.string.feature_settings_large_on, formatMoney(it)) }
                            ?: stringResource(R.string.feature_settings_large_off),
                        onClick = { dialog = Dialog.LARGE },
                    )
                }
                item {
                    SwitchRow(
                        ScribbleIcons.Shield,
                        stringResource(R.string.feature_settings_new_device),
                        stringResource(R.string.feature_settings_new_device_sub),
                        checked = alerts.newDeviceSignIn,
                        onChange = { on -> actions.onAlerts { it.copy(newDeviceSignIn = on) } },
                    )
                }
                item { SummaryChoice(alerts.summaryEmails) { choice -> actions.onAlerts { it.copy(summaryEmails = choice) } } }
            }

            item { SectionTitle(stringResource(R.string.feature_settings_data)) }
            item {
                Row(
                    ScribbleIcons.Download,
                    stringResource(if (state.signedIn) R.string.feature_settings_export_account else R.string.feature_settings_export_guest),
                    stringResource(if (state.signedIn) R.string.feature_settings_export_account_sub else R.string.feature_settings_export_guest_sub),
                    onClick = actions.onExport,
                )
            }
            item {
                val danger = MaterialTheme.colorScheme.error
                Row(
                    ScribbleIcons.Trash,
                    stringResource(if (state.signedIn) R.string.feature_settings_delete else R.string.feature_settings_erase),
                    stringResource(if (state.signedIn) R.string.feature_settings_delete_sub else R.string.feature_settings_erase_sub),
                    onClick = { dialog = if (state.signedIn) Dialog.DELETE else Dialog.ERASE },
                    titleColor = danger,
                )
            }
        }
    }

    when (dialog) {
        Dialog.RENAME -> TextInputDialog(
            title = stringResource(R.string.feature_settings_rename_title),
            label = stringResource(R.string.feature_settings_name),
            confirm = stringResource(R.string.feature_settings_save),
            initial = state.account.profile?.fullName.orEmpty(),
            onDismiss = { dialog = null },
            onConfirm = { name ->
                if (name.isNotBlank()) actions.onRename(name)
                dialog = null
            },
        )
        Dialog.PASSWORD -> PasswordDialog(
            needsCurrent = state.account.profile?.hasPassword != false,
            onDismiss = { dialog = null },
            onConfirm = { current, new ->
                actions.onChangePassword(current, new)
                dialog = null
            },
        )
        Dialog.LARGE -> TextInputDialog(
            title = stringResource(R.string.feature_settings_large_title),
            message = stringResource(R.string.feature_settings_large_message),
            label = stringResource(R.string.feature_settings_large_label),
            confirm = stringResource(R.string.feature_settings_save),
            keyboardType = KeyboardType.Decimal,
            initial = state.account.alerts?.largeTransactionAbove?.let { BigDecimal.valueOf(it).movePointLeft(2).stripTrailingZeros().toPlainString() }.orEmpty(),
            onDismiss = { dialog = null },
            onConfirm = { text ->
                val paise = text.replace(",", "").toBigDecimalOrNull()?.takeIf { it.signum() > 0 }?.movePointRight(2)?.toLong()
                actions.onAlerts { it.copy(largeTransactionAbove = paise) }
                dialog = null
            },
        )
        Dialog.DELETE -> DeleteDialog(
            withPassword = state.account.profile?.hasPassword != false,
            busy = state.busy,
            error = state.deleteError,
            onDismiss = {
                actions.onClearDeleteError()
                dialog = null
            },
            onConfirm = actions.onDeleteAccount,
        )
        Dialog.ERASE -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.feature_settings_erase_title)) },
            text = { Text(stringResource(R.string.feature_settings_erase_message)) },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    actions.onErase()
                }) { Text(stringResource(R.string.feature_settings_erase_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
        Dialog.CURRENCY -> CurrencyDialog(
            current = state.currency,
            signedIn = state.signedIn,
            onDismiss = { dialog = null },
            onPick = { code ->
                dialog = null
                actions.onCurrency(code)
            },
        )
        Dialog.SYNC -> SyncDialog(
            current = state.syncFrequency,
            onDismiss = { dialog = null },
            onPick = { frequency ->
                dialog = null
                actions.onSyncFrequency(frequency)
            },
        )
        null -> Unit
    }
}

@Composable
private fun syncFrequencyLabel(frequency: SyncFrequency): String = when (frequency) {
    SyncFrequency.REAL_TIME -> stringResource(R.string.feature_settings_sync_real_time)
    SyncFrequency.MANUAL -> stringResource(R.string.feature_settings_sync_manual)
    else -> {
        val m = frequency.minutes.toInt()
        when {
            m < 60 -> pluralStringResource(R.plurals.feature_settings_sync_minutes, m, m)
            m < 24 * 60 -> pluralStringResource(R.plurals.feature_settings_sync_hours, m / 60, m / 60)
            frequency == SyncFrequency.MONTH_1 -> stringResource(R.string.feature_settings_sync_month)
            m % (7 * 24 * 60) == 0 -> pluralStringResource(R.plurals.feature_settings_sync_weeks, m / (7 * 24 * 60), m / (7 * 24 * 60))
            else -> pluralStringResource(R.plurals.feature_settings_sync_days, m / (24 * 60), m / (24 * 60))
        }
    }
}

@Composable
private fun SyncDialog(current: SyncFrequency, onDismiss: () -> Unit, onPick: (SyncFrequency) -> Unit) {
    var picked by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_settings_sync_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.feature_settings_sync_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.padding(top = Spacing.sm).heightIn(max = 360.dp)) {
                    items(SyncFrequency.entries, key = { it.name }) { f ->
                        ListItem(
                            modifier = Modifier.selectable(selected = picked == f, role = Role.RadioButton) { picked = f },
                            leadingContent = { RadioButton(selected = picked == f, onClick = null) },
                            content = { Text(syncFrequencyLabel(f)) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
                if (picked.isLongGap) {
                    Text(
                        stringResource(R.string.feature_settings_sync_long_gap),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = Spacing.sm),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(picked) }, enabled = picked != current) {
                Text(stringResource(R.string.feature_settings_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun CurrencyDialog(current: String, signedIn: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var picked by rememberSaveable { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_settings_currency_title)) },
        text = {
            Column {
                Text(
                    stringResource(if (signedIn) R.string.feature_settings_currency_note_account else R.string.feature_settings_currency_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.padding(top = Spacing.sm).heightIn(max = 360.dp)) {
                    items(Currencies.all, key = { it.code }) { c ->
                        ListItem(
                            modifier = Modifier.selectable(selected = picked == c.code, role = Role.RadioButton) { picked = c.code },
                            leadingContent = { RadioButton(selected = picked == c.code, onClick = null) },
                            supportingContent = { Text(c.code) },
                            trailingContent = { Text(c.symbol.trim(), style = MaterialTheme.typography.titleMedium) },
                            content = { Text(c.name) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(picked) }, enabled = picked != current) {
                Text(stringResource(R.string.feature_settings_currency_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun noticeText(notice: SettingsNotice): String = when (notice) {
    SettingsNotice.Saved -> stringResource(R.string.feature_settings_saved)
    is SettingsNotice.CurrencyChanged -> stringResource(R.string.feature_settings_currency_changed, Currencies.of(notice.code).name)
    SettingsNotice.PasswordChanged -> stringResource(R.string.feature_settings_password_changed)
    SettingsNotice.Offline -> stringResource(R.string.feature_settings_offline)
    is SettingsNotice.Server -> notice.message
}

@Composable
private fun SectionTitle(text: String) {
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
        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
    )
}

@Composable
private fun Row(
    glyph: ScribbleGlyph,
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)? = null,
    titleColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
) {
    val supporting: (@Composable () -> Unit)? = subtitle?.let { { Text(it) } }
    val leading = @Composable { ScribbleIcon(glyph, contentDescription = null) }
    val headline = @Composable { Text(title, color = titleColor) }
    if (onClick != null) {
        ListItem(onClick = onClick, supportingContent = supporting, leadingContent = leading, content = headline)
    } else {
        ListItem(supportingContent = supporting, leadingContent = leading, content = headline)
    }
}

@Composable
private fun SwitchRow(
    glyph: ScribbleGlyph,
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    ListItem(
        onClick = { onChange(!checked) },
        enabled = enabled,
        supportingContent = { Text(subtitle) },
        leadingContent = { ScribbleIcon(glyph, contentDescription = null) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    ) { Text(title) }
}

@Composable
private fun LockAfter(seconds: Int, onChange: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(R.string.feature_settings_lock_after), style = MaterialTheme.typography.labelLarge)
        val choices = AppLockSettings.CHOICES
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            choices.forEachIndexed { i, value ->
                SegmentedButton(
                    selected = seconds == value,
                    onClick = { onChange(value) },
                    shape = SegmentedButtonDefaults.itemShape(i, choices.size),
                ) {
                    Text(
                        stringResource(
                            when (value) {
                                0 -> R.string.feature_settings_lock_now
                                60 -> R.string.feature_settings_lock_1min
                                else -> R.string.feature_settings_lock_5min
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReminderTime(hour: Int, onChange: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(R.string.feature_settings_reminder_time), style = MaterialTheme.typography.labelLarge)
        val choices = EngagementSettings.REMINDER_HOURS
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            choices.forEachIndexed { i, value ->
                SegmentedButton(
                    selected = hour == value,
                    onClick = { onChange(value) },
                    shape = SegmentedButtonDefaults.itemShape(i, choices.size),
                ) {
                    Text(stringResource(R.string.feature_settings_reminder_pm, value - 12))
                }
            }
        }
    }
}

@Composable
private fun SummaryChoice(current: SummaryEmails, onChange: (SummaryEmails) -> Unit) {
    Column(Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(stringResource(R.string.feature_settings_summary), style = MaterialTheme.typography.labelLarge)
        val choices = SummaryEmails.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            choices.forEachIndexed { i, value ->
                SegmentedButton(
                    selected = current == value,
                    onClick = { onChange(value) },
                    shape = SegmentedButtonDefaults.itemShape(i, choices.size),
                ) {
                    Text(
                        stringResource(
                            when (value) {
                                SummaryEmails.NONE -> R.string.feature_settings_summary_none
                                SummaryEmails.WEEKLY -> R.string.feature_settings_summary_weekly
                                SummaryEmails.MONTHLY -> R.string.feature_settings_summary_monthly
                            },
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SecretField(label: String, onText: (String) -> Unit) {
    val field = rememberTextFieldState()
    LaunchedEffect(field) { androidx.compose.runtime.snapshotFlow { field.text.toString() }.collect(onText) }
    OutlinedSecureTextField(
        state = field,
        label = { Text(label) },
        textObfuscationMode = TextObfuscationMode.RevealLastTyped,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PasswordDialog(needsCurrent: Boolean, onDismiss: () -> Unit, onConfirm: (String?, String) -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    val ok = new.length in MIN_PASSWORD..MAX_PASSWORD && (!needsCurrent || current.isNotEmpty())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (needsCurrent) R.string.feature_settings_password_change_title else R.string.feature_settings_password_set_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                if (needsCurrent) SecretField(stringResource(R.string.feature_settings_password_current)) { current = it }
                SecretField(stringResource(R.string.feature_settings_password_new)) { new = it }
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = { onConfirm(current.takeIf { needsCurrent }, new) }) {
                Text(stringResource(R.string.feature_settings_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
private fun DeleteDialog(
    withPassword: Boolean,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (String?, String?) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val ok = !busy && if (withPassword) text.isNotEmpty() else text.trim() == AccountSettingsRepository.DELETE_WORD
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_settings_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    stringResource(if (withPassword) R.string.feature_settings_delete_message_password else R.string.feature_settings_delete_message_word),
                )
                if (withPassword) {
                    SecretField(stringResource(R.string.feature_settings_password_current)) { text = it }
                } else {
                    androidx.compose.material3.OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text(stringResource(R.string.feature_settings_delete_word_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ok,
                onClick = {
                    if (withPassword) onConfirm(text, null) else onConfirm(null, AccountSettingsRepository.DELETE_WORD)
                },
            ) { Text(stringResource(R.string.feature_settings_delete_confirm), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

private const val MIN_PASSWORD = 8
private const val MAX_PASSWORD = 72
