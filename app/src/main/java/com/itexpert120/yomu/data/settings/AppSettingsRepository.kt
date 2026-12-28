package com.itexpert120.yomu.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.itexpert120.yomu.core.model.HeadingFont
import com.itexpert120.yomu.core.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** App-level appearance preferences. Backed by Preferences DataStore. */
@Singleton
class AppSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val themePreference: Flow<ThemePreference> = dataStore.data.map { prefs ->
        prefs[KeyThemePreference]?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() }
            ?: ThemePreference.System
    }

    /** Use pure-black surfaces when the resolved theme is dark. */
    val oledDark: Flow<Boolean> = dataStore.data.map { prefs -> prefs[KeyOledDark] ?: false }

    /**
     * Older versions' colour style. Nothing here uses it, but they sync it in the same record as the
     * theme, so whatever they chose is kept and sent back as it came.
     */
    val colorStyle: Flow<String> = dataStore.data.map { prefs -> prefs[KeyColorStyle] ?: "Balanced" }

    /** The face of the app's titles; each device keeps its own. */
    val headingFont: Flow<HeadingFont> = dataStore.data.map { prefs -> HeadingFont.fromStoredName(prefs[KeyHeadingFont]) }

    suspend fun setHeadingFont(font: HeadingFont) {
        dataStore.edit { it[KeyHeadingFont] = font.name }
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        dataStore.edit { it[KeyThemePreference] = preference.name }
    }

    suspend fun setOledDark(enabled: Boolean) {
        dataStore.edit { it[KeyOledDark] = enabled }
    }

    suspend fun setColorStyle(style: String) {
        dataStore.edit { it[KeyColorStyle] = style }
    }

    private companion object {
        val KeyThemePreference = stringPreferencesKey("theme_preference")
        val KeyOledDark = booleanPreferencesKey("theme_oled_dark")
        val KeyHeadingFont = stringPreferencesKey("heading_font")
        val KeyColorStyle = stringPreferencesKey("color_style")
    }
}
