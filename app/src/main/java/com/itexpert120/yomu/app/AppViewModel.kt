package com.itexpert120.yomu.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.model.HeadingFont
import com.itexpert120.yomu.core.model.ThemePreference
import com.itexpert120.yomu.data.settings.AppSettingsRepository
import com.itexpert120.yomu.data.stats.ReadingWriteQueue
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AppAppearance(
    val themePreference: ThemePreference = ThemePreference.System,
    val oledDark: Boolean = false,
    val headingFont: HeadingFont = HeadingFont.Literata,
    val isLoaded: Boolean = false,
)

/**
 * The concrete theme mode: the saved preference under the system dark setting, with OLED applying
 * only once the result is dark. The one place light/dark/OLED is decided (app shell and Settings).
 */
fun AppAppearance.resolveThemeMode(systemDark: Boolean): YomuThemeMode {
    val dark = when (themePreference) {
        ThemePreference.System -> systemDark
        ThemePreference.Light -> false
        ThemePreference.Dark -> true
    }
    return when {
        !dark -> YomuThemeMode.Light
        oledDark -> YomuThemeMode.Oled
        else -> YomuThemeMode.Dark
    }
}

/**
 * Holds app-shell theme state, persisted through [AppSettingsRepository]. The concrete
 * light/dark/OLED resolution ([resolveThemeMode]) happens in composition, where the system dark
 * setting is observable.
 */
@HiltViewModel
class AppViewModel @Inject constructor(
    private val settings: AppSettingsRepository,
    private val readingWrites: ReadingWriteQueue,
) : ViewModel() {
    val readingWriteError = readingWrites.error
    fun onRetryReadingWrites() = readingWrites.retry()
    val appearance: StateFlow<AppAppearance> = combine(
        settings.themePreference,
        settings.oledDark,
        settings.headingFont,
    ) { themePreference, oledDark, headingFont ->
        AppAppearance(
            themePreference = themePreference,
            oledDark = oledDark,
            headingFont = headingFont,
            isLoaded = true,
        )
    }.catch {
        // Never strand the Android splash if preferences cannot be read; use safe defaults.
        emit(AppAppearance(isLoaded = true))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppAppearance())

    fun onSelectHeadingFont(font: HeadingFont) = viewModelScope.launch {
        settings.setHeadingFont(font)
    }

    fun onSelectTheme(preference: ThemePreference) = viewModelScope.launch {
        settings.setThemePreference(preference)
    }

    fun onSetOledDark(enabled: Boolean) = viewModelScope.launch {
        settings.setOledDark(enabled)
    }
}
