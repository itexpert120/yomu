@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.reader

import android.graphics.Typeface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonEmphasis
import com.itexpert120.yomu.core.designsystem.YomuContentMaxWidth
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuDialog
import com.itexpert120.yomu.core.designsystem.YomuEmptyState
import com.itexpert120.yomu.core.designsystem.YomuTextField
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPinnedHeaderRule
import com.itexpert120.yomu.core.designsystem.yomuPopupEnter
import com.itexpert120.yomu.core.designsystem.yomuPopupExit
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.CURATED_GOOGLE_FONTS
import com.itexpert120.yomu.core.model.CuratedFont
import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.core.model.ReaderFont
import com.itexpert120.yomu.data.fonts.FONT_SAMPLE
import com.itexpert120.yomu.feature.settings.SettingsCaptionStyle
import com.itexpert120.yomu.feature.settings.SettingsSubpage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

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

/** The catalog's kinds, in the order a reader is likely to want them. */
private val FontKinds = listOf("Serif", "Sans Serif", "Monospace", "Display", "Handwriting")

/** One heading and its fonts; the heading is null for what a search or a kind found. */
@Immutable
private class FontSection(val title: String?, val fonts: List<CuratedFont>)

/**
 * Google Fonts for reading: every font as the same line set in its own face, so they can be compared
 * at a glance. The fonts you have come first, then a few good for books, then all of them.
 */
@Composable
fun FontLibraryScreen(
    state: FontLibraryUiState,
    onBack: (() -> Unit)?,
    onInstall: (String) -> Unit,
    onRemove: (String) -> Unit,
    preview: suspend (String) -> File? = { null },
) {
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    // Family → installed regular face, so an installed font shows itself.
    val installedFonts = remember(state.installedFonts) {
        state.installedFonts.associate { it.family to it.regularPath }
    }
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    val trimmed = query.trim()
    val sections = remember(trimmed, kind, state.catalog, state.installedFonts) { fontSections(trimmed, kind, state) }
    // Faces already loaded, so scrolling back shows them at once.
    val faces = remember { mutableStateMapOf<String, FontFamily>() }
    val list = rememberLazyGridState()
    LaunchedEffect(trimmed, kind) { list.scrollToItem(0) }
    val stack = YomuTheme.stack
    val gutter = if (onBack == null) 32.dp else 24.dp

    SettingsSubpage(
        title = "Fonts",
        onBack = onBack,
        contentPadding = 0.dp,
        scrollable = false,
        maxWidth = YomuContentMaxWidth,
        bottomPadding = false,
    ) {
        YomuTextField(
            value = query,
            onValueChange = { query = it },
            label = "Search Google Fonts",
            placeholder = "Search Google Fonts",
            showLabel = false,
            leadingIcon = StackIcons.Search,
            imeAction = ImeAction.Search,
            capitalization = KeyboardCapitalization.Words,
            modifier = Modifier.padding(horizontal = gutter).padding(top = 8.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .yomuPinnedHeaderRule { list.canScrollBackward }
                .horizontalScroll(rememberScrollState())
                .selectableGroup()
                .padding(horizontal = gutter, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FontKindPill("All", kind == null) { kind = null }
            FontKinds.forEach { name -> FontKindPill(if (name == "Sans Serif") "Sans serif" else name, kind == name) { kind = name } }
        }
        if (state.error != null) {
            Text(
                text = state.error,
                style = SettingsCaptionStyle,
                color = stack.danger,
                modifier = Modifier
                    .padding(horizontal = gutter, vertical = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (sections.isEmpty()) {
            if (state.catalog.isEmpty()) return@SettingsSubpage
            YomuEmptyState(
                title = "No fonts match “$trimmed”",
                body = "Check the spelling, or try a shorter name.",
                modifier = Modifier.padding(top = 48.dp).padding(horizontal = gutter).align(Alignment.CenterHorizontally),
            ) {
                YomuButton(
                    text = "Show all fonts",
                    onClick = {
                        query = ""
                        kind = null
                    },
                    emphasis = YomuButtonEmphasis.Secondary,
                )
            }
            return@SettingsSubpage
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(320.dp),
            state = list,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = gutter,
                end = gutter,
                bottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() + 24.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            sections.forEach { section ->
                if (section.title != null) {
                    item(key = section.title, span = { GridItemSpan(maxLineSpan) }, contentType = "heading") {
                        Text(
                            text = section.title,
                            style = StackType.Section,
                            color = stack.ink,
                            modifier = Modifier.padding(top = 24.dp, bottom = 4.dp).semantics { heading() },
                        )
                    }
                }
                items(section.fonts, key = { it.family }, contentType = { "font" }) { font ->
                    FontRow(
                        font = font,
                        installedPath = installedFonts[font.family],
                        downloading = font.family in state.downloadingFonts,
                        faces = faces,
                        scrolling = { list.isScrollInProgress },
                        preview = preview,
                        onInstall = { onInstall(font.family) },
                        onRemove = { removing = font.family },
                    )
                }
            }
        }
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

/** Each font once: yours, then the ones good for books, then the rest. A search or a [kind] lists what it finds, the closest names first. */
private fun fontSections(query: String, kind: String?, state: FontLibraryUiState): List<FontSection> {
    if (query.isNotEmpty() || kind != null) {
        val found = state.catalog
            .distinctBy { it.family.lowercase() }
            .filter { (kind == null || it.category == kind) && it.family.contains(query, ignoreCase = true) }
            .sortedWith(
                compareByDescending<CuratedFont> { it.family.startsWith(query, true) }
                    .thenByDescending { it.family.contains(" $query", true) }
                    .thenBy { it.family },
            )
        return if (found.isEmpty()) emptyList() else listOf(FontSection(null, found))
    }
    val kinds = state.catalog.associate { it.family to it.category }
    val yours = state.installedFonts.map { CuratedFont(it.family, kinds[it.family].orEmpty()) }.distinctBy { it.family.lowercase() }
    val shown = yours.mapTo(HashSet()) { it.family.lowercase() }
    // The app's own fonts are in the reader already: nothing to get.
    val builtIn = ReaderFont.entries.filter { it.purpose != null }
    val offered = { font: CuratedFont -> builtIn.none { it.isAlso(font.family) } && shown.add(font.family.lowercase()) }
    val good = CURATED_GOOGLE_FONTS.filter(offered)
    return listOf(
        FontSection("Yours", yours),
        FontSection("Good for books", good),
        FontSection("All fonts", state.catalog.filter(offered).sortedBy { it.family }),
    ).filter { it.fonts.isNotEmpty() }
}

/** A kind of font to look through; the chosen one is filled. */
@Composable
private fun FontKindPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val fill by animateColorAsState(if (selected) stack.ink else stack.raised, fade, label = "kindFill")
    val ink by animateColorAsState(if (selected) stack.onInk else stack.ink, fade, label = "kindInk")
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .yomuPressable(onClick = onClick, role = Role.RadioButton, shape = CircleShape, pressOutset = 0.dp)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.heightIn(min = 38.dp).background(fill, CircleShape).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(label, style = StackType.ButtonSmall, color = ink, maxLines = 1)
        }
    }
}

private enum class FontRowState(val spoken: String) {
    Available("Tap to download"),
    Downloading("Downloading"),
    Installed("Installed. Tap to remove"),
}

private enum class SampleState { Waiting, Loading, Shown, Missing }

/** One font: the sample line in its own face over its name. A tap adds it; once here, a tap offers to remove it. */
@Composable
private fun FontRow(
    font: CuratedFont,
    installedPath: String?,
    downloading: Boolean,
    faces: MutableMap<String, FontFamily>,
    scrolling: () -> Boolean,
    preview: suspend (String) -> File?,
    onInstall: () -> Unit,
    onRemove: () -> Unit,
) {
    val stack = YomuTheme.stack
    val status = when {
        downloading -> FontRowState.Downloading
        installedPath != null -> FontRowState.Installed
        else -> FontRowState.Available
    }
    val face = faces[font.family]
    var missing by remember(font.family) { mutableStateOf(false) }
    // One already on the device is there in a moment: only a real wait shows a placeholder.
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(PlaceholderAfterMillis)
        slow = true
    }
    LaunchedEffect(font.family, installedPath) {
        if (face != null) return@LaunchedEffect
        // Only what is on screen once the list rests, or the typing does, is worth fetching.
        if (installedPath == null) {
            delay(120)
            snapshotFlow(scrolling).first { !it }
        }
        for (attempt in 0 until SampleAttempts) {
            if (attempt > 0) delay(SampleRetryMillis * attempt)
            val file = installedPath?.let(::File)?.takeIf { it.exists() } ?: preview(font.family)
            val loaded = withContext(Dispatchers.IO) {
                file?.let { runCatching { FontFamily(Typeface.createFromFile(it)) }.getOrNull() }
            }
            if (loaded != null) {
                faces[font.family] = loaded
                missing = false
                return@LaunchedEffect
            }
            missing = true
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .yomuPressable(
                onClick = {
                    when (status) {
                        FontRowState.Available -> onInstall()
                        FontRowState.Installed -> onRemove()
                        FontRowState.Downloading -> Unit
                    }
                },
                shape = FontRowShape,
                pressOutset = 8.dp,
            )
            .semantics(mergeDescendants = true) { stateDescription = status.spoken }
            .drawBehind { drawLine(stack.rule, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
            .padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Crossfade(
                targetState = when {
                    face != null -> SampleState.Shown
                    missing -> SampleState.Missing
                    slow -> SampleState.Loading
                    else -> SampleState.Waiting
                },
                modifier = Modifier.fillMaxWidth().height(with(LocalDensity.current) { SampleLine.toDp() }),
                animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "sample",
            ) { shown ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                    when (shown) {
                        // Fonts draw above and below their line as they please: the box, not the text, sets the row's height.
                        SampleState.Shown -> Text(
                            text = FONT_SAMPLE,
                            style = TextStyle(fontFamily = face, fontSize = 23.sp),
                            color = stack.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.wrapContentHeight(unbounded = true).clearAndSetSemantics { },
                        )

                        SampleState.Waiting -> Unit

                        SampleState.Loading -> Box(Modifier.size(width = 200.dp, height = 16.dp).background(stack.raised, RoundedCornerShape(8.dp)))

                        SampleState.Missing -> Text("Couldn’t show this one", style = StackType.Body, color = stack.faint)
                    }
                }
            }
            Text(
                text = font.family,
                style = StackType.Value,
                color = stack.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Box(Modifier.padding(start = 16.dp).size(24.dp), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = status,
                transitionSpec = { yomuPopupEnter() togetherWith yomuPopupExit() },
                contentAlignment = Alignment.Center,
                label = "status",
            ) { shown ->
                when (shown) {
                    FontRowState.Available -> Icon(StackIcons.Download, contentDescription = null, tint = stack.muted, modifier = Modifier.size(22.dp))
                    FontRowState.Downloading -> CircularProgressIndicator(Modifier.size(20.dp), color = stack.ink, strokeWidth = 2.dp, trackColor = stack.track)
                    FontRowState.Installed -> Icon(StackIcons.Check, contentDescription = null, tint = stack.ink, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

private val FontRowShape = RoundedCornerShape(12.dp)

/** The sample's room, the same for every font. */
private val SampleLine = 34.sp
private const val SampleAttempts = 3
private const val PlaceholderAfterMillis = 250L
private const val SampleRetryMillis = 2_000L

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

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun FontLibraryLightPreview() = FontLibraryPreview(YomuThemeMode.Light)

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun FontLibraryDarkPreview() = FontLibraryPreview(YomuThemeMode.Dark)
