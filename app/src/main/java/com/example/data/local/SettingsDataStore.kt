package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DecoderPreference
import com.example.data.model.SortOption
import com.example.data.model.ThemeMode
import com.example.data.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "player_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LEGACY_DARK_THEME = booleanPreferencesKey("dark_theme")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val SKIP_SECONDS = intPreferencesKey("skip_seconds")
        val SUBTITLE_SIZE_SP = floatPreferencesKey("subtitle_size_sp")
        val SUBTITLE_BG_OPACITY = floatPreferencesKey("subtitle_bg_opacity")
        val DECODER_PREFERENCE = stringPreferencesKey("decoder_preference")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val PIP_ENABLED = booleanPreferencesKey("pip_enabled")
        val BACKGROUND_PLAY_ENABLED = booleanPreferencesKey("background_play_enabled")
    }

    val preferences: Flow<UserPreferences> = context.settingsDataStore.data.map { prefs ->
        val resolvedThemeMode = prefs[Keys.THEME_MODE]?.let {
            runCatching { ThemeMode.valueOf(it) }.getOrNull()
        } ?: when (prefs[Keys.LEGACY_DARK_THEME]) {
            false -> ThemeMode.LIGHT
            else -> ThemeMode.DARK
        }

        UserPreferences(
            themeMode = resolvedThemeMode,
            defaultSpeed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f,
            skipSeconds = prefs[Keys.SKIP_SECONDS] ?: 10,
            subtitleSizeSp = prefs[Keys.SUBTITLE_SIZE_SP] ?: 18f,
            subtitleBgOpacity = prefs[Keys.SUBTITLE_BG_OPACITY] ?: 0.6f,
            decoderPreference = prefs[Keys.DECODER_PREFERENCE]?.let {
                runCatching { DecoderPreference.valueOf(it) }.getOrNull()
            } ?: DecoderPreference.HARDWARE_FIRST,
            sortOption = prefs[Keys.SORT_OPTION]?.let {
                runCatching { SortOption.valueOf(it) }.getOrNull()
            } ?: SortOption.NAME,
            pipEnabled = prefs[Keys.PIP_ENABLED] ?: false,
            backgroundPlayEnabled = prefs[Keys.BACKGROUND_PLAY_ENABLED] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultSpeed(speed: Float) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_SPEED] = speed }
    }

    suspend fun setSkipSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[Keys.SKIP_SECONDS] = seconds }
    }

    suspend fun setSubtitleSizeSp(sizeSp: Float) {
        context.settingsDataStore.edit { it[Keys.SUBTITLE_SIZE_SP] = sizeSp }
    }

    suspend fun setSubtitleBgOpacity(opacity: Float) {
        context.settingsDataStore.edit { it[Keys.SUBTITLE_BG_OPACITY] = opacity }
    }

    suspend fun setDecoderPreference(preference: DecoderPreference) {
        context.settingsDataStore.edit { it[Keys.DECODER_PREFERENCE] = preference.name }
    }

    suspend fun setSortOption(sortOption: SortOption) {
        context.settingsDataStore.edit { it[Keys.SORT_OPTION] = sortOption.name }
    }

    suspend fun setPipEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.PIP_ENABLED] = enabled }
    }

    suspend fun setBackgroundPlayEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BACKGROUND_PLAY_ENABLED] = enabled }
    }
}
