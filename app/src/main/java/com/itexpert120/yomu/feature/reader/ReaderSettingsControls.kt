package com.itexpert120.yomu.feature.reader

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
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
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontFamily as ComposeFontFamily

/*
 * The display menu shared by the in-reader Display sheet and the Reading defaults screen, so the two
 * can't drift. The first level is what is changed while reading: text size, page layout, brightness
 * (in the reader) and the page theme. "Customise" holds the rest on one page: the fonts as a list,
 * then text, page and screen settings in groups.
 */

/** Height of the segmented choices and the theme editor's controls. */
internal val ReaderControlHeight = 48.dp

/** The display menu's two levels; [parent] is where back leads. */
internal enum class ReaderDisplayPage(val title: String, val parent: ReaderDisplayPage?) {
    Main("Display", null),
    Customise("Customise", Main),
}

/**
 * One level of the display menu. [brightness] with its [brightnessAuto] button (first level) and
 * [extraDim] (Customise) are the in-reader sheet's light controls and [onReset] its per-book reset,
 * none of which the app-wide defaults have. [gutter] is the surface's side padding.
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
    brightnessAuto: (@Composable () -> Unit)? = null,
    extraDim: (@Composable () -> Unit)? = null,
    onReset: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = gutter)) {
        when (page) {
            ReaderDisplayPage.Main -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReaderTextSizeControl(settings, onUpdateSettings, Modifier.weight(1f))
                    ReaderLayoutButton(settings, onUpdateSettings)
                    brightnessAuto?.invoke()
                }
                brightness?.invoke()
                ReaderThemeGrid(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    customThemes = customThemes,
                    onOpenCustomTheme = onOpenCustomTheme,
                    onApplyCustomTheme = onApplyCustomTheme,
                    modifier = Modifier.padding(top = 12.dp),
                )
                ReaderCustomiseButton(Modifier.padding(top = 20.dp)) { onOpenPage(ReaderDisplayPage.Customise) }
            }

            ReaderDisplayPage.Customise -> Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                ReaderFontList(settings, onUpdateSettings, customFonts, onGetFonts)
                ReaderTextGroup(settings, onUpdateSettings)
                ReaderPagesGroup(settings, onUpdateSettings)
                ReaderScreenGroup(settings, onUpdateSettings, extraDim)
                if (onReset != null) {
                    ReaderGroup { row { ReaderActionRow("Reset this book to the defaults", onClick = onReset) } }
                }
            }
        }
    }
}

// region First level

private val ControlVisualHeight = 44.dp

/**
 * Text size (5% steps): one capsule, a small A and a large A either side of a hairline. A press
 * lights only its own half. The step just taken shows as a row of dots under the capsule for a
 * moment, so the control itself never changes shape. At either end of the range that end's A is
 * dimmed and the dots stay, with "Min" or "Max" beside them.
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
    val limit = when {
        scale <= min + 0.001f -> TextSizeLimit.Min
        scale >= max - 0.001f -> TextSizeLimit.Max
        else -> null
    }
    val percent = "${(scale * 100).roundToInt()}%" + limit?.let { ", ${it.spoken}" }.orEmpty()
    // Previews show the dots; on a device they come with a tap.
    val inspecting = LocalInspectionMode.current
    var shown by remember { mutableStateOf<Float?>(null) }
    fun set(value: Float) {
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        val next = (round(value / step) * step).coerceIn(min, max)
        shown = next
        onUpdateSettings(settings.copy(fontScale = next))
    }
    LaunchedEffect(shown) {
        if (shown != null) {
            delay(StepDotsMillis)
            shown = null
        }
    }
    Column(modifier) {
        Row(
            modifier = Modifier
                .padding(vertical = (ReaderControlHeight - ControlVisualHeight) / 2)
                .fillMaxWidth()
                .height(ControlVisualHeight)
                .clip(CircleShape)
                .background(stack.raised),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextSizeButton(15.sp, "Smaller text", percent, limit != TextSizeLimit.Min, Modifier.weight(1f)) { set(scale - step) }
            Box(Modifier.size(width = 1.dp, height = 20.dp).background(stack.track))
            TextSizeButton(22.sp, "Larger text", percent, limit != TextSizeLimit.Max, Modifier.weight(1f)) { set(scale + step) }
        }
        ReaderStepDots(fraction = (scale - min) / (max - min), visible = shown != null || limit != null || inspecting, limit = limit)
    }
}

private enum class TextSizeLimit(val spoken: String) { Min("smallest"), Max("largest") }

private const val StepDotsMillis = 1_600L
private const val StepDots = 14

/**
 * Where a value sits in its range, as a row of dots: one lit at the smallest, all at the largest, the
 * last lit one fading in by parts of a step. [limit] is named at its own end of the row.
 */
@Composable
private fun ReaderStepDots(fraction: Float, visible: Boolean, limit: TextSizeLimit?) {
    val stack = YomuTheme.stack
    val alpha = animateFloatAsState(if (visible) 1f else 0f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "stepDots")
    val lit = animateFloatAsState(1f + fraction * (StepDots - 1), MaterialTheme.motionScheme.fastEffectsSpec(), label = "stepDotsLit")
    // The row's height is fixed, so its word keeps one size; TalkBack hears it on the buttons.
    val wordSize = with(LocalDensity.current) { 11.dp.toSp() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(StepDotsHeight)
            .graphicsLayer { this.alpha = alpha.value }
            .clearAndSetSemantics { },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val word: @Composable (TextSizeLimit, Alignment) -> Unit = { end, alignment ->
            Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = alignment) {
                if (limit == end) Text(end.name, color = stack.muted, style = StackType.Label.copy(fontSize = wordSize, lineHeight = wordSize * 1.2f), maxLines = 1)
            }
        }
        word(TextSizeLimit.Min, Alignment.CenterEnd)
        Spacer(
            Modifier
                .size(width = StepDotPitch * (StepDots - 1) + StepDotSize, height = StepDotsHeight)
                .drawBehind {
                    val radius = StepDotSize.toPx() / 2
                    repeat(StepDots) { index ->
                        val center = Offset(radius + index * StepDotPitch.toPx(), size.height / 2)
                        drawCircle(stack.track, radius, center)
                        drawCircle(stack.ink, radius, center, alpha = (lit.value - index).coerceIn(0f, 1f))
                    }
                },
        )
        word(TextSizeLimit.Max, Alignment.CenterStart)
    }
}

private val StepDotsHeight = 14.dp
private val StepDotSize = 3.dp
private val StepDotPitch = 8.dp

@Composable
private fun TextSizeButton(
    size: TextUnit,
    description: String,
    percent: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val stack = YomuTheme.stack
    Box(
        modifier = modifier
            .fillMaxHeight()
            .yomuPressable(onClick = onClick, enabled = enabled, pressedScale = 1f, shape = RectangleShape, pressOutset = 0.dp)
            .clearAndSetSemantics {
                contentDescription = description
                stateDescription = percent
                liveRegion = LiveRegionMode.Polite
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
        Text(
            text = "A",
            color = stack.ink.copy(alpha = if (enabled) 1f else 0.3f),
            style = StackType.Heading.copy(fontSize = size, lineHeight = size * 1.2f),
        )
    }
}

/** A round button beside the capsule, the same height; its icon tells what is set. */
@Composable
internal fun ReaderRoundButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    state: String? = null,
    role: Role = Role.Button,
) {
    val stack = YomuTheme.stack
    Box(
        modifier = Modifier
            .size(width = ControlVisualHeight, height = ReaderControlHeight)
            .yomuPressable(onClick = onClick, role = role, shape = CircleShape, pressOutset = 0.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                state?.let { stateDescription = it }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(ControlVisualHeight).clip(CircleShape).background(stack.raised),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = stack.ink, modifier = Modifier.size(22.dp))
        }
    }
}

/** Layout as offered: Auto (scroll on an upright phone, paged elsewhere), or a fixed one. */
private enum class LayoutChoice(val label: String, val icon: ImageVector) {
    Auto("Automatic", StackIcons.Devices),
    Paged("Pages", StackIcons.ImportContacts),
    Scroll("Scroll", StackIcons.Description),
    ;

    fun applyTo(settings: ReaderSettings): ReaderSettings = when (this) {
        Auto -> settings.copy(layoutFollowsScreen = true)
        Paged -> settings.copy(layoutFollowsScreen = false, layout = ReaderLayout.Paged)
        Scroll -> settings.copy(layoutFollowsScreen = false, layout = ReaderLayout.Scroll)
    }

    companion object {
        fun of(settings: ReaderSettings): LayoutChoice = when {
            settings.layoutFollowsScreen -> Auto
            settings.layout == ReaderLayout.Scroll -> Scroll
            else -> Paged
        }
    }
}

/** Pages or scroll: the button wears the icon of the one on screen and opens the three to choose from. */
@Composable
private fun ReaderLayoutButton(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = LayoutChoice.of(settings)
    Box {
        ReaderRoundButton((if (settings.layout == ReaderLayout.Scroll) LayoutChoice.Scroll else LayoutChoice.Paged).icon, "Page layout", onClick = { open = true }, state = current.label)
        ReaderChoiceMenu(open, { open = false }, LayoutChoice.entries, current, { it.label }, { it.icon }) { onUpdateSettings(it.applyTo(settings)) }
    }
}

/** A popup of choices, the current one checked. */
@Composable
private fun <T> ReaderChoiceMenu(
    open: Boolean,
    onDismiss: () -> Unit,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    icon: ((T) -> ImageVector)?,
    onSelect: (T) -> Unit,
) {
    val stack = YomuTheme.stack
    DropdownMenu(
        expanded = open,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(16.dp),
        containerColor = stack.menu,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        border = if (stack.isDark) BorderStroke(1.dp, stack.track) else null,
        modifier = Modifier.widthIn(min = 200.dp),
    ) {
        options.forEach { option ->
            DropdownMenuItem(
                text = { Text(label(option), color = stack.ink, style = StackType.Body) },
                onClick = {
                    onDismiss()
                    if (option != selected) onSelect(option)
                },
                leadingIcon = {
                    if (option == selected) Icon(StackIcons.Check, contentDescription = null, tint = stack.ink, modifier = Modifier.size(20.dp))
                },
                trailingIcon = icon?.let { { Icon(it(option), contentDescription = null, tint = stack.muted, modifier = Modifier.size(22.dp)) } },
                modifier = Modifier.semantics { this.selected = option == selected },
            )
        }
    }
}

/** The way to the second level: a full-width button, the quietest filled thing on the sheet. */
@Composable
private fun ReaderCustomiseButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ReaderControlHeight)
            .yomuPressable(onClick = onClick, shape = CircleShape, pressOutset = 0.dp)
            .clip(CircleShape)
            .background(stack.raised)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(StackIcons.Settings, contentDescription = null, tint = stack.ink, modifier = Modifier.size(20.dp))
        Text(ReaderDisplayPage.Customise.title, color = stack.ink, style = StackType.ButtonSmall)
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

private const val ThemeColumns = 3
private val ThemeGap = 12.dp
private val ThemeCardHeight = 84.dp
private val ThemeCardCorner = 16.dp

/**
 * The page themes as small pages, three to a row, each in its own colours and the reading font. Saved
 * palettes are cards like the rest; Custom stands for colours that aren't saved. The last card opens
 * the theme editor.
 */
@Composable
internal fun ReaderThemeGrid(
    settings: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    customThemes: List<CustomReaderTheme>,
    onOpenCustomTheme: () -> Unit,
    onApplyCustomTheme: (CustomReaderTheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    val family = rememberReadingFontFamily(settings) ?: StackType.Body.fontFamily
    val custom = settings.theme == ReaderThemeMode.Custom
    val saved = customThemes.firstOrNull { custom && it.background == settings.customBackground && it.text == settings.customText }
    val cards = buildList<@Composable (Modifier) -> Unit> {
        ReaderThemeOrder.forEach { mode ->
            if (mode == ReaderThemeMode.Custom && customThemes.isNotEmpty() && (saved != null || !custom)) return@forEach
            val palette = settings.copy(theme = mode)
            add { slot ->
                ReaderThemeCard(
                    name = mode.displayName,
                    background = Color(palette.backgroundArgb),
                    content = Color(palette.textArgb),
                    family = family,
                    selected = settings.theme == mode,
                    onClick = { onUpdateSettings(palette) },
                    modifier = slot,
                )
            }
        }
        customThemes.forEach { theme ->
            add { slot ->
                ReaderThemeCard(
                    name = theme.name,
                    background = Color(theme.background),
                    content = Color(theme.text),
                    family = family,
                    selected = theme == saved,
                    onClick = { onApplyCustomTheme(theme) },
                    modifier = slot,
                )
            }
        }
        add { slot ->
            ReaderNewThemeCard(editing = custom, modifier = slot) {
                // The editor works on the Custom theme's colours.
                if (!custom) onUpdateSettings(settings.copy(theme = ReaderThemeMode.Custom))
                onOpenCustomTheme()
            }
        }
    }
    Column(modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(ThemeGap)) {
        cards.chunked(ThemeColumns).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(ThemeGap)) {
                row.forEach { card -> card(Modifier.weight(1f).fillMaxHeight()) }
                repeat(ThemeColumns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ReaderThemeCard(
    name: String,
    background: Color,
    content: Color,
    family: ComposeFontFamily?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = YomuTheme.stack.ink
    val shape = RoundedCornerShape(ThemeCardCorner)
    val ring = animateFloatAsState(if (selected) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "themeRing")
    Column(
        modifier = modifier
            .heightIn(min = ThemeCardHeight)
            .yomuPressable(onClick = onClick, pressedScale = 0.96f, role = Role.RadioButton, shape = shape, pressOutset = 0.dp, pressColor = content)
            .semantics(mergeDescendants = true) { this.selected = selected }
            // The ring stands clear of the card, so choosing one never resizes it.
            .drawBehind {
                val width = 2.dp.toPx()
                val out = 2.dp.toPx() + width / 2
                drawRoundRect(
                    color = ink,
                    topLeft = Offset(-out, -out),
                    size = Size(size.width + out * 2, size.height + out * 2),
                    cornerRadius = CornerRadius(ThemeCardCorner.toPx() + out),
                    style = Stroke(width),
                    alpha = ring.value,
                )
            }
            .clip(shape)
            .background(background)
            .border(1.dp, content.copy(alpha = 0.14f), shape)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Aa", color = content, style = StackType.Body.copy(fontFamily = family, fontSize = 28.sp, lineHeight = 34.sp), maxLines = 1)
        Text(
            text = name,
            color = content,
            style = StackType.Body.copy(fontFamily = family, fontSize = 13.sp, lineHeight = 18.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The last card: a new page theme, or the colours of the custom one in use. */
@Composable
private fun ReaderNewThemeCard(editing: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    val shape = RoundedCornerShape(ThemeCardCorner)
    Column(
        modifier = modifier
            .heightIn(min = ThemeCardHeight)
            .yomuPressable(onClick = onClick, pressedScale = 0.96f, shape = shape, pressOutset = 0.dp)
            .clip(shape)
            .background(stack.raised)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.height(34.dp), contentAlignment = Alignment.Center) {
            Icon(if (editing) StackIcons.Palette else StackIcons.Add, contentDescription = null, tint = stack.ink, modifier = Modifier.size(24.dp))
        }
        Text(if (editing) "Edit" else "New", color = stack.ink, style = StackType.Value.copy(lineHeight = 18.sp), maxLines = 1)
    }
}

// endregion

// region Groups

private val GroupShape = RoundedCornerShape(16.dp)
private val GroupInset = 16.dp
private val RowHeight = 52.dp

/** Collects a group's rows so a hairline can go between neighbours and nowhere else. */
private class ReaderGroupScope {
    val rows = mutableListOf<@Composable () -> Unit>()

    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/** Rows that belong together on one raised card, under an optional name. */
@Composable
private fun ReaderGroup(title: String? = null, build: ReaderGroupScope.() -> Unit) {
    val stack = YomuTheme.stack
    val rows = ReaderGroupScope().apply(build).rows
    Column {
        if (title != null) {
            Text(
                text = title,
                color = stack.ink,
                style = StackType.Heading,
                modifier = Modifier.padding(start = GroupInset, bottom = 8.dp).semantics { heading() },
            )
        }
        Column(Modifier.fillMaxWidth().clip(GroupShape).background(stack.raised)) {
            rows.forEachIndexed { index, row ->
                if (index > 0) ReaderRule(Modifier.padding(start = GroupInset), color = stack.track.copy(alpha = 0.7f))
                row()
            }
        }
    }
}

@Composable
private fun ReaderGroupRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = RowHeight).padding(horizontal = GroupInset, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

private fun Modifier.groupRowPress(onClick: () -> Unit, role: Role = Role.Button): Modifier = yomuPressable(onClick = onClick, role = role, pressedScale = 1f, shape = RectangleShape, pressOutset = 0.dp)

/** A row that does something at once. */
@Composable
private fun ReaderActionRow(title: String, icon: ImageVector? = null, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    ReaderGroupRow(Modifier.groupRowPress(onClick)) {
        Text(title, color = stack.ink, style = StackType.Body, modifier = Modifier.weight(1f))
        if (icon != null) Icon(icon, contentDescription = null, tint = stack.muted, modifier = Modifier.size(22.dp))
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
    ReaderGroupRow(
        Modifier.toggleable(value = checked, enabled = unavailable == null, role = Role.Switch) {
            haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onChange(it)
        },
    ) {
        Text(title, color = if (unavailable == null) stack.ink else stack.faint, style = StackType.Body, modifier = Modifier.weight(1f))
        if (unavailable == null) {
            YomuTogglePill(checked = checked, onCheckedChange = onChange, modifier = Modifier.clearAndSetSemantics { })
        } else {
            Text(unavailable, color = stack.faint, style = StackType.Value)
        }
    }
}

/** A row whose value opens a popup of [options]. */
@Composable
private fun <T> ReaderChoiceRow(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val stack = YomuTheme.stack
    var open by remember { mutableStateOf(false) }
    ReaderGroupRow(Modifier.groupRowPress({ open = true })) {
        Text(title, color = stack.ink, style = StackType.Body, modifier = Modifier.weight(1f))
        Box {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label(selected), color = stack.muted, style = StackType.Body)
                Icon(StackIcons.KeyboardArrowDown, contentDescription = null, tint = stack.muted, modifier = Modifier.size(20.dp))
            }
            ReaderChoiceMenu(open, { open = false }, options, selected, label, null, onSelect)
        }
    }
}

/**
 * A setting on a slider, its name and [value] on the line above. [onResetValue], while there is
 * something to reset, makes the value a button back to the default.
 */
@Composable
internal fun ReaderSliderRow(
    label: String,
    value: String,
    fraction: Float,
    onSeek: (Float) -> Unit,
    quiet: Boolean = false,
    onDrag: ((Float) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onResetValue: (() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    // The slider's touch height reaches up under its label, so the two read as one.
    Column(Modifier.fillMaxWidth().padding(horizontal = GroupInset).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy((-10).dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = stack.ink, style = StackType.Body, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
            Box(
                modifier = Modifier
                    .then(
                        if (onResetValue != null) {
                            Modifier.yomuPressable(onClick = onResetValue, shape = CircleShape).semantics { contentDescription = "$label $value. Reset to automatic" }
                        } else {
                            Modifier
                        },
                    )
                    .heightIn(min = 40.dp)
                    .widthIn(min = 48.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(value, color = stack.muted, style = StackType.Body)
            }
        }
        ReaderChromeSlider(
            fraction = fraction,
            onSeek = onSeek,
            onDrag = onDrag,
            onDragEnd = onDragEnd,
            fill = if (quiet) stack.faint else stack.ink,
            track = stack.track,
            look = ReaderSliderLook.Knob,
            contentDescription = label,
            stateDescription = value,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// endregion

// region Customise

private const val FontsBeforeFolding = 8

/**
 * The reading fonts as a list, each name in its own face, the chosen one checked; then the way to get
 * more. A long list folds after the first few, always keeping the chosen one in sight.
 */
@Composable
private fun ReaderFontList(
    settings: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    customFonts: List<CustomFontRef>,
    onGetFonts: () -> Unit,
) {
    val assets = LocalContext.current.assets
    val chosen = settings.customFont?.family
    var unfolded by rememberSaveable { mutableStateOf(false) }
    val room = if (unfolded || ReaderFont.entries.size + customFonts.size <= FontsBeforeFolding) Int.MAX_VALUE else FontsBeforeFolding - ReaderFont.entries.size
    val listed = customFonts.filterIndexed { index, font -> index < room || font.family == chosen }
    ReaderGroup("Font") {
        ReaderFont.entries.forEach { font ->
            row {
                val family = remember(font) { ComposeFontFamily(Font(path = "fonts/${font.name}-Regular.ttf", assetManager = assets)) }
                ReaderFontRow(font.displayName, family, selected = chosen == null && settings.font == font) {
                    onUpdateSettings(settings.copy(font = font, customFont = null))
                }
            }
        }
        listed.forEach { custom ->
            row {
                val family = remember(custom.regularPath) { runCatching { ComposeFontFamily(Font(file = File(custom.regularPath))) }.getOrNull() }
                ReaderFontRow(custom.family, family, selected = chosen == custom.family) { onUpdateSettings(settings.copy(customFont = custom)) }
            }
        }
        val folded = customFonts.size - listed.size
        if (folded > 0) row { ReaderActionRow("Show $folded more", StackIcons.KeyboardArrowDown) { unfolded = true } }
        row { ReaderActionRow("Get more fonts", StackIcons.Add, onGetFonts) }
    }
}

@Composable
private fun ReaderFontRow(name: String, family: ComposeFontFamily?, selected: Boolean, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    ReaderGroupRow(Modifier.groupRowPress(onClick, Role.RadioButton).semantics(mergeDescendants = true) { this.selected = selected }) {
        Text(
            text = name,
            color = stack.ink,
            style = StackType.Body.copy(fontFamily = family ?: StackType.Body.fontFamily, fontSize = 18.sp, lineHeight = 24.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) Icon(StackIcons.Check, contentDescription = null, tint = stack.ink, modifier = Modifier.size(22.dp))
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
        "Paragraph spacing",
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

/**
 * Alignment and spacing. Spacing is the book's own until "Custom spacing" is on; turning it off gives
 * all three back.
 */
@Composable
private fun ReaderTextGroup(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    val customised = ReaderSpacing.entries.any { it.get(settings) != null }
    var open by rememberSaveable { mutableStateOf(false) }
    val spacingShown = customised || open
    ReaderGroup("Text") {
        row {
            ReaderChoiceRow("Alignment", ReaderTextAlign.entries, settings.textAlign, { it.label }) { onUpdateSettings(settings.copy(textAlign = it)) }
        }
        row {
            Column {
                ReaderSwitchRow("Custom spacing", spacingShown) { on ->
                    open = on
                    if (!on && customised) onUpdateSettings(ReaderSpacing.entries.fold(settings) { s, spacing -> spacing.set(s, null) })
                }
                AnimatedVisibility(
                    visible = spacingShown,
                    enter = expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(MaterialTheme.motionScheme.defaultEffectsSpec()),
                ) {
                    Column(Modifier.padding(bottom = 6.dp)) {
                        ReaderSpacing.entries.forEach {
                            ReaderSpacingRow(it, settings) { next ->
                                // Resetting the last one keeps the sliders in view.
                                open = true
                                onUpdateSettings(next)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A spacing slider: its value follows the finger, the page takes it on release. */
@Composable
private fun ReaderSpacingRow(spacing: ReaderSpacing, settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val value = spacing.get(settings)
    var preview by remember { mutableStateOf<Float?>(null) }
    val shown = preview ?: value

    fun at(fraction: Float) = steppedValue(fraction, spacing.min, spacing.max, spacing.step)
    ReaderSliderRow(
        label = spacing.label,
        value = shown?.let(spacing::format) ?: "Auto",
        fraction = ((value ?: spacing.default) - spacing.min) / (spacing.max - spacing.min),
        quiet = shown == null,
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
        onResetValue = if (value != null) ({ onUpdateSettings(spacing.set(settings, null)) }) else null,
    )
}

/** How pages turn, or scroll. */
@Composable
private fun ReaderPagesGroup(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    // Automatic is scrolled or paged by how the device is held, so both kinds of setting count there.
    val paged = if (settings.layoutFollowsScreen || settings.layout == ReaderLayout.Paged) null else "Pages only"
    val scrolled = if (settings.layoutFollowsScreen || settings.layout == ReaderLayout.Scroll) null else "Scroll only"
    val curl = if (Build.VERSION.SDK_INT < ReaderSettings.PAGE_CURL_MIN_SDK) "Needs Android 13" else paged
    val large = largeScreen()
    ReaderGroup("Pages") {
        row { ReaderSwitchRow("Tap the edges to turn", settings.tapNavigation, paged) { onUpdateSettings(settings.copy(tapNavigation = it)) } }
        row { ReaderSwitchRow("Curl pages like paper", settings.curlsPages(large), curl) { onUpdateSettings(settings.copy(pageCurl = it)) } }
        row { ReaderSwitchRow("Two pages in landscape", settings.twoPageSpread, paged) { onUpdateSettings(settings.copy(twoPageSpread = it)) } }
        row { ReaderSwitchRow("Scrollbar", settings.showScrollbar, scrolled) { onUpdateSettings(settings.copy(showScrollbar = it)) } }
    }
}

/** What the screen does while reading. */
@Composable
private fun ReaderScreenGroup(settings: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit, extraDim: (@Composable () -> Unit)?) {
    // Light line art (ornaments, scene breaks) drawn light on a dark page.
    val dark = if (settings.isLightBackground) "Dark only" else null
    ReaderGroup("Screen") {
        row { ReaderSwitchRow("Keep the screen on", settings.keepScreenOn) { onUpdateSettings(settings.copy(keepScreenOn = it)) } }
        row { ReaderSwitchRow("Adapt pictures to dark pages", settings.adaptPictures, dark) { onUpdateSettings(settings.copy(adaptPictures = it)) } }
        if (extraDim != null) row { extraDim() }
    }
}

// endregion

/** A tablet or foldable (smallest width ≥ 600dp): where Auto settings take their larger-screen side. */
@Composable
private fun largeScreen(): Boolean = LocalConfiguration.current.smallestScreenWidthDp >= 600
