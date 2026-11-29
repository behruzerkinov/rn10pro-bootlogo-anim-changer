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
import dev.sweetlogostudio.app.data.model.fontChoiceFromStored
import dev.sweetlogostudio.app.data.model.themeModeFromStored
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "sls_theme_prefs")

class AppSettingsStore(context: Context) {
    private val dataStore = context.applicationContext.settingsDataStore

    private object Keys {
        val LIQUID_GLASS = booleanPreferencesKey("liquid_glass")
        val NATIVE_BLUR = booleanPreferencesKey("native_blur")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_CHOICE = stringPreferencesKey("font_choice")

        /** Legacy key; read once as the default for [LIQUID_GLASS] until the new key is written. */
        val LEGACY_ENABLE_BLUR = booleanPreferencesKey("enable_blur")
    }

    val flow: Flow<AppSettings> = dataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { prefs -> readSettings(prefs) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val next = transform(readSettings(prefs))
            prefs[Keys.LIQUID_GLASS] = next.liquidGlass
            prefs[Keys.NATIVE_BLUR] = next.nativeBlur
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.FONT_CHOICE] = next.fontChoice.name
        }
    }

    private fun readSettings(prefs: Preferences): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            liquidGlass = prefs[Keys.LIQUID_GLASS] ?: prefs[Keys.LEGACY_ENABLE_BLUR] ?: defaults.liquidGlass,
            nativeBlur = prefs[Keys.NATIVE_BLUR] ?: defaults.nativeBlur,
            themeMode = themeModeFromStored(prefs[Keys.THEME_MODE]),
            fontChoice = fontChoiceFromStored(prefs[Keys.FONT_CHOICE]),
        )
    }
}
