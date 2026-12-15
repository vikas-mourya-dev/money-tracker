package com.vbm.money.tracker.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vbm.money.tracker.core.model.MoneyDefaults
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

    suspend fun setOnboardingDone() = dataStore.edit { it[ONBOARDING_DONE] = true }

    private companion object {
        val DEFAULT_SOURCE = stringPreferencesKey("default_source_account_id")
        val DEFAULT_DESTINATION = stringPreferencesKey("default_destination_account_id")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }
}

private fun String.toUuidOrNull(): UUID? = runCatching { UUID.fromString(this) }.getOrNull()
