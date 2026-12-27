package com.itexpert120.yomu.feature.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackColors
import com.itexpert120.yomu.core.designsystem.StackCompactHeader
import com.itexpert120.yomu.core.designsystem.StackHeaderFadeDistance
import com.itexpert120.yomu.core.designsystem.StackHeaderSnap
import com.itexpert120.yomu.core.designsystem.StackTitleRow
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuAppSurface
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.rememberStackHeaderFling
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.model.ReaderThemeMode
import com.itexpert120.yomu.core.model.ThemePreference
import com.itexpert120.yomu.feature.reader.ReaderPageSample
import com.itexpert120.yomu.feature.sync.SyncUiState
import com.itexpert120.yomu.feature.sync.shortStatus

/** Everything the Settings list shows; the Route fills it from the app, reader and sync state. */
internal data class SettingsUiState(
    val selectedTheme: ThemePreference = ThemePreference.System,
    val oledDark: Boolean = false,
    val readerSettings: ReaderSettings = ReaderSettings(),
    val installedFontCount: Int = 0,
    val sync: SyncUiState = SyncUiState(),
)

/** What the Settings list asks for; the Route sends each to its place. */
internal class SettingsActions(
    val onSelectTheme: (ThemePreference) -> Unit,
    val onToggleOled: (Boolean) -> Unit,
    val onOpenReadingDefaults: () -> Unit,
    val onOpenFonts: () -> Unit,
    val onOpenSync: () -> Unit,
    val onSendFeedback: () -> Unit,
    val onOpenAbout: () -> Unit,
)

/** Light, Dark, Auto: the order the choices read in. */
private val ThemeOrder = listOf(ThemePreference.Light, ThemePreference.Dark, ThemePreference.System)

private val ThemePreference.choice: String
    get() = when (this) {
        ThemePreference.System -> "Auto"
        ThemePreference.Light -> "Light"
        ThemePreference.Dark -> "Dark"
    }

/** "Literata, White": the font and page theme every book starts with. */
internal fun ReaderSettings.defaultsSummary(): String = "${customFont?.family ?: font.displayName}, ${theme.displayName}"

/**
 * Settings: the page you read on, how the app looks, then the few places that have more. A page
 * behind Home's gear on a phone ([onBack]), a place of its own beside the rail or sidebar.
 */
@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    actions: SettingsActions,
    onBack: (() -> Unit)?,
    scroll: ScrollState = rememberScrollState(),
) {
    YomuAppSurface {
        val gutter = if (YomuWidthClass.fromWidth(maxWidth).isWide) 40.dp else 24.dp
        if (onBack != null) {
            SettingsSubpage(title = "Settings", onBack = onBack, contentPadding = gutter) {
                Spacer(Modifier.height(12.dp))
                SettingsCards(state, actions)
            }
            return@YomuAppSurface
        }
        val fade = with(LocalDensity.current) { StackHeaderFadeDistance.toPx() }
        val progress = remember(scroll, fade) { { (scroll.value / fade).coerceIn(0f, 1f) } }
        StackHeaderSnap(scroll)
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll, flingBehavior = rememberStackHeaderFling(scroll))
                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                    .padding(bottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() + 24.dp),
            ) {
                StackTitleRow(title = "Settings", gutter = gutter, collapse = progress)
                Column(Modifier.padding(horizontal = gutter).padding(top = 16.dp)) { SettingsCards(state, actions) }
            }
            StackCompactHeader(title = "Settings", progress = progress, gutter = gutter)
        }
    }
}

@Composable
private fun SettingsCards(state: SettingsUiState, actions: SettingsActions) {
    Column(Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
        ReadingPageCard(state.readerSettings, actions.onOpenReadingDefaults)
        Spacer(Modifier.height(32.dp))
        SettingsCard(title = "Appearance") {
            ThemePictures(state.selectedTheme, actions.onSelectTheme, Modifier.padding(top = 8.dp, bottom = 8.dp))
            // Black only applies once the app is dark.
            val dark = state.selectedTheme != ThemePreference.Light
            SettingsSwitchRow(
                title = "Pure black",
                subtitle = "When the app is dark",
                checked = state.oledDark && dark,
                enabled = dark,
                onCheckedChange = actions.onToggleOled,
            )
        }
        SettingsCard(title = "Your books") {
            SettingsRow(
                title = "Fonts",
                subtitle = if (state.installedFontCount == 1) "1 to read in" else "${state.installedFontCount} to read in",
                icon = StackIcons.TextFields,
                onClick = actions.onOpenFonts,
            )
            SettingsRow(title = "Sync", subtitle = shortStatus(state.sync), icon = StackIcons.Devices, onClick = actions.onOpenSync)
        }
        SettingsCard(title = "Help") {
            SettingsRow(title = "Send feedback", icon = StackIcons.ChatBubble, onClick = actions.onSendFeedback)
            SettingsRow(title = "About", icon = StackIcons.Info, onClick = actions.onOpenAbout)
        }
    }
}

/** The page every book opens on, as it is set now: its colour, its font, its size. Opens the defaults. */
@Composable
private fun ReadingPageCard(settings: ReaderSettings, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().yomuPressable(onClick = onClick, role = Role.Button, shape = shape)) {
        ReaderPageSample(settings, Modifier.fillMaxWidth().height(168.dp).clip(shape))
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Reading defaults", style = StackType.Row, color = stack.ink)
                Text(settings.defaultsSummary(), style = StackType.Value, color = stack.muted)
            }
            Icon(StackIcons.KeyboardArrowRight, contentDescription = null, tint = stack.faint, modifier = Modifier.size(20.dp))
        }
    }
}

/** Light, Dark and Auto as small pictures of the app; the chosen one wears a ring. */
@Composable
private fun ThemePictures(selected: ThemePreference, onSelect: (ThemePreference) -> Unit, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        ThemeOrder.forEach { theme ->
            val chosen = theme == selected
            val shape = RoundedCornerShape(18.dp)
            Column(
                Modifier
                    .weight(1f)
                    .yomuPressable(onClick = { onSelect(theme) }, role = Role.RadioButton, shape = shape)
                    .semantics { this.selected = chosen },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(124.dp)
                        .border(if (chosen) 2.5.dp else 1.dp, if (chosen) stack.accentInk else stack.track, shape)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .drawBehind { drawMiniApp(theme) },
                )
                Text(
                    text = theme.choice,
                    style = if (chosen) StackType.Label else StackType.Value,
                    color = if (chosen) stack.ink else stack.muted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** The library in miniature: a title and four covers. Auto shows both halves. */
private fun DrawScope.drawMiniApp(theme: ThemePreference) {
    fun page(colors: StackColors) {
        drawRect(colors.desk)
        val gap = size.width * 0.1f
        val cover = (size.width - gap * 3) / 2
        val corner = CornerRadius(2.dp.toPx())
        drawRoundRect(colors.ink, Offset(gap, gap * 1.3f), Size(size.width * 0.42f, 6.dp.toPx()), corner)
        MiniCovers.forEachIndexed { index, color ->
            val x = gap + (cover + gap) * (index % 2)
            val y = gap * 1.3f + 16.dp.toPx() + (cover * 1.4f + gap) * (index / 2)
            drawRoundRect(color, Offset(x, y), Size(cover, cover * 1.4f), corner)
        }
    }
    when (theme) {
        ThemePreference.Light -> page(StackColors.Light)

        ThemePreference.Dark -> page(StackColors.Dark)

        ThemePreference.System -> {
            page(StackColors.Light)
            clipRect(left = size.width / 2) { page(StackColors.Dark) }
        }
    }
}

private val MiniCovers = listOf(Color(0xFF6B3A36), Color(0xFF4D6A4A), Color(0xFF3F5878), Color(0xFFB08A4A))

private val PreviewActions = SettingsActions({}, {}, {}, {}, {}, {}, {})

private val PreviewState = SettingsUiState(
    selectedTheme = ThemePreference.System,
    readerSettings = ReaderSettings(theme = ReaderThemeMode.Light),
    installedFontCount = 7,
    sync = SyncUiState(enabled = true),
)

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SettingsLightPreview() {
    YomuDesignTheme(themeMode = YomuThemeMode.Light) { SettingsScreen(PreviewState, PreviewActions, onBack = {}) }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun SettingsDarkPreview() {
    YomuDesignTheme(themeMode = YomuThemeMode.Dark) {
        SettingsScreen(PreviewState.copy(selectedTheme = ThemePreference.Light, sync = SyncUiState()), PreviewActions, onBack = {})
    }
}

@Preview(widthDp = 1000, heightDp = 800)
@Composable
private fun SettingsTabletPreview() {
    YomuDesignTheme(themeMode = YomuThemeMode.Oled) { SettingsScreen(PreviewState.copy(oledDark = true), PreviewActions, onBack = null) }
}
