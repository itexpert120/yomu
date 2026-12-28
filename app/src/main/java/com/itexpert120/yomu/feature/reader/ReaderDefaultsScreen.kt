package com.itexpert120.yomu.feature.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuReadableMaxWidth
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.bleedHorizontally
import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.core.model.CustomReaderTheme
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.model.ReaderTextAlign
import com.itexpert120.yomu.core.model.ReaderThemeMode
import com.itexpert120.yomu.feature.settings.SettingsSectionLabel
import com.itexpert120.yomu.feature.settings.SettingsTopRow
import com.itexpert120.yomu.feature.settings.clearOfCutout
import java.io.File

private const val ReaderDefaultsTitle = "Reading defaults"
private const val ReaderDefaultsExplainer =
    "Every book starts with these. Changes you make while reading stay with that book."

@Composable
fun ReaderDefaultsRoute(onBack: (() -> Unit)?, onOpenFontLibrary: () -> Unit) {
    val viewModel: ReaderDefaultsViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    SaveFailureNotice(state.settingsError, viewModel::onRetrySettings)
    ReaderDefaultsScreen(
        settings = state.settings,
        customThemes = state.customThemes,
        customFonts = state.installedFonts,
        onUpdate = viewModel::onUpdate,
        onOpenCustomTheme = viewModel::onOpenCustomTheme,
        onApplyCustomTheme = viewModel::onApplyCustomTheme,
        onOpenFontLibrary = onOpenFontLibrary,
        onBack = onBack,
    )
    CustomThemeSheet(
        visible = state.customSheetVisible,
        settings = state.settings,
        customThemes = state.customThemes,
        onDismiss = viewModel::onCloseCustomTheme,
        onUpdateSettings = viewModel::onUpdate,
        onSave = viewModel::onSaveCustomTheme,
        onApply = viewModel::onApplyCustomTheme,
        onDelete = viewModel::onDeleteCustomTheme,
    )
}

/**
 * The app-wide reading defaults on a sheet: a live page preview, then theme, layout, font, size
 * and spacing, and the while-reading toggles. From the expanded width the preview stands beside
 * the controls. [onBack] null (the tablet settings pane) swaps the back row for a pane title.
 */
@Composable
internal fun ReaderDefaultsScreen(
    settings: ReaderSettings,
    customThemes: List<CustomReaderTheme>,
    customFonts: List<CustomFontRef>,
    onUpdate: (ReaderSettings) -> Unit,
    onOpenCustomTheme: () -> Unit,
    onApplyCustomTheme: (CustomReaderTheme) -> Unit,
    onOpenFontLibrary: () -> Unit,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    var page by rememberSaveable { mutableStateOf(ReaderDisplayPage.Main) }
    val up = { page = page.parent ?: page }
    BackHandler(enabled = page.parent != null, onBack = up)
    // The same menu as the in-reader Display sheet. It pads itself.
    val controls: @Composable ColumnScope.(Dp) -> Unit = { gutter ->
        // In the tablet pane there is no top row to carry the way back.
        if (onBack == null && page.parent != null) {
            SettingsTopRow(title = page.title, onBack = up)
        }
        ReaderDisplayMenu(
            page = page,
            onOpenPage = { page = it },
            settings = settings,
            onUpdateSettings = onUpdate,
            customThemes = customThemes,
            customFonts = customFonts,
            onOpenCustomTheme = onOpenCustomTheme,
            onApplyCustomTheme = onApplyCustomTheme,
            onGetFonts = onOpenFontLibrary,
            gutter = gutter,
            modifier = Modifier.bleedHorizontally(gutter).padding(top = 20.dp),
        )
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(stack.desk)
            .clearOfCutout(),
    ) {
        val sideBySide = YomuWidthClass.fromWidth(maxWidth).isExpanded
        val gutter = if (onBack == null || sideBySide) 32.dp else 24.dp
        Column(Modifier.fillMaxSize().then(if (onBack != null) Modifier.statusBarsPadding() else Modifier)) {
            if (onBack != null) {
                val main = page == ReaderDisplayPage.Main
                SettingsTopRow(title = if (main) ReaderDefaultsTitle else page.title, onBack = if (main) onBack else up)
            }
            if (sideBySide) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    DefaultsColumn(page = page, gutter = gutter, endGutter = 24.dp, modifier = Modifier.weight(1f)) {
                        if (onBack == null) PaneTitle()
                        Explainer()
                        controls(gutter)
                    }
                    // Supporting pane: the preview stays put while the controls scroll beside it.
                    Column(
                        Modifier
                            .width(300.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(top = if (onBack == null) 28.dp else 16.dp, end = gutter, bottom = 24.dp),
                    ) {
                        SettingsSectionLabel("Preview", top = 0.dp)
                        Spacer(Modifier.height(8.dp))
                        ReaderDefaultsPreview(settings = settings, showChapter = true)
                    }
                }
            } else {
                DefaultsColumn(page = page, gutter = gutter, endGutter = gutter, modifier = Modifier.weight(1f)) {
                    if (onBack == null) PaneTitle()
                    Explainer()
                    ReaderDefaultsPreview(settings = settings, modifier = Modifier.padding(top = 14.dp))
                    controls(gutter)
                }
            }
        }
    }
}

@Composable
private fun DefaultsColumn(
    page: ReaderDisplayPage,
    gutter: Dp,
    endGutter: Dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Each page of the menu starts at its top.
    val scroll = remember(page) { ScrollState(0) }
    Column(
        modifier = modifier
            .fillMaxHeight()
            .imePadding()
            .verticalScroll(scroll)
            .padding(start = gutter, end = endGutter)
            .widthIn(max = YomuReadableMaxWidth)
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.only(WindowInsetsSides.Bottom))
            .padding(bottom = 24.dp),
        content = content,
    )
}

@Composable
private fun PaneTitle() {
    Text(
        text = ReaderDefaultsTitle,
        style = StackType.Title,
        color = YomuTheme.stack.ink,
        modifier = Modifier
            .padding(top = 28.dp, bottom = 6.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Explainer() {
    Text(
        text = ReaderDefaultsExplainer,
        style = StackType.Label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, lineHeight = 18.sp),
        color = YomuTheme.stack.muted,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** The page every book opens on, cut to whatever size [modifier] gives it. */
@Composable
internal fun ReaderPageSample(settings: ReaderSettings, modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(Color(settings.backgroundArgb))
            .border(BorderStroke(1.dp, Color(settings.colorPalette.borderArgb)), RoundedCornerShape(24.dp))
            .padding(start = 24.dp, end = 24.dp, top = 22.dp)
            .clearAndSetSemantics { },
    ) {
        Text(
            text = "$PreviewPassage The Mole was silent for a minute or two. But he began to feel more and more ashamed of himself.",
            color = Color(settings.textArgb),
            overflow = TextOverflow.Clip,
            style = TextStyle(
                fontFamily = rememberReadingFontFamily(settings),
                fontSize = (18 * settings.renderedFontScale).sp,
                lineHeight = (settings.lineHeight ?: PreviewAutoLineHeight).em,
            ),
        )
    }
}

/** A miniature of the page itself: reading-theme colours, the chosen font, size and spacing. */
@Composable
internal fun ReaderDefaultsPreview(
    settings: ReaderSettings,
    modifier: Modifier = Modifier,
    showChapter: Boolean = false,
) {
    // Reading-theme colours on purpose: this card is the page, not app chrome.
    val pageBackground = Color(settings.backgroundArgb)
    val pageText = Color(settings.textArgb)
    val pageMuted = Color(settings.colorPalette.secondaryTextArgb)
    val family = rememberReadingFontFamily(settings)
    val lineHeight = settings.lineHeight ?: PreviewAutoLineHeight
    val fontName = settings.customFont?.family ?: settings.font.displayName
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(pageBackground, RoundedCornerShape(24.dp))
            .border(BorderStroke(1.dp, Color(settings.colorPalette.borderArgb)), RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Preview: $fontName at ${(settings.fontScale * 100).toInt()}%"
            },
    ) {
        if (showChapter) {
            Text(
                text = "Chapter VII",
                style = StackType.Caption,
                color = pageMuted,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Text(
            text = PreviewPassage,
            color = pageText,
            style = TextStyle(
                fontFamily = family,
                fontSize = (16 * settings.fontScale).sp,
                lineHeight = lineHeight.em,
                textAlign = if (settings.textAlign == ReaderTextAlign.Justify) TextAlign.Justify else TextAlign.Start,
                hyphens = Hyphens.Auto,
            ),
        )
    }
}

@Composable
internal fun rememberReadingFontFamily(settings: ReaderSettings): FontFamily? {
    val assets = LocalContext.current.assets
    val custom = settings.customFont
    return remember(settings.font, custom?.regularPath) {
        runCatching {
            if (custom != null) {
                FontFamily(Font(file = File(custom.regularPath)))
            } else {
                FontFamily(Font(path = "fonts/${settings.font.name}-Regular.ttf", assetManager = assets))
            }
        }.getOrNull()
    }
}

private const val PreviewAutoLineHeight = 1.6f

// The Wind in the Willows (Kenneth Grahame, 1908), public domain.
private const val PreviewPassage =
    "The Rat’s light footfall was presently heard approaching over the parched grass. " +
        "“O, the blessed coolness!” he said, and sat down, gazing thoughtfully into the river."

@Composable
private fun DefaultsPreview(mode: YomuThemeMode, settings: ReaderSettings) {
    YomuDesignTheme(themeMode = mode) {
        ReaderDefaultsScreen(
            settings = settings,
            customThemes = emptyList(),
            customFonts = emptyList(),
            onUpdate = {},
            onOpenCustomTheme = {},
            onApplyCustomTheme = {},
            onOpenFontLibrary = {},
            onBack = {},
        )
    }
}

@Preview(widthDp = 360, heightDp = 1400)
@Composable
private fun ReaderDefaultsLightPreview() = DefaultsPreview(YomuThemeMode.Light, ReaderSettings(theme = ReaderThemeMode.Light))

@Preview(widthDp = 360, heightDp = 1400)
@Composable
private fun ReaderDefaultsDarkPreview() = DefaultsPreview(YomuThemeMode.Dark, ReaderSettings(theme = ReaderThemeMode.Sepia))

@Preview(widthDp = 1100, heightDp = 800)
@Composable
private fun ReaderDefaultsWidePreview() = DefaultsPreview(YomuThemeMode.Light, ReaderSettings(theme = ReaderThemeMode.Light))
