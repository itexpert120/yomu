package com.itexpert120.yomu.feature.reader

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuConnectedChoiceGroup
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
 * can't drift. The first level is only what is changed often: text size, brightness (in the reader),
 * page theme and font, then one way on, "Customise". Everything behind it is plain rows on the sheet
 * with a hairline between them: a label at the start, its control at the end, no cards.
 */

/** Height of the segmented choices and the theme editor's controls. */
internal val ReaderControlHeight = 48.dp

/** The display menu's pages; [parent] is where back leads. */
internal enum class ReaderDisplayPage(val title: String, val parent: ReaderDisplayPage?) {
    Main("Display", null),
    Customise("Customise", Main),
    Footer("Footer", Customise),
    Screen("Page turns & screen", Customise),
}

/**
 * One page of the display menu. [brightness] (first level) and [extraDim] (Page turns & screen) are
 * the in-reader sheet's light controls and [onReset] its per-book reset, none of which the app-wide
 * defaults have. [gutter] is the surface's side padding: the menu pads itself so the font names can
 * scroll edge to edge.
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
    onReset: (() -> Unit)? = null,
) {
    val side = Modifier.fillMaxWidth().padding(horizontal = gutter)
    Column(modifier.fillMaxWidth()) {
        when (page) {
            ReaderDisplayPage.Main -> {
                ReaderTextSizeControl(settings, onUpdateSettings, side)
                if (brightness != null) Box(side.padding(top = YomuTheme.space.xs)) { brightness() }
                ReaderThemeRow(settings, onUpdateSettings, side.padding(top = YomuTheme.space.md))
                if (settings.theme == ReaderThemeMode.Custom) {
                    ReaderCustomThemes(settings, customThemes, onOpenCustomTheme, onApplyCustomTheme, gutter)
                }
                ReaderFontPicker(settings, onUpdateSettings, customFonts, onGetFonts, gutter, Modifier.padding(vertical = YomuTheme.space.sm))
                Column(side) {
                    ReaderRule()
                    ReaderLinkRow(ReaderDisplayPage.Customise.title) { onOpenPage(ReaderDisplayPage.Customise) }
                }
            }

            ReaderDisplayPage.Customise -> ReaderRows(side) {
                row { ReaderLayoutChoice(settings, onUpdateSettings) }
                row { ReaderAlignmentChoice(settings, onUpdateSettings) }
                ReaderSpacing.entries.forEach { spacing -> row { ReaderSpacingRow(spacing, settings, onUpdateSettings) } }
                row { ReaderLinkRow(ReaderDisplayPage.Footer.title) { onOpenPage(ReaderDisplayPage.Footer) } }
                row { ReaderLinkRow(ReaderDisplayPage.Screen.title) { onOpenPage(ReaderDisplayPage.Screen) } }
                if (onReset != null) row { ReaderLinkRow("Reset this book to the defaults", chevron = false, onClick = onReset) }
            }

            ReaderDisplayPage.Footer -> ReaderFooterRows(settings, onUpdateSettings, side)

            ReaderDisplayPage.Screen -> ReaderScreenRows(settings, onUpdateSettings, extraDim, side)
        }
    }
}

// region Rows

private val RowHeight = 56.dp
private val RowPressShape = RoundedCornerShape(12.dp)

/** Past this text size a label and its control no longer share a line. */
private const val StackedFontScale = 1.3f

/** Collects rows so a hairline can go between neighbours and nowhere else. */
private class ReaderRowsScope {
    val rows = mutableListOf<@Composable () -> Unit>()

    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/** Plain rows straight on the sheet, hairlines between them. */
@Composable
private fun ReaderRows(modifier: Modifier = Modifier, build: ReaderRowsScope.() -> Unit) {
    val rows = ReaderRowsScope().apply(build).rows
    Column(modifier) {
        rows.forEachIndexed { index, row ->
            if (index > 0) ReaderRule()
            row()
        }
    }
}

/** A label and its control: side by side, or the control underneath when the text is very large. */
@Composable
private fun ReaderControlRow(label: String, value: String? = null, control: @Composable (Modifier) -> Unit) {
    val stack = YomuTheme.stack
    val name: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Text(label, color = stack.ink, style = StackType.Body)
            if (value != null) Text(value, color = stack.muted, style = StackType.Supporting)
        }
    }
    if (LocalDensity.current.fontScale > StackedFontScale) {
        Column(Modifier.fillMaxWidth().padding(vertical = YomuTheme.space.xs)) {
            name(Modifier.fillMaxWidth())
            control(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = RowHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            name(Modifier.width(88.dp))
            control(Modifier.weight(1f))
        }
    }
}

/** A row that opens a page (with a [chevron]) or does something at once. */
@Composable
private fun ReaderLinkRow(title: String, chevron: Boolean = true, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .yomuPressable(onClick = onClick, role = Role.Button, pressedScale = 1f, shape = RowPressShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = if (chevron) stack.ink else stack.muted, style = StackType.Body, modifier = Modifier.weight(1f))
        // The glyph is narrower than its box: pushed out so it ends on the gutter.
        if (chevron) Icon(StackIcons.KeyboardArrowRight, contentDescription = null, tint = stack.faint, modifier = Modifier.offset(x = 8.dp))
    }
}

/**
 * A switch row, tappable anywhere. When the setting can't apply now, [unavailable] says what it needs
 * in the switch's place.
 */
@Composable
private fun ReaderSwitchRow(title: String, checked: Boolean, unavailable: String? = null, onChange: (Boolean) -> Unit) {
    val stack = YomuTheme.stack
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RowPressShape)
            .toggleable(value = checked, enabled = unavailable == null, role = Role.Switch) {
                haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onChange(it)
            }
            .heightIn(min = RowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = title,
            color = if (unavailable == null) stack.ink else stack.faint,
            style = StackType.Body,
            modifier = Modifier.weight(1f),
        )
        if (unavailable == null) {
            YomuTogglePill(checked = checked, onCheckedChange = onChange, modifier = Modifier.clearAndSetSemantics { })
        } else {
            Text(unavailable, color = stack.faint, style = StackType.Value)
        }
    }
}

/**
 * A setting on a slider: its name, the slider, and [end] (an Auto toggle or the value). [quiet] greys
 * the slider while something else decides the value.
 */
@Composable
internal fun ReaderSliderRow(
    label: String,
    fraction: Float,
    onSeek: (Float) -> Unit,
    stateDescription: String,
    value: String? = null,
    quiet: Boolean = false,
    onDrag: ((Float) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    end: @Composable () -> Unit,
) {
    val stack = YomuTheme.stack
    ReaderControlRow(label, value) { modifier ->
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReaderChromeSlider(
                fraction = fraction,
                onSeek = onSeek,
                onDrag = onDrag,
                onDragEnd = onDragEnd,
                fill = if (quiet) stack.track else stack.ink,
                track = if (quiet) stack.rule else stack.track,
                contentDescription = label,
                stateDescription = stateDescription,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.widthIn(min = ReaderAutoWidth), contentAlignment = Alignment.CenterEnd) { end() }
        }
    }
}

private val ReaderAutoWidth = 56.dp

/** "Auto" at the end of a slider: a soft pill in ink while it decides, plain muted text when not. */
@Composable
internal fun ReaderAutoToggle(on: Boolean, description: String, onChange: (Boolean) -> Unit) {
    val stack = YomuTheme.stack
    Box(
        modifier = Modifier
            .height(48.dp)
            .yomuPressable(onClick = { onChange(!on) }, role = Role.Switch, shape = CircleShape, pressOutset = 0.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                toggleableState = ToggleableState(on)
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 32.dp)
                .widthIn(min = ReaderAutoWidth)
                .clip(CircleShape)
                .background(if (on) stack.raised else Color.Transparent)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Auto", color = if (on) stack.ink else stack.muted, style = StackType.Label, maxLines = 1, softWrap = false)
        }
    }
}

// endregion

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

/** The page themes as discs of their paper, named underneath; the current one wears an ink ring. */
@Composable
internal fun ReaderThemeRow(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
        ReaderThemeOrder.forEach { mode ->
            val palette = settings.copy(theme = mode)
            ReaderSwatch(
                name = mode.displayName,
                background = Color(palette.backgroundArgb),
                content = Color(palette.textArgb),
                selected = settings.theme == mode,
                icon = if (mode == ReaderThemeMode.Custom) StackIcons.Palette else null,
                onClick = { onUpdateSettings(palette) },
            )
        }
    }
}

private val SwatchSize = 48.dp

@Composable
private fun ReaderSwatch(
    name: String,
    background: Color,
    content: Color,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
) {
    val stack = YomuTheme.stack
    // Names keep clear of their neighbours at very large text sizes.
    val nameSize = with(LocalDensity.current) { (12f * fontScale.coerceAtMost(1.4f)).dp.toSp() }
    Column(
        modifier = Modifier
            .width(SwatchSize)
            .yomuPressable(onClick = onClick, role = Role.RadioButton, shape = RowPressShape)
            .semantics(mergeDescendants = true) { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(SwatchSize)
                .then(if (selected) Modifier.border(2.dp, stack.ink, CircleShape).padding(5.dp) else Modifier)
                .clip(CircleShape)
                .background(background)
                .border(1.dp, content.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        }
        Text(
            text = name,
            color = if (selected) stack.ink else stack.muted,
            style = StackType.Caption.copy(fontSize = nameSize, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.wrapContentWidth(unbounded = true).widthIn(max = 68.dp),
        )
    }
}

/** While Custom is on: the saved palettes, and the way into the theme editor. */
@Composable
internal fun ReaderCustomThemes(
    settings: ReaderSettings,
    customThemes: List<CustomReaderTheme>,
    onOpenCustomTheme: () -> Unit,
    onApplyCustomTheme: (CustomReaderTheme) -> Unit,
    gutter: Dp,
) {
    if (customThemes.isNotEmpty()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(top = YomuTheme.space.md).selectableGroup(),
            contentPadding = PaddingValues(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            items(customThemes) { theme ->
                ReaderSwatch(
                    name = theme.name,
                    background = Color(theme.background),
                    content = Color(theme.text),
                    selected = settings.customBackground == theme.background && settings.customText == theme.text,
                    onClick = { onApplyCustomTheme(theme) },
                )
            }
        }
    }
    Box(Modifier.padding(horizontal = gutter).padding(top = YomuTheme.space.xs)) {
        ReaderLinkRow("Edit colours", onClick = onOpenCustomTheme)
    }
}

// endregion

// region Font and size

/**
 * The reading fonts as their names, each set in its own face, the chosen one in ink over the same 2dp
 * line as the app's tabs; then "Get fonts". Scrolls sideways edge to edge and opens on the chosen one.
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
    val stack = YomuTheme.stack
    val selectedIndex = remember(settings.font, settings.customFont, customFonts) {
        settings.customFont?.let { chosen -> ReaderFont.entries.size + customFonts.indexOfFirst { it.family == chosen.family }.coerceAtLeast(0) }
            ?: ReaderFont.entries.indexOf(settings.font)
    }
    val rowState = rememberLazyListState(initialFirstVisibleItemIndex = (selectedIndex - 1).coerceAtLeast(0))
    LazyRow(
        state = rowState,
        modifier = modifier.fillMaxWidth().selectableGroup(),
        contentPadding = PaddingValues(horizontal = gutter),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(ReaderFont.entries) { font ->
            val assets = LocalContext.current.assets
            val family = remember(font) { ComposeFontFamily(Font(path = "fonts/${font.name}-Regular.ttf", assetManager = assets)) }
            ReaderFontName(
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
            ReaderFontName(
                name = custom.family,
                family = family,
                selected = settings.customFont?.family == custom.family,
                onClick = { onUpdateSettings(settings.copy(customFont = custom)) },
            )
        }
        item {
            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .yomuPressable(onClick = onGetFonts, role = Role.Button, shape = RowPressShape),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(StackIcons.Add, contentDescription = null, tint = stack.muted, modifier = Modifier.size(20.dp))
                Text("Get fonts", color = stack.muted, style = StackType.Body, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ReaderFontName(name: String, family: ComposeFontFamily?, selected: Boolean, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    val line = if (selected) stack.ink else Color.Transparent
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 40.dp)
            .yomuPressable(onClick = onClick, role = Role.RadioButton, shape = RowPressShape)
            .semantics(mergeDescendants = true) { this.selected = selected }
            .drawBehind {
                val h = 2.dp.toPx()
                drawRoundRect(line, Offset(0f, size.height - 6.dp.toPx()), Size(size.width, h), CornerRadius(h / 2))
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            color = if (selected) stack.ink else stack.muted,
            style = StackType.Body.copy(fontFamily = family ?: StackType.Body.fontFamily, fontSize = 18.sp, lineHeight = 24.sp),
            maxLines = 1,
        )
    }
}

/**
 * Text size: one pill, a small A and a big A either side of a hairline (5% steps). Away from 100% the
 * size stands where the hairline was; tapping it goes back.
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
    val percent = (scale * 100).roundToInt()
    val customised = percent != (ReaderSettings.DEFAULT_FONT_SCALE * 100).roundToInt()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth().clip(CircleShape).background(stack.raised)) {
            TextSizeButton(16.sp, "Smaller text", scale > min + 0.001f, Modifier.weight(1f)) { set(scale - step) }
            TextSizeButton(25.sp, "Larger text", scale < max - 0.001f, Modifier.weight(1f)) { set(scale + step) }
        }
        AnimatedContent(
            targetState = customised,
            transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) },
            contentAlignment = Alignment.Center,
            label = "textSize",
        ) { sized ->
            if (sized) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = ReaderControlHeight)
                        .yomuPressable(onClick = { set(ReaderSettings.DEFAULT_FONT_SCALE) }, shape = RowPressShape)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "Text size"
                            stateDescription = "$percent%. Tap to reset"
                            liveRegion = LiveRegionMode.Polite
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$percent%", color = stack.muted, style = StackType.Label, maxLines = 1)
                }
            } else {
                Box(Modifier.size(width = 1.dp, height = 20.dp).background(stack.track))
            }
        }
    }
}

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
            .height(ReaderControlHeight)
            .yomuPressable(onClick = onClick, enabled = enabled, pressedScale = 1f, shape = CircleShape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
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

// region Customise

@Composable
private fun ReaderLayoutChoice(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    ReaderControlRow("Layout") { modifier ->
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
            modifier = modifier.padding(vertical = YomuTheme.space.xs),
        )
    }
}

@Composable
private fun ReaderAlignmentChoice(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    ReaderControlRow("Alignment") { modifier ->
        YomuConnectedChoiceGroup(
            options = ReaderTextAlign.entries,
            selected = settings.textAlign,
            label = { it.label },
            onSelect = { onUpdateSettings(settings.copy(textAlign = it)) },
            height = ReaderControlHeight,
            modifier = modifier.padding(vertical = YomuTheme.space.xs),
        )
    }
}

/** The spacing settings; null in [ReaderSettings] leaves one to the book ("Auto"). */
private enum class ReaderSpacing(
    val label: String,
    val min: Float,
    val max: Float,
    val default: Float,
    val step: Float,
    val unit: String,
    val get: (ReaderSettings) -> Float?,
    val set: (ReaderSettings, Float?) -> ReaderSettings,
) {
    Lines(
        "Line spacing",
        ReaderSettings.MIN_LINE_HEIGHT,
        ReaderSettings.MAX_LINE_HEIGHT,
        ReaderSettings.DEFAULT_LINE_HEIGHT,
        0.1f,
        "",
        { it.lineHeight },
        { s, v -> s.copy(lineHeight = v) },
    ),
    Margins(
        "Margins",
        ReaderSettings.MIN_PAGE_MARGINS,
        ReaderSettings.MAX_PAGE_MARGINS,
        ReaderSettings.DEFAULT_PAGE_MARGINS,
        0.25f,
        "×",
        { it.pageMargins },
        { s, v -> s.copy(pageMargins = v) },
    ),
    Paragraphs(
        "Paragraphs",
        ReaderSettings.MIN_PARAGRAPH_SPACING,
        ReaderSettings.MAX_PARAGRAPH_SPACING,
        ReaderSettings.DEFAULT_PARAGRAPH_SPACING,
        0.25f,
        " em",
        { it.paragraphSpacing },
        { s, v -> s.copy(paragraphSpacing = v) },
    ),
    ;

    fun format(value: Float): String = formatSpacing(value) + unit
}

/** "1.5", "1.25", "0" — at most two decimals, no trailing zeros. */
internal fun formatSpacing(value: Float): String = String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

/** The setting a slider [fraction] of the way from [min] to [max] stands for, on the [step] grid. */
internal fun steppedValue(fraction: Float, min: Float, max: Float, step: Float): Float = (round((min + fraction * (max - min)) / step) * step).coerceIn(min, max)

/** A spacing slider: the value under its name follows the finger, the page takes it on release. */
@Composable
private fun ReaderSpacingRow(spacing: ReaderSpacing, settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val value = spacing.get(settings)
    var preview by remember { mutableStateOf<Float?>(null) }
    val shown = preview ?: value

    fun at(fraction: Float) = steppedValue(fraction, spacing.min, spacing.max, spacing.step)
    ReaderSliderRow(
        label = spacing.label,
        fraction = ((value ?: spacing.default) - spacing.min) / (spacing.max - spacing.min),
        value = shown?.let(spacing::format),
        quiet = shown == null,
        stateDescription = if (value == null) "Automatic" else spacing.format(value),
        onSeek = {
            preview = null
            onUpdateSettings(spacing.set(settings, at(it)))
        },
        onDrag = {
            val next = at(it)
            if (next != preview) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            preview = next
        },
        onDragEnd = { preview = null },
    ) {
        ReaderAutoToggle(on = shown == null, description = "Automatic ${spacing.label.lowercase()}") { auto ->
            onUpdateSettings(spacing.set(settings, if (auto) null else spacing.default))
        }
    }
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

// region Footer, page turns and screen

/** The footer and, while it is shown, the items in it. */
@Composable
private fun ReaderFooterRows(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        ReaderSwitchRow("Show footer", settings.showFooter) { onUpdateSettings(settings.copy(showFooter = it)) }
        ReaderCollapsible(settings.showFooter) {
            ReaderRule()
            ReaderRows {
                row { ReaderSwitchRow("Reading progress", settings.footerShowProgress) { onUpdateSettings(settings.copy(footerShowProgress = it)) } }
                // Only books that carry a printed edition's page list have these.
                row { ReaderSwitchRow("Printed page number", settings.footerShowPageNumber) { onUpdateSettings(settings.copy(footerShowPageNumber = it)) } }
                row { ReaderSwitchRow("Pages left in chapter", settings.footerShowPagesLeft) { onUpdateSettings(settings.copy(footerShowPagesLeft = it)) } }
                row { ReaderSwitchRow("Time left in chapter", settings.footerShowTimeLeft) { onUpdateSettings(settings.copy(footerShowTimeLeft = it)) } }
                row { ReaderSwitchRow("Time left in book", settings.footerShowBookTimeLeft) { onUpdateSettings(settings.copy(footerShowBookTimeLeft = it)) } }
                // Immersive mode only reveals the footer alongside the system status bar, which already
                // shows the time and battery, so those two can never appear there.
                if (!settings.immersiveChrome) {
                    row { ReaderSwitchRow("Clock", settings.footerShowClock) { onUpdateSettings(settings.copy(footerShowClock = it)) } }
                    row { ReaderSwitchRow("Battery", settings.footerShowBattery) { onUpdateSettings(settings.copy(footerShowBattery = it)) } }
                }
            }
        }
    }
}

@Composable
private fun ReaderCollapsible(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
    ) {
        Column(content = content)
    }
}

/** How pages turn, then what the screen does while reading. */
@Composable
private fun ReaderScreenRows(
    settings: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    extraDim: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // Auto is scrolled or paged by how the device is held, so both kinds of setting count there.
    val paged = if (settings.layoutFollowsScreen || settings.layout == ReaderLayout.Paged) null else "Paged only"
    val scrolled = if (settings.layoutFollowsScreen || settings.layout == ReaderLayout.Scroll) null else "Scroll only"
    val curl = if (Build.VERSION.SDK_INT < ReaderSettings.PAGE_CURL_MIN_SDK) "Needs Android 13" else paged
    val large = largeScreen()
    Column(modifier) {
        ReaderRows {
            row { ReaderSwitchRow("Tap the edges to turn pages", settings.tapNavigation, paged) { onUpdateSettings(settings.copy(tapNavigation = it)) } }
            row { ReaderSwitchRow("Curl pages like paper", settings.curlsPages(large), curl) { onUpdateSettings(settings.copy(pageCurl = it)) } }
            row { ReaderSwitchRow("Two pages in landscape", settings.twoPageSpread, paged) { onUpdateSettings(settings.copy(twoPageSpread = it)) } }
            row { ReaderSwitchRow("Scrollbar", settings.showScrollbar, scrolled) { onUpdateSettings(settings.copy(showScrollbar = it)) } }
            row { ReaderSwitchRow("Hide the bars while reading", settings.immersiveChrome) { onUpdateSettings(settings.copy(immersiveChrome = it)) } }
            row { ReaderSwitchRow("Keep the screen on", settings.keepScreenOn) { onUpdateSettings(settings.copy(keepScreenOn = it)) } }
            // Light line art (ornaments, scene breaks) drawn light on a dark page.
            val dark = if (settings.isLightBackground) "Dark themes only" else null
            row { ReaderSwitchRow("Adapt pictures to dark pages", settings.adaptPictures, dark) { onUpdateSettings(settings.copy(adaptPictures = it)) } }
            if (extraDim != null) row { extraDim() }
        }
    }
}

// endregion

/** A tablet or foldable (smallest width ≥ 600dp): where Auto settings take their larger-screen side. */
@Composable
private fun largeScreen(): Boolean = LocalConfiguration.current.smallestScreenWidthDp >= 600
