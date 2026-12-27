package com.itexpert120.yomu.feature.reader

import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.core.designsystem.InstrumentSans
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonEmphasis
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuDialog
import com.itexpert120.yomu.core.designsystem.YomuEmptyState
import com.itexpert120.yomu.core.designsystem.YomuTextField
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPopupEnter
import com.itexpert120.yomu.core.designsystem.yomuPopupExit
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.CURATED_GOOGLE_FONTS
import com.itexpert120.yomu.core.model.CuratedFont
import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.feature.settings.SettingsCaptionStyle
import com.itexpert120.yomu.feature.settings.SettingsSubpage
import com.itexpert120.yomu.feature.settings.choiceRing
import kotlinx.coroutines.delay
import java.io.File

// Cap search results so filtering/rendering the ~1900-family catalog stays snappy.
private const val MAX_FONT_RESULTS = 40

/** [onBack] null embeds the library without its back row (the tablet settings detail pane). */
@Composable
fun FontLibraryRoute(onBack: (() -> Unit)?) {
    val viewModel: FontLibraryViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    FontLibraryScreen(
        state = state,
        onBack = onBack,
        onInstall = viewModel::onInstallFont,
        onRemove = viewModel::onRemoveFont,
        preview = viewModel::preview,
    )
}

/** Full screen for choosing optional reading fonts from Google Fonts. */
@Composable
fun FontLibraryScreen(
    state: FontLibraryUiState,
    onBack: (() -> Unit)?,
    onInstall: (String) -> Unit,
    onRemove: (String) -> Unit,
    preview: suspend (String) -> File? = { null },
) {
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    // Family → installed regular face, so an installed font can preview itself in its row.
    val installedFonts = remember(state.installedFonts) {
        state.installedFonts.associate { it.family to it.regularPath }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val trimmed = query.trim()
    val results = remember(trimmed, state.catalog, state.installedFonts) {
        if (trimmed.isEmpty()) {
            // Fonts found by searching come first; a suggested one keeps its place once installed.
            val suggested = CURATED_GOOGLE_FONTS.mapTo(HashSet()) { it.family }
            state.installedFonts.filterNot { it.family in suggested }.map { CuratedFont(it.family, "Installed") } + CURATED_GOOGLE_FONTS
        } else {
            state.catalog.asSequence()
                .filter { it.family.contains(trimmed, ignoreCase = true) }
                // Prefix matches first, then the rest alphabetically.
                .sortedWith(
                    compareByDescending<CuratedFont> { it.family.startsWith(trimmed, true) }
                        .thenBy { it.family },
                )
                .take(MAX_FONT_RESULTS)
                .toList()
        }
    }
    val stack = YomuTheme.stack

    SettingsSubpage(
        title = if (onBack != null) "Reading fonts" else null,
        onBack = onBack,
        contentPadding = if (onBack != null) 24.dp else 32.dp,
    ) {
        if (onBack == null) {
            Text(
                text = "Reading fonts",
                style = StackType.Title,
                color = stack.ink,
                modifier = Modifier.padding(top = 28.dp, bottom = 6.dp),
            )
        }
        YomuTextField(
            value = query,
            onValueChange = { query = it },
            label = "Search Google Fonts",
            placeholder = "Search Google Fonts",
            showLabel = false,
            leadingIcon = StackIcons.Search,
            imeAction = ImeAction.Search,
            capitalization = KeyboardCapitalization.Words,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (state.error != null) {
            Text(
                text = state.error,
                style = SettingsCaptionStyle,
                color = stack.danger,
                modifier = Modifier
                    .padding(top = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (results.isEmpty()) {
            YomuEmptyState(
                title = "No fonts match “$trimmed”",
                body = "Check the spelling, or try a shorter name.",
                modifier = Modifier.padding(top = 48.dp),
            ) {
                YomuButton(text = "Clear search", onClick = { query = "" }, emphasis = YomuButtonEmphasis.Secondary)
            }
            return@SettingsSubpage
        }
        BoxWithConstraints(Modifier.padding(top = 20.dp)) {
            val columns = (maxWidth / 190.dp).toInt().coerceIn(2, 4)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                results.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { font ->
                            key(font.family) {
                                FontTile(
                                    font = font,
                                    installedPath = installedFonts[font.family],
                                    downloading = font.family in state.downloadingFonts,
                                    preview = preview,
                                    onInstall = { onInstall(font.family) },
                                    onRemove = { removing = font.family },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Text(
            text = "Fonts are fetched from Google Fonts once, then stay on this device.",
            style = SettingsCaptionStyle,
            color = stack.muted,
            modifier = Modifier.padding(top = 18.dp),
        )
    }
    removing?.let { family ->
        YomuDialog(
            title = "Remove $family?",
            text = "Books set in it go back to a built-in font. You can add it again at any time.",
            confirmLabel = "Remove",
            destructive = true,
            onConfirm = {
                onRemove(family)
                removing = null
            },
            onDismiss = { removing = null },
        )
    }
}

private enum class FontTileState { Available, Downloading, Installed }

/** One font: its name in its own face. A tap adds it; once here, a tap offers to remove it. */
@Composable
private fun FontTile(
    font: CuratedFont,
    installedPath: String?,
    downloading: Boolean,
    preview: suspend (String) -> File?,
    onInstall: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    val shape = RoundedCornerShape(18.dp)
    val status = when {
        downloading -> FontTileState.Downloading
        installedPath != null -> FontTileState.Installed
        else -> FontTileState.Available
    }
    val face by produceState<FontFamily?>(null, font.family, installedPath) {
        // Search results change with every letter; only the ones that stay are worth fetching.
        if (installedPath == null) delay(150)
        val file = installedPath?.let(::File) ?: preview(font.family)
        value = file?.takeIf { it.exists() }?.let { runCatching { FontFamily(Typeface.createFromFile(it)) }.getOrNull() } ?: value
    }
    Column(
        modifier = modifier
            .height(124.dp)
            .yomuPressable(
                onClick = {
                    when (status) {
                        FontTileState.Available -> onInstall()
                        FontTileState.Installed -> onRemove()
                        FontTileState.Downloading -> Unit
                    }
                },
                shape = shape,
            )
            .semantics(mergeDescendants = true) {
                stateDescription = when (status) {
                    FontTileState.Available -> "Tap to download"
                    FontTileState.Downloading -> "Downloading"
                    FontTileState.Installed -> "Installed. Tap to remove"
                }
            }
            .choiceRing(status == FontTileState.Installed, shape)
            .padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Crossfade(face, Modifier.weight(1f), MaterialTheme.motionScheme.defaultEffectsSpec(), label = "face") { shown ->
            Text(
                text = font.family,
                style = StackType.Section.copy(fontWeight = FontWeight.Normal, fontFamily = shown ?: InstrumentSans, letterSpacing = 0.sp),
                color = if (shown != null) stack.ink else stack.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(font.category.ifBlank { "Font" }, style = StackType.Value, color = stack.muted, modifier = Modifier.weight(1f))
            AnimatedContent(
                targetState = status,
                transitionSpec = { yomuPopupEnter() togetherWith yomuPopupExit() },
                contentAlignment = Alignment.Center,
                label = "status",
            ) { shown ->
                when (shown) {
                    FontTileState.Available -> Icon(StackIcons.Download, contentDescription = null, tint = stack.muted, modifier = Modifier.size(20.dp))
                    FontTileState.Downloading -> CircularProgressIndicator(Modifier.size(20.dp), color = stack.accentInk, strokeWidth = 2.dp, trackColor = stack.track)
                    FontTileState.Installed -> Icon(StackIcons.Check, contentDescription = null, tint = stack.accentInk, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun FontLibraryPreview(mode: YomuThemeMode) {
    YomuDesignTheme(themeMode = mode) {
        FontLibraryScreen(
            state = FontLibraryUiState(
                installedFonts = listOf(CustomFontRef(family = CURATED_GOOGLE_FONTS.first().family, regularPath = "")),
                downloadingFonts = setOf(CURATED_GOOGLE_FONTS[1].family),
            ),
            onBack = {},
            onInstall = {},
            onRemove = {},
        )
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun FontLibraryLightPreview() = FontLibraryPreview(YomuThemeMode.Light)

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun FontLibraryDarkPreview() = FontLibraryPreview(YomuThemeMode.Dark)
