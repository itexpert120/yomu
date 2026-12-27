package com.itexpert120.yomu.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.app.AppViewModel
import com.itexpert120.yomu.core.model.ReaderFont
import com.itexpert120.yomu.feature.about.sendFeedback
import com.itexpert120.yomu.feature.reader.ReaderDefaultsViewModel
import com.itexpert120.yomu.feature.sync.SyncViewModel

/** Settings: one list; every section with more to it opens as a page of its own. */
@Composable
fun SettingsRoute(
    appViewModel: AppViewModel,
    onBack: (() -> Unit)?,
    onOpenFontLibrary: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenReaderDefaults: () -> Unit,
    onOpenSync: () -> Unit,
) {
    val appearance by appViewModel.appearance.collectAsStateWithLifecycle()
    val readerDefaultsViewModel: ReaderDefaultsViewModel = hiltViewModel()
    val readerDefaults by readerDefaultsViewModel.state.collectAsStateWithLifecycle()
    val syncViewModel: SyncViewModel = hiltViewModel()
    val sync by syncViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsScreen(
        state = SettingsUiState(
            selectedTheme = appearance.themePreference,
            oledDark = appearance.oledDark,
            headingFont = appearance.headingFont,
            readerSettings = readerDefaults.settings,
            installedFontCount = ReaderFont.choices(readerDefaults.settings.font).size + readerDefaults.installedFonts.size,
            sync = sync,
        ),
        actions = SettingsActions(
            onSelectTheme = appViewModel::onSelectTheme,
            onToggleOled = appViewModel::onSetOledDark,
            onSelectHeadingFont = appViewModel::onSelectHeadingFont,
            onOpenReadingDefaults = onOpenReaderDefaults,
            onOpenFonts = onOpenFontLibrary,
            onOpenSync = onOpenSync,
            onSendFeedback = { sendFeedback(context) },
            onOpenAbout = onOpenAbout,
        ),
        onBack = onBack,
    )
}
