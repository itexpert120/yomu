package com.itexpert120.yomu.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.app.AppViewModel
import com.itexpert120.yomu.core.model.ReaderFont
import com.itexpert120.yomu.feature.about.AboutRoute
import com.itexpert120.yomu.feature.about.sendFeedback
import com.itexpert120.yomu.feature.dictionaries.DictionariesRoute
import com.itexpert120.yomu.feature.dictionaries.DictionariesViewModel
import com.itexpert120.yomu.feature.dictionaries.downloadedSummary
import com.itexpert120.yomu.feature.reader.FontLibraryRoute
import com.itexpert120.yomu.feature.reader.ReaderDefaultsRoute
import com.itexpert120.yomu.feature.reader.ReaderDefaultsViewModel
import com.itexpert120.yomu.feature.sync.SyncRoute
import com.itexpert120.yomu.feature.sync.SyncViewModel

/** Settings: one list; a section with more to it opens as a page, beside the list on a wide window. */
@Composable
fun SettingsRoute(
    appViewModel: AppViewModel,
    onBack: () -> Unit,
    onOpenFontLibrary: () -> Unit,
    onOpenDictionaries: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenReaderDefaults: () -> Unit,
    onOpenSync: () -> Unit,
) {
    val appearance by appViewModel.appearance.collectAsStateWithLifecycle()
    val readerDefaultsViewModel: ReaderDefaultsViewModel = hiltViewModel()
    val readerDefaults by readerDefaultsViewModel.state.collectAsStateWithLifecycle()
    val syncViewModel: SyncViewModel = hiltViewModel()
    val sync by syncViewModel.state.collectAsStateWithLifecycle()
    val dictionariesViewModel: DictionariesViewModel = hiltViewModel()
    val dictionaries by dictionariesViewModel.dictionaries.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsScreen(
        state = SettingsUiState(
            selectedTheme = appearance.themePreference,
            oledDark = appearance.oledDark,
            headingFont = appearance.headingFont,
            readerSettings = readerDefaults.settings,
            installedFontCount = ReaderFont.choices(readerDefaults.settings.font).size + readerDefaults.installedFonts.size,
            dictionaries = dictionaries.downloadedSummary(),
            sync = sync,
        ),
        actions = SettingsActions(
            onSelectTheme = appViewModel::onSelectTheme,
            onToggleOled = appViewModel::onSetOledDark,
            onSelectHeadingFont = appViewModel::onSelectHeadingFont,
            onOpen = { place ->
                when (place) {
                    SettingsPlace.ReadingDefaults -> onOpenReaderDefaults()
                    SettingsPlace.Fonts -> onOpenFontLibrary()
                    SettingsPlace.Dictionaries -> onOpenDictionaries()
                    SettingsPlace.Sync -> onOpenSync()
                    SettingsPlace.About -> onOpenAbout()
                }
            },
            onSendFeedback = { sendFeedback(context) },
        ),
        onBack = onBack,
    ) { place, open ->
        when (place) {
            SettingsPlace.ReadingDefaults -> ReaderDefaultsRoute(onBack = null, onOpenFontLibrary = { open(SettingsPlace.Fonts) })
            SettingsPlace.Fonts -> FontLibraryRoute(onBack = null)
            SettingsPlace.Dictionaries -> DictionariesRoute(onBack = null)
            SettingsPlace.Sync -> SyncRoute(onBack = null)
            SettingsPlace.About -> AboutRoute(onBack = null)
        }
    }
}
