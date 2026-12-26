package com.itexpert120.yomu.feature.reader

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuConnectedChoiceGroup
import com.itexpert120.yomu.core.designsystem.YomuSettingList
import com.itexpert120.yomu.core.designsystem.YomuSettingPosition
import com.itexpert120.yomu.core.designsystem.YomuSettingRow
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuTogglePill
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.core.model.CustomReaderTheme
import com.itexpert120.yomu.core.model.ReaderFont
import com.itexpert120.yomu.core.model.ReaderLayout
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.model.ReaderTextAlign
import com.itexpert120.yomu.core.model.ReaderThemeMode
import java.io.File
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontFamily as ComposeFontFamily

/*
 * The display menu shared by the in-reader Display sheet and the Reading defaults screen, so the two
 * can't drift. The first level holds what is changed often (text size, page theme, font and, in the
 * reader, brightness); the rest sits a level down on three pages of large rows and sliders.
 */

/** Height of the segmented choices and the theme editor's controls. */
internal val ReaderControlHeight = 48.dp

/** The display menu's levels: the first, and the pages behind its rows. */
internal enum class ReaderDisplayPage(val title: String) {
    Main("Display"),
    Layout("Layout & spacing"),
    Footer("Footer"),
    Screen("Page turns & screen"),
}

/**
 * One level of the display menu. [brightness] (first level) and [extraDim] (Page turns & screen) are
 * the in-reader sheet's light controls, which the app-wide defaults don't have. [gutter] is the
 * surface's side padding: the menu pads itself so the font tiles can scroll edge to edge.
 */
@Composable
internal fun ReaderDisplayMenu(
    page: ReaderDisplayPage,
    onOpenPage: (ReaderDisplayPage) -> Unit,
    settings: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    customThemes: List<CustomReaderTheme>,
    customFonts: List<CustomFontRef>,
    onOpenCustomTheme: () -> Unit,
    onApplyCustomTheme: (CustomReaderTheme) -> Unit,
    onGetFonts: () -> Unit,
    gutter: Dp,
    modifier: Modifier = Modifier,
    brightness: (@Composable () -> Unit)? = null,
    extraDim: (@Composable () -> Unit)? = null,
) {
    val side = Modifier.fillMaxWidth().padding(horizontal = gutter)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(YomuTheme.space.md)) {
        when (page) {
            ReaderDisplayPage.Main -> {
                ReaderTextSizeControl(settings, onUpdateSettings, side)
                Column(side, verticalArrangement = Arrangement.spacedBy(YomuTheme.space.sm)) {
                    ReaderThemeRow(settings, onUpdateSettings)
                    if (settings.theme == ReaderThemeMode.Custom) {
                        ReaderCustomThemes(settings, customThemes, onOpenCustomTheme, onApplyCustomTheme)
                    }
                }
                ReaderFontPicker(settings, onUpdateSettings, customFonts, onGetFonts, gutter)
                if (brightness != null) Box(side) { brightness() }
                ReaderDisplayPageRows(settings, onOpenPage, side)
            }

            ReaderDisplayPage.Layout -> Column(side, verticalArrangement = Arrangement.spacedBy(YomuTheme.space.md)) {
                ReaderLayoutChoice(settings, onUpdateSettings)
                ReaderAlignmentChoice(settings, onUpdateSettings)
                ReaderSpacingSliders(settings, onUpdateSettings)
            }

            ReaderDisplayPage.Footer -> ReaderRowsColumn(gutter) { ReaderFooterToggles(settings, onUpdateSettings) }

            ReaderDisplayPage.Screen -> {
                if (extraDim != null) Box(side) { extraDim() }
                ReaderRowsColumn(gutter) { ReaderScreenToggles(settings, onUpdateSettings) }
            }
        }
    }
}

/** Setting rows pad themselves by 16dp, so their column sits that much outside the gutter. */
@Composable
private fun ReaderRowsColumn(gutter: Dp, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = (gutter - 16.dp).coerceAtLeast(0.dp))) { content() }
}

/** The ways to the second level, each saying what it is set to now. */
@Composable
private fun ReaderDisplayPageRows(
    settings: ReaderSettings,
    onOpenPage: (ReaderDisplayPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    val rows = listOf(
        ReaderDisplayPage.Layout to "${settings.layoutSummary()} · ${if (settings.textAlign == ReaderTextAlign.Default) "Auto align" else settings.textAlign.label}",
        ReaderDisplayPage.Footer to if (settings.showFooter) "Shown" else "Hidden",
        ReaderDisplayPage.Screen to if (settings.immersiveChrome) "Immersive" else "Top bar stays",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(stack.raised),
    ) {
        rows.forEachIndexed { index, (page, value) ->
            if (index > 0) ReaderRule(Modifier.padding(horizontal = 16.dp), color = stack.rule)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .yomuPressable(onClick = { onOpenPage(page) }, role = Role.Button, shape = RoundedCornerShape(20.dp))
                    .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(page.title, color = stack.ink, style = StackType.Body)
                    Text(value, color = stack.muted, style = StackType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(StackIcons.KeyboardArrowRight, contentDescription = null, tint = stack.muted)
            }
        }
    }
}

private fun ReaderSettings.layoutSummary(): String = when {
    layoutFollowsScreen -> "Auto layout"
    layout == ReaderLayout.Scroll -> "Scroll"
    else -> "Pages"
}

// region Theme

/** Stack's names for the page themes; the stored enum keeps its original names. */
internal val ReaderThemeMode.displayName: String
    get() = when (this) {
        ReaderThemeMode.Light -> "Paper"
        ReaderThemeMode.Sepia -> "Sepia"
        ReaderThemeMode.Dark -> "Night"
        ReaderThemeMode.Black -> "Black"
        ReaderThemeMode.Custom -> "Custom"
    }

/** Page themes in the order Stack presents them: light to dark, then Custom. */
internal val ReaderThemeOrder = listOf(
    ReaderThemeMode.Light,
    ReaderThemeMode.Sepia,
    ReaderThemeMode.Dark,
    ReaderThemeMode.Black,
    ReaderThemeMode.Custom,
)

/**
 * The page themes as tiles: each is a small page ("Aa" in the reading serif over the theme's name)
 * in its own colours; the current one wears a 2dp ink outline. Custom shows a palette glyph on a
 * dashed outline until it is chosen.
 */
@Composable
internal fun ReaderThemeRow(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    val stack = YomuTheme.stack
    val serif = rememberReadingSerif()
    val tileShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
    ) {
        ReaderThemeOrder.forEach { mode ->
            val palette = settings.copy(theme = mode)
            val selected = settings.theme == mode
            val custom = mode == ReaderThemeMode.Custom
            val background = if (custom && !selected) stack.sheet else Color(palette.backgroundArgb)
            val content = if (custom && !selected) stack.body else Color(palette.textArgb)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 72.dp)
                    .clip(tileShape)
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onUpdateSettings(palette) },
                    )
                    .then(
                        // The chosen tile: an ink ring with a sheet-coloured gap, so the choice
                        // also shows on Night, Black and a dark Custom page.
                        if (selected) {
                            Modifier
                                .border(2.dp, stack.ink, tileShape)
                                .padding(3.dp)
                                .clip(SelectedTileInnerShape)
                        } else {
                            Modifier
                        },
                    )
                    .background(background)
                    .then(
                        when {
                            selected -> Modifier
                            custom -> Modifier.readerDashedBorder(stack.track, 14.dp)
                            else -> Modifier.border(1.5.dp, stack.track, tileShape)
                        },
                    )
                    .padding(vertical = if (selected) YomuTheme.space.xs - 3.dp else YomuTheme.space.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                if (custom) {
                    Icon(StackIcons.Palette, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
                } else {
                    Text("Aa", color = content, style = StackType.Body.copy(fontFamily = serif, fontSize = 20.sp, lineHeight = 24.sp))
                }
                Text(
                    text = mode.displayName,
                    color = content,
                    style = StackType.Caption.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

private val SelectedTileInnerShape = RoundedCornerShape(11.dp)

/** The Custom theme's saved palettes as chips, then the way into the theme editor. */
@Composable
internal fun ReaderCustomThemes(
    settings: ReaderSettings,
    customThemes: List<CustomReaderTheme>,
    onOpenCustomTheme: () -> Unit,
    onApplyCustomTheme: (CustomReaderTheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xs)) {
        if (customThemes.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
                verticalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
            ) {
                customThemes.forEach { theme ->
                    SavedThemeChip(
                        theme = theme,
                        selected = settings.customBackground == theme.background && settings.customText == theme.text,
                        onApply = { onApplyCustomTheme(theme) },
                    )
                }
            }
        }
        ReaderPillButton(
            text = "Customise theme",
            onClick = onOpenCustomTheme,
            style = ReaderPillStyle.Secondary,
            icon = StackIcons.Palette,
            height = ReaderControlHeight,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// endregion

// region Font and size

/**
 * The reading fonts as preset tiles, each showing "Aa" in its own face over its name, ending in "Get
 * fonts" (the font library). One row that scrolls sideways, edge to edge; it opens on the chosen one.
 */
@Composable
internal fun ReaderFontPicker(
    settings: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    customFonts: List<CustomFontRef>,
    onGetFonts: () -> Unit,
    gutter: Dp,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = remember(settings.font, settings.customFont, customFonts) {
        settings.customFont?.let { chosen -> ReaderFont.entries.size + customFonts.indexOfFirst { it.family == chosen.family }.coerceAtLeast(0) }
            ?: ReaderFont.entries.indexOf(settings.font)
    }
    val rowState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 1).coerceAtLeast(0))
    LazyRow(
        state = rowState,
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        contentPadding = PaddingValues(horizontal = gutter),
        horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
    ) {
        items(ReaderFont.entries) { font ->
            val assets = LocalContext.current.assets
            val family = remember(font) { ComposeFontFamily(Font(path = "fonts/${font.name}-Regular.ttf", assetManager = assets)) }
            FontTile(
                name = font.displayName,
                family = family,
                selected = settings.customFont == null && settings.font == font,
                onClick = { onUpdateSettings(settings.copy(font = font, customFont = null)) },
            )
        }
        items(customFonts) { custom ->
            val family = remember(custom.regularPath) {
                runCatching { ComposeFontFamily(Font(file = File(custom.regularPath))) }.getOrNull()
            }
            FontTile(
                name = custom.family,
                family = family,
                selected = settings.customFont?.family == custom.family,
                onClick = { onUpdateSettings(settings.copy(customFont = custom)) },
            )
        }
        item { GetFontsTile(onClick = onGetFonts) }
    }
}

private val FontTileWidth = 80.dp
private val FontTileHeight = 76.dp
private val FontTileShape = RoundedCornerShape(16.dp)

@Composable
private fun FontTile(name: String, family: ComposeFontFamily?, selected: Boolean, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Column(
        modifier = Modifier
            .size(FontTileWidth, FontTileHeight)
            .clip(FontTileShape)
            .background(stack.raised)
            .then(if (selected) Modifier.border(2.dp, stack.ink, FontTileShape) else Modifier)
            .yomuPressable(onClick = onClick, role = Role.RadioButton, shape = FontTileShape)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Aa",
            color = stack.ink,
            style = StackType.Body.copy(fontFamily = family ?: StackType.Body.fontFamily, fontSize = 24.sp, lineHeight = 30.sp),
        )
        Text(
            text = name,
            color = if (selected) stack.ink else stack.muted,
            style = StackType.Caption.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "+ Get fonts": the font library, right at the end of the font row. */
@Composable
private fun GetFontsTile(onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Column(
        modifier = Modifier
            .size(FontTileWidth, FontTileHeight)
            .readerDashedBorder(stack.track, 16.dp)
            .clip(FontTileShape)
            .yomuPressable(onClick = onClick, role = Role.Button, shape = FontTileShape),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(StackIcons.Add, contentDescription = null, tint = stack.ink)
        Text("Get fonts", color = stack.muted, style = StackType.Caption, maxLines = 1)
    }
}

/**
 * Text size: a small A and a big A, each half a large button, with the size between them (5% steps).
 * The size rolls the way it moved, so every tap is seen; tapping it returns to 100%.
 */
@Composable
internal fun ReaderTextSizeControl(
    settings: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    val haptics = LocalHapticFeedback.current
    val min = ReaderSettings.MIN_FONT_SCALE
    val max = ReaderSettings.MAX_FONT_SCALE
    val step = ReaderSettings.FONT_SCALE_STEP
    val scale = settings.fontScale
    fun set(value: Float) {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        onUpdateSettings(settings.copy(fontScale = (round(value / step) * step).coerceIn(min, max)))
    }
    val customised = scale != ReaderSettings.DEFAULT_FONT_SCALE
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(TextSizeHeight),
        horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextSizeButton(18.sp, "Smaller text", scale > min + 0.001f, Modifier.weight(1f)) { set(scale - step) }
        Box(
            modifier = Modifier
                .width(68.dp)
                .height(TextSizeHeight)
                .clip(TextSizeShape)
                .then(
                    if (customised) {
                        Modifier.yomuPressable(onClick = { set(ReaderSettings.DEFAULT_FONT_SCALE) }, shape = TextSizeShape)
                    } else {
                        Modifier
                    },
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = "Text size"
                    val percent = "${(scale * 100).roundToInt()}%"
                    stateDescription = if (customised) "$percent. Tap to reset" else percent
                    liveRegion = LiveRegionMode.Polite
                },
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = (scale * 100).roundToInt(),
                transitionSpec = {
                    val up = if (targetState > initialState) 1 else -1
                    (slideInVertically { up * it } + fadeIn()) togetherWith (slideOutVertically { -up * it } + fadeOut())
                },
                label = "textSize",
            ) { percent ->
                Text(
                    text = "$percent%",
                    color = if (customised) stack.ink else stack.muted,
                    style = StackType.Heading.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                )
            }
        }
        TextSizeButton(30.sp, "Larger text", scale < max - 0.001f, Modifier.weight(1f)) { set(scale + step) }
    }
}

private val TextSizeHeight = 64.dp
private val TextSizeShape = RoundedCornerShape(20.dp)

@Composable
private fun TextSizeButton(
    size: TextUnit,
    description: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val stack = YomuTheme.stack
    val serif = rememberReadingSerif()
    Box(
        modifier = modifier
            .height(TextSizeHeight)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .clip(TextSizeShape)
            .background(stack.raised)
            .yomuPressable(onClick = onClick, enabled = enabled, shape = TextSizeShape)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                if (enabled) {
                    onClick {
                        onClick()
                        true
                    }
                } else {
                    disabled()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("A", color = stack.ink, style = StackType.Body.copy(fontFamily = serif, fontSize = size, lineHeight = size * 1.2f))
    }
}

// endregion

// region Page

/** A control under its name, with anything that belongs beside the name ([trailing]) at the end. */
@Composable
internal fun ReaderSettingBlock(
    label: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(YomuTheme.space.xs),
        ) {
            Text(label, color = YomuTheme.stack.body, style = StackType.BodySmall, modifier = Modifier.weight(1f))
            trailing?.invoke(this)
        }
        content()
    }
}

@Composable
private fun ReaderLayoutChoice(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    ReaderSettingBlock("Layout") {
        YomuConnectedChoiceGroup(
            options = LayoutChoice.entries,
            selected = if (settings.layoutFollowsScreen) LayoutChoice.Auto else LayoutChoice.of(settings.layout),
            label = { it.name },
            onSelect = { choice ->
                onUpdateSettings(
                    when (choice) {
                        LayoutChoice.Auto -> settings.copy(layoutFollowsScreen = true)
                        LayoutChoice.Scroll -> settings.copy(layoutFollowsScreen = false, layout = ReaderLayout.Scroll)
                        LayoutChoice.Paged -> settings.copy(layoutFollowsScreen = false, layout = ReaderLayout.Paged)
                    },
                )
            },
            height = ReaderControlHeight,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

@Composable
private fun ReaderAlignmentChoice(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    ReaderSettingBlock("Alignment") {
        YomuConnectedChoiceGroup(
            options = ReaderTextAlign.entries,
            selected = settings.textAlign,
            label = { it.label },
            onSelect = { onUpdateSettings(settings.copy(textAlign = it)) },
            height = ReaderControlHeight,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
    }
}

@Composable
private fun ReaderSpacingSliders(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    SpacingSlider(
        label = "Line spacing",
        kind = SpacingGlyph.Lines,
        value = settings.lineHeight,
        min = ReaderSettings.MIN_LINE_HEIGHT,
        max = ReaderSettings.MAX_LINE_HEIGHT,
        default = ReaderSettings.DEFAULT_LINE_HEIGHT,
        step = 0.1f,
        format = { formatSpacing(it) },
        onChange = { onUpdateSettings(settings.copy(lineHeight = it)) },
    )
    SpacingSlider(
        label = "Margins",
        kind = SpacingGlyph.Margins,
        value = settings.pageMargins,
        min = ReaderSettings.MIN_PAGE_MARGINS,
        max = ReaderSettings.MAX_PAGE_MARGINS,
        default = ReaderSettings.DEFAULT_PAGE_MARGINS,
        step = 0.25f,
        format = { "${formatSpacing(it)}×" },
        onChange = { onUpdateSettings(settings.copy(pageMargins = it)) },
    )
    SpacingSlider(
        label = "Paragraph spacing",
        kind = SpacingGlyph.Paragraphs,
        value = settings.paragraphSpacing,
        min = ReaderSettings.MIN_PARAGRAPH_SPACING,
        max = ReaderSettings.MAX_PARAGRAPH_SPACING,
        default = ReaderSettings.DEFAULT_PARAGRAPH_SPACING,
        step = 0.25f,
        format = { "${formatSpacing(it)} em" },
        onChange = { onUpdateSettings(settings.copy(paragraphSpacing = it)) },
    )
}

/** "1.5", "1.25", "0" — at most two decimals, no trailing zeros. */
internal fun formatSpacing(value: Float): String = String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

/** The setting a slider [fraction] of the way from [min] to [max] stands for, on the [step] grid. */
internal fun steppedValue(fraction: Float, min: Float, max: Float, step: Float): Float = (round((min + fraction * (max - min)) / step) * step).coerceIn(min, max)

/**
 * A spacing setting as a slider, with its value and a small drawing that follow the finger; the page
 * takes the value on release. "Auto" leaves it to the book and is lit while nothing is set.
 */
@Composable
private fun SpacingSlider(
    label: String,
    kind: SpacingGlyph,
    value: Float?,
    min: Float,
    max: Float,
    default: Float,
    step: Float,
    format: (Float) -> String,
    onChange: (Float?) -> Unit,
) {
    val stack = YomuTheme.stack
    val haptics = LocalHapticFeedback.current
    var preview by remember { mutableStateOf<Float?>(null) }
    val shown = preview ?: value ?: default
    val fraction = ((shown - min) / (max - min)).coerceIn(0f, 1f)
    ReaderSettingBlock(
        label = label,
        trailing = {
            Text(
                text = if (value == null && preview == null) "" else format(shown),
                color = stack.ink,
                style = StackType.Label.copy(fontFeatureSettings = "tnum"),
            )
            ReaderChip(
                label = "Auto",
                selected = value == null && preview == null,
                onClick = { onChange(null) },
                showCheck = true,
                modifier = Modifier.semantics { contentDescription = "Automatic ${label.lowercase()}" },
            )
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SpacingDrawing(kind, fraction)
            ReaderChromeSlider(
                fraction = ((value ?: default) - min) / (max - min),
                onSeek = {
                    preview = null
                    onChange(steppedValue(it, min, max, step))
                },
                onDrag = {
                    val next = steppedValue(it, min, max, step)
                    if (next != preview) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    preview = next
                },
                onDragEnd = { preview = null },
                fill = stack.ink,
                track = stack.track,
                contentDescription = label,
                stateDescription = if (value == null) "Automatic" else format(value),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

internal enum class SpacingGlyph { Lines, Margins, Paragraphs }

/** A 24dp drawing of a spacing setting at [amount] (0 = its minimum, 1 = its maximum). */
@Composable
private fun SpacingDrawing(kind: SpacingGlyph, amount: Float) {
    val color = YomuTheme.stack.muted
    Box(
        Modifier
            .size(24.dp)
            .drawBehind {
                val bar = 2.dp.toPx()
                val r = CornerRadius(bar / 2)
                fun line(x: Float, y: Float, w: Float) = drawRoundRect(color, Offset(x, y - bar / 2), Size(w, bar), r)
                when (kind) {
                    SpacingGlyph.Lines -> {
                        val gap = (3f + 5f * amount).dp.toPx()
                        val mid = size.height / 2
                        for (i in -1..1) line(2.dp.toPx(), mid + i * gap, size.width - 4.dp.toPx())
                    }

                    SpacingGlyph.Margins -> {
                        val stroke = 1.5.dp.toPx()
                        val page = Size(size.width - 6.dp.toPx(), size.height - 2.dp.toPx())
                        val origin = Offset(3.dp.toPx(), 1.dp.toPx())
                        drawRoundRect(color, origin, page, CornerRadius(3.dp.toPx()), style = Stroke(stroke))
                        val inset = (2.5f + 4f * amount).dp.toPx()
                        val width = page.width - inset * 2
                        for (i in 0..3) line(origin.x + inset, origin.y + 6.dp.toPx() + i * 4.dp.toPx(), width)
                    }

                    SpacingGlyph.Paragraphs -> {
                        val gap = (2f + 6f * amount).dp.toPx()
                        val block = 3.5.dp.toPx()
                        val top = (size.height - (block * 2 + gap) * 1f - block) / 2
                        val w = size.width - 4.dp.toPx()
                        line(2.dp.toPx(), top, w)
                        line(2.dp.toPx(), top + block, w * 0.6f)
                        line(2.dp.toPx(), top + block + gap + block, w)
                        line(2.dp.toPx(), top + block + gap + block * 2, w * 0.6f)
                    }
                }
            },
    )
}

/** Layout as offered: Auto (scroll on an upright phone, paged elsewhere), or a fixed one. */
private enum class LayoutChoice {
    Auto,
    Scroll,
    Paged,
    ;

    companion object {
        fun of(layout: ReaderLayout): LayoutChoice = if (layout == ReaderLayout.Scroll) Scroll else Paged
    }
}

// endregion

// region On the page

/** The toggle rows' icons. */
private object ChromeIcons {
    val Footer = StackIcons.CallToAction
    val Battery = StackIcons.BatteryFull
    val Clock = StackIcons.Schedule
    val Progress = StackIcons.Percent
    val ChapterLeft = StackIcons.HourglassBottom
    val PageNumber = StackIcons.Book
    val TimeLeft = StackIcons.HourglassEmpty
    val BookTimeLeft = StackIcons.AutoStories
    val KeepOn = StackIcons.Lightbulb
    val Scrollbar = StackIcons.Height
    val Immersive = StackIcons.Fullscreen
    val TwoPages = StackIcons.MenuBook
    val PageCurl = StackIcons.AutoStories
    val AdaptPictures = StackIcons.Image
    val TapTurn = StackIcons.TouchApp
}

@Composable
private fun ChromeRowIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null)
}

/** The footer and the items in it. */
@Composable
private fun ReaderFooterToggles(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    YomuSettingList {
        YomuSettingRow(
            title = "Show footer",
            position = YomuSettingPosition.First,
            leadingContent = { ChromeRowIcon(ChromeIcons.Footer) },
        ) {
            YomuTogglePill(
                checked = settings.showFooter,
                onCheckedChange = { onUpdateSettings(settings.copy(showFooter = it)) },
            )
        }
        // The per-item toggles stay visible but disable when the footer is off, so the layout doesn't
        // jump and it's clear what the footer would contain.
        // Immersive mode only reveals the footer alongside the system status bar, which already shows
        // battery and time, so those two items can never appear there and their toggles go away.
        AnimatedVisibility(
            visible = !settings.immersiveChrome,
            enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
        ) {
            YomuSettingList {
                YomuSettingRow(
                    title = "Battery",
                    position = YomuSettingPosition.Middle,
                    enabled = settings.showFooter,
                    leadingContent = { ChromeRowIcon(ChromeIcons.Battery) },
                ) {
                    YomuTogglePill(
                        checked = settings.footerShowBattery,
                        onCheckedChange = { onUpdateSettings(settings.copy(footerShowBattery = it)) },
                        enabled = settings.showFooter,
                    )
                }
                YomuSettingRow(
                    title = "Clock",
                    position = YomuSettingPosition.Middle,
                    enabled = settings.showFooter,
                    leadingContent = { ChromeRowIcon(ChromeIcons.Clock) },
                ) {
                    YomuTogglePill(
                        checked = settings.footerShowClock,
                        onCheckedChange = { onUpdateSettings(settings.copy(footerShowClock = it)) },
                        enabled = settings.showFooter,
                    )
                }
            }
        }
        YomuSettingRow(
            title = "Reading progress",
            position = YomuSettingPosition.Middle,
            enabled = settings.showFooter,
            leadingContent = { ChromeRowIcon(ChromeIcons.Progress) },
        ) {
            YomuTogglePill(
                checked = settings.footerShowProgress,
                onCheckedChange = { onUpdateSettings(settings.copy(footerShowProgress = it)) },
                enabled = settings.showFooter,
            )
        }
        YomuSettingRow(
            title = "Chapter remaining",
            position = YomuSettingPosition.Middle,
            enabled = settings.showFooter,
            leadingContent = { ChromeRowIcon(ChromeIcons.ChapterLeft) },
        ) {
            YomuTogglePill(
                checked = settings.footerShowPagesLeft,
                onCheckedChange = { onUpdateSettings(settings.copy(footerShowPagesLeft = it)) },
                enabled = settings.showFooter,
            )
        }
        YomuSettingRow(
            title = "Page number",
            subtitle = "For books with printed page numbers",
            position = YomuSettingPosition.Middle,
            enabled = settings.showFooter,
            leadingContent = { ChromeRowIcon(ChromeIcons.PageNumber) },
        ) {
            YomuTogglePill(
                checked = settings.footerShowPageNumber,
                onCheckedChange = { onUpdateSettings(settings.copy(footerShowPageNumber = it)) },
                enabled = settings.showFooter,
            )
        }
        YomuSettingRow(
            title = "Time left in chapter",
            position = YomuSettingPosition.Middle,
            enabled = settings.showFooter,
            leadingContent = { ChromeRowIcon(ChromeIcons.TimeLeft) },
        ) {
            YomuTogglePill(
                checked = settings.footerShowTimeLeft,
                onCheckedChange = { onUpdateSettings(settings.copy(footerShowTimeLeft = it)) },
                enabled = settings.showFooter,
            )
        }
        YomuSettingRow(
            title = "Time left in book",
            position = YomuSettingPosition.Last,
            enabled = settings.showFooter,
            leadingContent = { ChromeRowIcon(ChromeIcons.BookTimeLeft) },
        ) {
            YomuTogglePill(
                checked = settings.footerShowBookTimeLeft,
                onCheckedChange = { onUpdateSettings(settings.copy(footerShowBookTimeLeft = it)) },
                enabled = settings.showFooter,
            )
        }
    }
}

/** How pages turn and what the screen does while reading. */
@Composable
private fun ReaderScreenToggles(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    YomuSettingList {
        YomuSettingRow(
            title = "Keep screen on",
            position = YomuSettingPosition.First,
            leadingContent = { ChromeRowIcon(ChromeIcons.KeepOn) },
        ) {
            YomuTogglePill(
                checked = settings.keepScreenOn,
                onCheckedChange = { onUpdateSettings(settings.copy(keepScreenOn = it)) },
            )
        }
        // The scrollbar only exists in scroll mode (a native WebView scroll), so disable the row in paged.
        YomuSettingRow(
            title = "Show scrollbar",
            position = YomuSettingPosition.Middle,
            enabled = settings.layout == ReaderLayout.Scroll,
            leadingContent = { ChromeRowIcon(ChromeIcons.Scrollbar) },
        ) {
            YomuTogglePill(
                checked = settings.showScrollbar,
                onCheckedChange = { onUpdateSettings(settings.copy(showScrollbar = it)) },
                enabled = settings.layout == ReaderLayout.Scroll,
            )
        }
        // Paged only: a tap on the page's outer thirds turns it; off, any tap shows the controls.
        YomuSettingRow(
            title = "Tap the edges to turn pages",
            position = YomuSettingPosition.Middle,
            enabled = settings.layout == ReaderLayout.Paged,
            leadingContent = { ChromeRowIcon(ChromeIcons.TapTurn) },
        ) {
            YomuTogglePill(
                checked = settings.tapNavigation,
                onCheckedChange = { onUpdateSettings(settings.copy(tapNavigation = it)) },
                enabled = settings.layout == ReaderLayout.Paged,
            )
        }
        // Spreads only exist in paged mode, on a landscape window wide enough for two pages.
        YomuSettingRow(
            title = "Two pages in landscape",
            position = YomuSettingPosition.Middle,
            enabled = settings.layout == ReaderLayout.Paged,
            leadingContent = { ChromeRowIcon(ChromeIcons.TwoPages) },
        ) {
            YomuTogglePill(
                checked = settings.twoPageSpread,
                onCheckedChange = { onUpdateSettings(settings.copy(twoPageSpread = it)) },
                enabled = settings.layout == ReaderLayout.Paged,
            )
        }
        // Paged turns: a paper page curling under the finger, or a slide (Auto: curl on a tablet).
        val curlEnabled = settings.layout == ReaderLayout.Paged && Build.VERSION.SDK_INT >= ReaderSettings.PAGE_CURL_MIN_SDK
        YomuSettingRow(
            title = "Curl pages like paper",
            position = YomuSettingPosition.Middle,
            subtitle = if (Build.VERSION.SDK_INT < ReaderSettings.PAGE_CURL_MIN_SDK) "Needs Android 13 or later" else "Off: pages slide",
            enabled = curlEnabled,
            leadingContent = { ChromeRowIcon(ChromeIcons.PageCurl) },
        ) {
            YomuTogglePill(
                checked = curlEnabled && settings.curlsPages(largeScreen()),
                onCheckedChange = { onUpdateSettings(settings.copy(pageCurl = it)) },
                enabled = curlEnabled,
            )
        }
        // Dark themes only: light line art (ornaments, scene breaks) drawn light on the dark page.
        YomuSettingRow(
            title = "Adapt pictures to dark pages",
            position = YomuSettingPosition.Middle,
            subtitle = "Draw black-on-white ornaments and line art light",
            enabled = !settings.isLightBackground,
            leadingContent = { ChromeRowIcon(ChromeIcons.AdaptPictures) },
        ) {
            YomuTogglePill(
                checked = settings.adaptPictures,
                onCheckedChange = { onUpdateSettings(settings.copy(adaptPictures = it)) },
                enabled = !settings.isLightBackground,
            )
        }
        YomuSettingRow(
            title = "Immersive",
            position = YomuSettingPosition.Last,
            subtitle = "Hide the bars on tap for a full-screen page",
            leadingContent = { ChromeRowIcon(ChromeIcons.Immersive) },
        ) {
            YomuTogglePill(
                checked = settings.immersiveChrome,
                onCheckedChange = { onUpdateSettings(settings.copy(immersiveChrome = it)) },
            )
        }
    }
}

// endregion

/** A tablet or foldable (smallest width ≥ 600dp): where Auto settings take their larger-screen side. */
@Composable
private fun largeScreen(): Boolean = LocalConfiguration.current.smallestScreenWidthDp >= 600
