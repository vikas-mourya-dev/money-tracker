package com.vbm.money.tracker.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.vbm.money.tracker.core.model.AppLockSettings
import com.vbm.money.tracker.core.model.EngagementSettings
import com.vbm.money.tracker.core.model.MoneyDefaults
import com.vbm.money.tracker.core.model.SyncFrequency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Default source and destination (backend: user_preferences) and first-run state. */
@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val defaults: Flow<MoneyDefaults> = dataStore.data
        .map { MoneyDefaults(it[DEFAULT_SOURCE]?.toUuidOrNull(), it[DEFAULT_DESTINATION]?.toUuidOrNull()) }
        .distinctUntilChanged()

    val onboardingDone: Flow<Boolean> = dataStore.data.map { it[ONBOARDING_DONE] ?: false }.distinctUntilChanged()

    suspend fun setDefaultSource(id: UUID?) = dataStore.edit { prefs ->
        if (id == null) prefs.remove(DEFAULT_SOURCE) else prefs[DEFAULT_SOURCE] = id.toString()
    }

    suspend fun setDefaultDestination(id: UUID?) = dataStore.edit { prefs ->
        if (id == null) prefs.remove(DEFAULT_DESTINATION) else prefs[DEFAULT_DESTINATION] = id.toString()
    }

    suspend fun setOnboardingDone(done: Boolean = true) = dataStore.edit { it[ONBOARDING_DONE] = done }

    /** The backend address the person typed, or null to use the app's built-in one. */
    val serverAddress: Flow<String?> = dataStore.data.map { it[SERVER_ADDRESS] }.distinctUntilChanged()

    suspend fun setServerAddress(address: String?) = dataStore.edit { prefs ->
        if (address.isNullOrBlank()) prefs.remove(SERVER_ADDRESS) else prefs[SERVER_ADDRESS] = address
    }

    /**
     * True while guest data on the phone waits for the person to choose: move it to the account
     * they just signed in to, or start fresh. Survives the app being closed mid-choice.
     */
    val guestDataChoicePending: Flow<Boolean> = dataStore.data.map { it[GUEST_CHOICE_PENDING] ?: false }.distinctUntilChanged()

    suspend fun setGuestDataChoicePending(pending: Boolean) = dataStore.edit { it[GUEST_CHOICE_PENDING] = pending }

    /** App lock: ask for fingerprint, face or screen lock when the app opens. */
    val appLock: Flow<AppLockSettings> = dataStore.data
        .map { AppLockSettings(it[APP_LOCK] ?: false, it[APP_LOCK_AFTER] ?: AppLockSettings.DEFAULT_AFTER_SECONDS) }
        .distinctUntilChanged()

    suspend fun setAppLock(enabled: Boolean) = dataStore.edit { it[APP_LOCK] = enabled }

    suspend fun setAppLockAfter(seconds: Int) = dataStore.edit { it[APP_LOCK_AFTER] = seconds }

    /** Show the server's alerts (budgets, recurring payments, new sign-ins) as phone notifications. */
    val phoneNotifications: Flow<Boolean> = dataStore.data.map { it[PHONE_NOTIFICATIONS] ?: true }.distinctUntilChanged()

    suspend fun setPhoneNotifications(on: Boolean) = dataStore.edit { it[PHONE_NOTIFICATIONS] = on }

    /** Creation time (ISO-8601) of the newest server alert already shown, so each shows once. */
    val lastAlertSeen: Flow<String?> = dataStore.data.map { it[LAST_ALERT_SEEN] }.distinctUntilChanged()

    suspend fun setLastAlertSeen(createdAt: String?) = dataStore.edit { prefs ->
        if (createdAt == null) prefs.remove(LAST_ALERT_SEEN) else prefs[LAST_ALERT_SEEN] = createdAt
    }

    /** The currency every amount is shown in (ISO code, like INR or USD). */
    val currency: Flow<String> = dataStore.data
        .map { it[CURRENCY] ?: com.vbm.money.tracker.core.model.Currencies.DEFAULT }
        .distinctUntilChanged()

    /** Quick-add notification and daily reminder switches. */
    val engagement: Flow<EngagementSettings> = dataStore.data
        .map {
            EngagementSettings(
                quickAdd = it[QUICK_ADD] ?: true,
                quickAddAsked = it[QUICK_ADD_ASKED] ?: false,
                dailyReminder = it[DAILY_REMINDER] ?: true,
                reminderHour = it[REMINDER_HOUR] ?: EngagementSettings.DEFAULT_REMINDER_HOUR,
            )
        }
        .distinctUntilChanged()

    suspend fun setQuickAdd(on: Boolean) = dataStore.edit {
        it[QUICK_ADD] = on
        it[QUICK_ADD_ASKED] = true
    }

    suspend fun setDailyReminder(on: Boolean) = dataStore.edit { it[DAILY_REMINDER] = on }

    suspend fun setReminderHour(hour: Int) = dataStore.edit { it[REMINDER_HOUR] = hour }

    /** The reminder hour the daily job was last queued for, so a restart doesn't move it. */
    val reminderScheduledHour: Flow<Int?> = dataStore.data.map { it[REMINDER_SCHEDULED_HOUR] }.distinctUntilChanged()

    suspend fun setReminderScheduledHour(hour: Int?) = dataStore.edit { prefs ->
        if (hour == null) prefs.remove(REMINDER_SCHEDULED_HOUR) else prefs[REMINDER_SCHEDULED_HOUR] = hour
    }

    /** Days (ISO dates) the person said they spent nothing, from the daily reminder. */
    val noSpendDays: Flow<Set<String>> = dataStore.data.map { it[NO_SPEND_DAYS].orEmpty() }.distinctUntilChanged()

    suspend fun addNoSpendDay(date: String) = dataStore.edit { prefs ->
        // Keep about a year, which is plenty for a streak.
        prefs[NO_SPEND_DAYS] = (prefs[NO_SPEND_DAYS].orEmpty() + date).sortedDescending().take(400).toSet()
    }

    /** Add form: true shows the note box all the time, false keeps it behind a note button. */
    val noteAlwaysShown: Flow<Boolean> = dataStore.data.map { it[NOTE_ALWAYS_SHOWN] ?: false }.distinctUntilChanged()

    suspend fun setNoteAlwaysShown(on: Boolean) = dataStore.edit { it[NOTE_ALWAYS_SHOWN] = on }

    /** How often this phone syncs; kept per phone. */
    val syncFrequency: Flow<SyncFrequency> = dataStore.data
        .map { SyncFrequency.fromName(it[SYNC_FREQUENCY]) }
        .distinctUntilChanged()

    suspend fun setSyncFrequency(frequency: SyncFrequency) = dataStore.edit { it[SYNC_FREQUENCY] = frequency.name }

    /** False until a currency is picked in Settings or taken from an account. */
    val currencyChosen: Flow<Boolean> = dataStore.data.map { it[CURRENCY] != null }.distinctUntilChanged()

    suspend fun setCurrency(code: String) = dataStore.edit { it[CURRENCY] = code }

    private companion object {
        val CURRENCY = stringPreferencesKey("currency")
        val SYNC_FREQUENCY = stringPreferencesKey("sync_frequency")
        val NOTE_ALWAYS_SHOWN = booleanPreferencesKey("note_always_shown")
        val QUICK_ADD = booleanPreferencesKey("quick_add_notification")
        val QUICK_ADD_ASKED = booleanPreferencesKey("quick_add_asked")
        val DAILY_REMINDER = booleanPreferencesKey("daily_reminder")
        val REMINDER_HOUR = intPreferencesKey("daily_reminder_hour")
        val NO_SPEND_DAYS = stringSetPreferencesKey("no_spend_days")
        val REMINDER_SCHEDULED_HOUR = intPreferencesKey("daily_reminder_scheduled_hour")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val APP_LOCK_AFTER = intPreferencesKey("app_lock_after_seconds")
        val PHONE_NOTIFICATIONS = booleanPreferencesKey("phone_notifications")
        val LAST_ALERT_SEEN = stringPreferencesKey("last_alert_seen")
        val DEFAULT_SOURCE = stringPreferencesKey("default_source_account_id")
        val DEFAULT_DESTINATION = stringPreferencesKey("default_destination_account_id")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SERVER_ADDRESS = stringPreferencesKey("server_address")
        val GUEST_CHOICE_PENDING = booleanPreferencesKey("guest_data_choice_pending")
    }
}

private fun String.toUuidOrNull(): UUID? = runCatching { UUID.fromString(this) }.getOrNull()
