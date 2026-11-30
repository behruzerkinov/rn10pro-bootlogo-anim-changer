package dev.sweetlogostudio.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.sweetlogostudio.app.data.model.AppSettings
import dev.sweetlogostudio.app.data.model.themeModeFromStored
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "sls_theme_prefs")

class AppSettingsStore(context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore

    private object Keys {
        val BLUR_EFFECTS = booleanPreferencesKey("native_blur")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val flow: Flow<AppSettings> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> readSettings(prefs) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val next = transform(readSettings(prefs))
            prefs[Keys.BLUR_EFFECTS] = next.blurEffects
            prefs[Keys.THEME_MODE] = next.themeMode.name
        }
    }

    private fun readSettings(prefs: Preferences): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            blurEffects = prefs[Keys.BLUR_EFFECTS] ?: defaults.blurEffects,
            themeMode = themeModeFromStored(prefs[Keys.THEME_MODE]),
        )
    }
}
