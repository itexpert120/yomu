package com.itexpert120.yomu.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.model.AccentSelection
import com.itexpert120.yomu.core.model.ColorStyle
import com.itexpert120.yomu.core.model.HeadingFont
import com.itexpert120.yomu.core.model.ThemePreference
import com.itexpert120.yomu.data.settings.AppSettingsRepository
import com.itexpert120.yomu.data.stats.ReadingWriteQueue
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AppAppearance(
    val themePreference: ThemePreference = ThemePreference.System,
    val oledDark: Boolean = false,
    val accentSelection: AccentSelection = AccentSelection.FallbackPreset,
    val colorStyle: ColorStyle = ColorStyle.Balanced,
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
        settings.accentSelection,
        settings.colorStyle,
        settings.headingFont,
    ) { themePreference, oledDark, accentSelection, colorStyle, headingFont ->
        AppAppearance(
            themePreference = themePreference,
            oledDark = oledDark,
            accentSelection = accentSelection,
            colorStyle = colorStyle,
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

    /** Quick toggle (library header): System → Light → Dark → System. */
    fun onCycleTheme() = viewModelScope.launch {
        val values = ThemePreference.entries
        val next = values[(settings.themePreference.first().ordinal + 1) % values.size]
        settings.setThemePreference(next)
    }

    fun onSelectTheme(preference: ThemePreference) = viewModelScope.launch {
        settings.setThemePreference(preference)
    }

    fun onSetOledDark(enabled: Boolean) = viewModelScope.launch {
        settings.setOledDark(enabled)
    }

    fun onSelectAccent(selection: AccentSelection) = viewModelScope.launch {
        settings.setAccentSelection(selection)
    }

    fun onSelectColorStyle(style: ColorStyle) = viewModelScope.launch {
        settings.setColorStyle(style)
    }
}
