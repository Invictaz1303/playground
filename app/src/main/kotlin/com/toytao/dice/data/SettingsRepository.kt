package com.toytao.dice.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** The single Preferences DataStore that holds the settings. A corrupt file is reset to defaults. */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Reads and writes [AppSettings] in a Preferences DataStore. */
class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs -> prefs.toSettings() }

    /** Atomically replaces the stored settings with [transform] applied to the current ones. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs -> prefs.write(transform(prefs.toSettings())) }
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = enumOrDefault(this[Keys.THEME], defaults.themeMode),
            dynamicColor = this[Keys.DYNAMIC_COLOR] ?: defaults.dynamicColor,
            diceColor = enumOrDefault(this[Keys.DICE_COLOR], defaults.diceColor),
            soundEnabled = this[Keys.SOUND] ?: defaults.soundEnabled,
            hapticsEnabled = this[Keys.HAPTICS] ?: defaults.hapticsEnabled,
            shakeToRoll = this[Keys.SHAKE] ?: defaults.shakeToRoll,
            keepScreenOn = this[Keys.KEEP_SCREEN_ON] ?: defaults.keepScreenOn,
            animationSpeed = enumOrDefault(this[Keys.ANIMATION_SPEED], defaults.animationSpeed),
        )
    }

    private fun MutablePreferences.write(settings: AppSettings) {
        this[Keys.THEME] = settings.themeMode.name
        this[Keys.DYNAMIC_COLOR] = settings.dynamicColor
        this[Keys.DICE_COLOR] = settings.diceColor.name
        this[Keys.SOUND] = settings.soundEnabled
        this[Keys.HAPTICS] = settings.hapticsEnabled
        this[Keys.SHAKE] = settings.shakeToRoll
        this[Keys.KEEP_SCREEN_ON] = settings.keepScreenOn
        this[Keys.ANIMATION_SPEED] = settings.animationSpeed.name
    }

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val DICE_COLOR = stringPreferencesKey("dice_color")
        val SOUND = booleanPreferencesKey("sound")
        val HAPTICS = booleanPreferencesKey("haptics")
        val SHAKE = booleanPreferencesKey("shake_to_roll")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val ANIMATION_SPEED = stringPreferencesKey("animation_speed")
    }
}

/** The enum constant named [name], or [default] when it is missing or no longer exists. */
internal inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: default
