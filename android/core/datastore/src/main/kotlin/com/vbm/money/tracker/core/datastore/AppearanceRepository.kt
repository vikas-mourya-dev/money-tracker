package com.vbm.money.tracker.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vbm.money.tracker.core.model.Appearance
import com.vbm.money.tracker.core.model.ColorTheme
import com.vbm.money.tracker.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Reads and saves the user's appearance choices on the device. */
@Singleton
class AppearanceRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val appearance: Flow<Appearance> = dataStore.data
        .map { prefs ->
            Appearance(
                themeMode = prefs[Keys.THEME_MODE].toEnumOr(ThemeMode.SYSTEM),
                colorTheme = prefs[Keys.COLOR_THEME].toEnumOr(ColorTheme.MINT),
                useDynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
            )
        }
        .distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) = dataStore.edit { it[Keys.THEME_MODE] = mode.name }

    suspend fun setColorTheme(theme: ColorTheme) = dataStore.edit {
        it[Keys.COLOR_THEME] = theme.name
        // Picking a preset is a clear signal the user wants it, not the wallpaper colours.
        it[Keys.DYNAMIC_COLOR] = false
    }

    suspend fun setDynamicColor(enabled: Boolean) = dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }

    suspend fun setAmoledBlack(enabled: Boolean) = dataStore.edit { it[Keys.AMOLED_BLACK] = enabled }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_THEME = stringPreferencesKey("color_theme")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
    }
}

private inline fun <reified T : Enum<T>> String?.toEnumOr(default: T): T =
    this?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
