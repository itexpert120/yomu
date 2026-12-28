package com.itexpert120.yomu.feature.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuAppSurface
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.bleedHorizontally
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuFadeThroughEnter
import com.itexpert120.yomu.core.designsystem.yomuFadeThroughExit
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.HeadingFont
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.model.ReaderThemeMode
import com.itexpert120.yomu.core.model.ThemePreference
import com.itexpert120.yomu.feature.reader.rememberReadingFontFamily
import com.itexpert120.yomu.feature.sync.SyncUiState
import com.itexpert120.yomu.feature.sync.shortStatus

/** The pages behind the list: pushed on a phone, shown beside the list on a wide window. */
internal enum class SettingsPlace { ReadingDefaults, Fonts, Dictionaries, Sync, About }

/** Everything the Settings list shows; the Route fills it from the app, reader and sync state. */
internal data class SettingsUiState(
    val selectedTheme: ThemePreference = ThemePreference.System,
    val oledDark: Boolean = false,
    val headingFont: HeadingFont = HeadingFont.Lora,
    val readerSettings: ReaderSettings = ReaderSettings(),
    val installedFontCount: Int = 0,
    // Which dictionaries work without a connection.
    val dictionaries: String = "Online",
    val sync: SyncUiState = SyncUiState(),
)

/** What the Settings list asks for; the Route sends each to its place. */
internal class SettingsActions(
    val onSelectTheme: (ThemePreference) -> Unit,
    val onToggleOled: (Boolean) -> Unit,
    val onSelectHeadingFont: (HeadingFont) -> Unit,
    val onOpen: (SettingsPlace) -> Unit,
    val onSendFeedback: () -> Unit,
)

/** "Lora, White": the font and page theme every book starts with. */
internal fun ReaderSettings.defaultsSummary(): String = "${customFont?.family ?: font.displayName}, ${theme.displayName}"

/**
 * Settings: short groups, every value at the end of its row, a page behind the gear. From the expanded
 * width the list stays at the start and what a row opens ([page]) shows beside it.
 */
@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    onBack: () -> Unit,
    page: @Composable (place: SettingsPlace, open: (SettingsPlace) -> Unit) -> Unit,
) {
    var place by rememberSaveable { mutableStateOf(SettingsPlace.ReadingDefaults) }
    YomuAppSurface {
        if (YomuWidthClass.fromWidth(maxWidth).isExpanded) {
            val stack = YomuTheme.stack
            Row(Modifier.fillMaxSize().background(stack.desk).clearOfCutout()) {
                SettingsSubpage(title = "Settings", onBack = onBack, largeTitle = true, modifier = Modifier.width(ListWidth)) {
                    SettingsCards(state, actions, current = place, onOpen = { place = it })
                }
                Box(Modifier.width(1.dp).fillMaxHeight().background(stack.rule))
                AnimatedContent(
                    targetState = place,
                    transitionSpec = { yomuFadeThroughEnter() togetherWith yomuFadeThroughExit() },
                    label = "settingsPage",
                    // The page starts under the status bar here, whichever it is.
                    modifier = Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility),
                ) { shown -> page(shown) { place = it } }
            }
        } else {
            val gutter = if (YomuWidthClass.fromWidth(maxWidth).isWide) 40.dp else 24.dp
            SettingsSubpage(title = "Settings", onBack = onBack, contentPadding = gutter, largeTitle = true, maxWidth = 600.dp) {
                SettingsCards(state, actions, current = null, onOpen = actions.onOpen)
            }
        }
    }
}

private val ListWidth = 400.dp

/** The groups. [current] is the page showing beside them, or null where pages are pushed instead. */
@Composable
private fun SettingsCards(state: SettingsUiState, actions: SettingsActions, current: SettingsPlace?, onOpen: (SettingsPlace) -> Unit) {
    SettingsCard {
        ReadingDefaultsRow(state.readerSettings, selected = current == SettingsPlace.ReadingDefaults, onClick = { onOpen(SettingsPlace.ReadingDefaults) })
    }
    SettingsCard {
        ThemeRow(state.selectedTheme, actions.onSelectTheme)
        // Black only applies once the app is dark.
        val dark = state.selectedTheme != ThemePreference.Light
        SettingsSwitchRow(
            title = "Pure black",
            subtitle = "When the app is dark",
            checked = state.oledDark && dark,
            enabled = dark,
            onCheckedChange = actions.onToggleOled,
        )
        TitleFontRow(state.headingFont, actions.onSelectHeadingFont)
    }
    SettingsCard {
        SettingsRow(title = "Fonts", value = "${state.installedFontCount}", selected = current == SettingsPlace.Fonts, onClick = { onOpen(SettingsPlace.Fonts) })
        SettingsRow(title = "Dictionaries", value = state.dictionaries, selected = current == SettingsPlace.Dictionaries, onClick = { onOpen(SettingsPlace.Dictionaries) })
        SettingsRow(title = "Sync", value = shortStatus(state.sync), selected = current == SettingsPlace.Sync, onClick = { onOpen(SettingsPlace.Sync) })
    }
    SettingsCard {
        SettingsRow(title = "Send feedback", onClick = actions.onSendFeedback)
        SettingsRow(title = "About", selected = current == SettingsPlace.About, onClick = { onOpen(SettingsPlace.About) })
    }
}

/** How every book opens, beside a small page of it: its colour and its font. Opens the defaults. */
@Composable
private fun ReadingDefaultsRow(settings: ReaderSettings, selected: Boolean, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Row(
        Modifier
            .fillMaxWidth()
            .bleedHorizontally(SettingsRowBleed)
            .settingsSelection(selected)
            .yomuPressable(onClick = onClick, role = Role.Button, pressOutset = 0.dp, pressedScale = 1f, shape = SettingsRowShape)
            .padding(horizontal = SettingsRowBleed)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val page = RoundedCornerShape(6.dp)
        Box(
            Modifier
                .size(width = 58.dp, height = 78.dp)
                .background(Color(settings.backgroundArgb), page)
                .border(1.dp, Color(settings.colorPalette.borderArgb), page)
                .clearAndSetSemantics { },
            contentAlignment = Alignment.Center,
        ) {
            // A picture of the page, so it keeps its size at any text size.
            val size = with(LocalDensity.current) { 22.dp.toSp() }
            Text("Aa", color = Color(settings.textArgb), style = TextStyle(fontFamily = rememberReadingFontFamily(settings), fontSize = size))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 12.dp)) {
            Text("Reading defaults", style = StackType.Row, color = stack.ink)
            Text("How every book opens", style = StackType.Value, color = stack.muted)
            Text(settings.defaultsSummary(), style = StackType.Value, color = stack.muted)
        }
        Icon(StackIcons.KeyboardArrowRight, contentDescription = null, tint = stack.faint, modifier = Modifier.size(20.dp))
    }
}

private val PreviewActions = SettingsActions({}, {}, {}, {}, {})

private val PreviewState = SettingsUiState(
    selectedTheme = ThemePreference.System,
    readerSettings = ReaderSettings(theme = ReaderThemeMode.Light),
    installedFontCount = 7,
    sync = SyncUiState(enabled = true),
)

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun SettingsLightPreview() {
    YomuDesignTheme(themeMode = YomuThemeMode.Light) { SettingsScreen(PreviewState, PreviewActions, onBack = {}) { _, _ -> } }
}

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun SettingsDarkPreview() {
    YomuDesignTheme(themeMode = YomuThemeMode.Dark) {
        SettingsScreen(PreviewState.copy(selectedTheme = ThemePreference.Light, sync = SyncUiState()), PreviewActions, onBack = {}) { _, _ -> }
    }
}

@Preview(widthDp = 1000, heightDp = 800)
@Composable
private fun SettingsTabletPreview() {
    YomuDesignTheme(themeMode = YomuThemeMode.Oled) { SettingsScreen(PreviewState.copy(oledDark = true), PreviewActions, onBack = {}) { _, _ -> } }
}
