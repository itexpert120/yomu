package com.itexpert120.yomu.feature.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.itexpert120.yomu.core.designsystem.CoverTone
import com.itexpert120.yomu.core.designsystem.InstrumentSansCondensed
import com.itexpert120.yomu.core.designsystem.StackColors
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.model.ReadingStats
import java.io.File

internal val ThumbShape = RoundedCornerShape(3.dp)

internal val ReadingStats.hasActivity: Boolean
    get() = sessionCount != 0 || totalReadingSeconds != 0L

/**
 * The Week / Month choice: a raised pill with a lifted chip under the chosen period. The chip glides between options on the default spatial spring, read in the draw phase.
 */
@Composable
internal fun PeriodPicker(
    selected: StatsPeriod,
    onSelect: (StatsPeriod) -> Unit,
    modifier: Modifier = Modifier,
    // The compact header is 52dp tall; the full-size picker would nearly touch its edges.
    compact: Boolean = false,
) {
    val stack = YomuTheme.stack
    val options = StatsPeriod.entries
    val haptics = LocalHapticFeedback.current
    val position by animateFloatAsState(
        targetValue = options.indexOf(selected).toFloat(),
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "periodChip",
    )
    // Each option is as wide as its word; the chip interpolates between their measured bounds.
    val starts = remember { FloatArray(options.size) }
    val widths = remember { FloatArray(options.size) }
    // Above the track in every theme (a sheet-coloured chip would sink below it in the dark).
    val chip = stack.lifted
    val shadow = Color.Black.copy(alpha = if (stack.isDark) 0.24f else 0.08f)
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(stack.raised)
            .padding(4.dp)
            .drawBehind {
                val from = position.toInt().coerceIn(0, options.lastIndex)
                val to = (from + 1).coerceAtMost(options.lastIndex)
                val t = position - from
                val left = starts[from] + (starts[to] - starts[from]) * t
                val width = widths[from] + (widths[to] - widths[from]) * t
                if (width <= 0f) return@drawBehind
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(shadow, topLeft = Offset(left, 1.dp.toPx()), size = Size(width, size.height), cornerRadius = radius)
                drawRoundRect(chip, topLeft = Offset(left, 0f), size = Size(width, size.height), cornerRadius = radius)
            }
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .onPlaced {
                        starts[index] = it.positionInParent().x
                        widths[index] = it.size.width.toFloat()
                    }
                    .heightIn(min = if (compact) 36.dp else 40.dp)
                    .clip(CircleShape)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = {
                            if (!isSelected) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(option)
                            }
                        },
                    )
                    .padding(horizontal = if (compact) 13.dp else 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.label,
                    style = if (isSelected) StackType.Label else StackType.Value,
                    color = if (isSelected) stack.ink else stack.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

private val StatsPeriod.label: String
    get() = when (this) {
        StatsPeriod.Week -> "Week"
        StatsPeriod.Month -> "Month"
    }

/** The one figure: reading time for the period, with what it covers and the daily average under it. */
@Composable
internal fun HeroFigure(page: StatsPage, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            heading()
            contentDescription = page.summary.spoken
        },
    ) {
        Text(
            text = page.summary.figure,
            style = StackType.Figure,
            color = YomuTheme.stack.ink,
            maxLines = 1,
        )
        Text(
            text = "${page.title}, ${page.summary.caption}",
            style = StackType.Body,
            color = YomuTheme.stack.muted,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/**
 * Minutes per day, each bar made of the books read that day in their covers' colours; a sliver for
 * days without reading, nothing yet for days still to come. Bars grow to their height on the
 * spatial spring, read in the draw phase. A [dense] chart (a month) labels one bar a week.
 */
@Composable
internal fun TrendChart(
    bars: List<TrendBar>,
    heading: String,
    dense: Boolean,
    wide: Boolean,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    val max = chartCeiling(bars.maxOfOrNull { it.seconds } ?: 0L)
    val scale = rememberChartScale(max)
    val chartHeight = if (wide) 220.dp else 150.dp
    val gap = if (dense) 4.dp else 14.dp
    val description = remember(bars, heading, dense) { chartDescription(bars, heading, dense) }
    val animate = yomuAnimationsEnabled()
    val growSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    Column(modifier = modifier.clearAndSetSemantics { contentDescription = description }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
                .chartScale(scale),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEach { bar ->
                val target = bar.seconds.toFloat() / max
                // Bars grow up from the baseline when the chart first shows, then follow new data.
                val fraction = remember { Animatable(if (animate) 0f else target) }
                LaunchedEffect(target) { fraction.animateTo(target, growSpec) }
                val fills = remember(bar.parts, bar.seconds, stack) { barFills(bar, stack) }
                val radius = if (dense) 3.dp else 7.dp
                val outline = remember { Path() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .drawBehind {
                            if (bar.isFuture) return@drawBehind
                            val minHeight = 4.dp.toPx()
                            val shown = if (bar.seconds == 0L) minHeight else (size.height * fraction.value).coerceAtLeast(minHeight)
                            val width = size.width.coerceAtMost(MaxBarWidth.toPx())
                            val r = radius.toPx().coerceAtMost(shown / 2f).coerceAtLeast(2.dp.toPx())
                            val left = (size.width - width) / 2f
                            val top = size.height - shown
                            outline.reset()
                            outline.addRoundRect(RoundRect(Rect(Offset(left, top), Size(width, shown)), CornerRadius(r, r)))
                            clipPath(outline) {
                                // The day's main book stands at the bottom; a hair of page parts it from the next.
                                var bottom = size.height
                                fills.forEachIndexed { index, (color, share) ->
                                    val height = shown * share
                                    val gap = if (index == fills.lastIndex) 0f else 1.5.dp.toPx()
                                    drawRect(color, Offset(left, bottom - height + gap), Size(width, height - gap))
                                    bottom -= height
                                }
                            }
                        },
                )
            }
        }
        Box(Modifier.padding(end = scale.room)) { TrendLabels(bars = bars, wide = wide, dense = dense, gap = gap) }
    }
}

private val MaxBarWidth = 30.dp

/** A bar's colours from the bottom up, each with its share of the bar. Time no book accounts for is neutral. */
private fun barFills(bar: TrendBar, stack: StackColors): List<Pair<Color, Float>> {
    if (bar.seconds == 0L) return listOf(stack.rule to 1f)
    val known = bar.parts.sumOf { it.seconds }
    if (known == 0L) return listOf(stack.accentInk to 1f)
    val whole = maxOf(bar.seconds, known).toFloat()
    // A book opened for a moment would only be a stray stripe: its time goes to the day's main book.
    val (shown, slivers) = bar.parts.partition { it.seconds / whole >= MinPartShare }
    val spare = if (shown.isEmpty()) 0L else slivers.sumOf { it.seconds }
    val fills = shown.ifEmpty { bar.parts }.mapIndexed { index, part ->
        val seconds = if (index == 0) part.seconds + spare else part.seconds
        (part.tone?.let { CoverTone.mark(Color(it), stack.isDark) } ?: stack.track) to seconds / whole
    }
    val rest = 1f - fills.sumOf { it.second.toDouble() }.toFloat()
    return if (rest > 0.01f) fills + (stack.track to rest) else fills
}

private const val MinPartShare = 0.08f

/** The time the chart's top stands for: a round figure over the longest day, never under half an hour. */
internal fun chartCeiling(longest: Long): Long {
    val steps = longArrayOf(30, 60, 120, 180, 240, 360, 480, 720, 1440)
    return steps.map { it * 60 }.firstOrNull { it >= longest } ?: (24 * 3600L)
}

/** Three quiet lines (the ceiling, half of it, none), the upper two named at the end, in [room]. */
private class ChartScale(val top: TextLayoutResult, val middle: TextLayoutResult, val room: Dp, val line: Color)

@Composable
private fun rememberChartScale(max: Long): ChartScale {
    val stack = YomuTheme.stack
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(measurer, max, stack, density) {
        val style = StackType.Caption.copy(color = stack.muted)
        val top = measurer.measure(formatReadingTime(max), style)
        val middle = measurer.measure(formatReadingTime(max / 2), style)
        ChartScale(top, middle, with(density) { maxOf(top.size.width, middle.size.width).toDp() } + 10.dp, stack.rule)
    }
}

private fun Modifier.chartScale(scale: ChartScale): Modifier = drawBehind {
    val end = size.width - scale.room.toPx() + 4.dp.toPx()
    listOf(0f to scale.top, size.height / 2f to scale.middle, size.height to null).forEach { (y, label) ->
        drawLine(scale.line, Offset(0f, y), Offset(end, y), 1.dp.toPx())
        if (label != null) drawText(label, topLeft = Offset(size.width - label.size.width, y - label.size.height / 2f))
    }
}.padding(end = scale.room)

@Composable
private fun TrendLabels(bars: List<TrendBar>, wide: Boolean, dense: Boolean, gap: Dp) {
    val stack = YomuTheme.stack
    if (dense) {
        // Too many bars for a label each: one label a week, centred under its bar.
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                bars.forEach { bar ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                        if (bar.showLabel) {
                            Text(
                                text = bar.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = labelColor(bar),
                                fontWeight = if (bar.isCurrent) FontWeight.Bold else null,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.wrapContentWidthUnbounded(),
                            )
                        }
                    }
                }
            }
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            bars.forEach { bar ->
                Text(
                    text = if (wide) bar.label else bar.shortLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = labelColor(bar),
                    fontWeight = if (bar.isCurrent) FontWeight.Bold else null,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun labelColor(bar: TrendBar): Color {
    val stack = YomuTheme.stack
    return when {
        bar.isCurrent -> stack.ink
        bar.isFuture -> stack.faint
        else -> stack.muted
    }
}

/** Lets a label be wider than its bar's slot (it overhangs both neighbours, centred). */
private fun Modifier.wrapContentWidthUnbounded(): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
        val width = constraints.maxWidth
        layout(width, placeable.height) {
            placeable.place((width - placeable.width) / 2, 0)
        }
    },
)

private fun chartDescription(bars: List<TrendBar>, heading: String, dense: Boolean): String {
    val past = bars.filter { !it.isFuture }
    // Thirty bars read aloud one by one is noise; the month chart names only the days with reading.
    val spoken = if (dense) past.filter { it.seconds > 0 } else past
    if (spoken.isEmpty() || spoken.all { it.seconds == 0L }) return "$heading: no reading"
    return heading + ": " + spoken.joinToString(", ") { "${it.spokenLabel} ${speakReadingTime(it.seconds)}" }
}

/** One fact: a value with its caption underneath. */
@Composable
private fun StatFact(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(text = value, style = StackType.Title, color = YomuTheme.stack.ink, maxLines = 1)
        Text(text = label, style = StackType.Value, color = YomuTheme.stack.muted, modifier = Modifier.padding(top = 2.dp))
    }
}

/** The streak, the year's finished books and the longest day. */
@Composable
internal fun FactsRow(stats: ReadingStats, bestDaySeconds: Long, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatFact(formatDays(stats.currentStreakDays), "in a row", Modifier.weight(1f))
        StatFact(stats.booksFinishedThisYear.toString(), "finished", Modifier.weight(1f))
        StatFact(formatReadingTime(bestDaySeconds, zero = "0 min"), "best day", Modifier.weight(1f))
    }
}

@Composable
internal fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
        Text(text = text, style = StackType.Section, color = YomuTheme.stack.ink, modifier = Modifier.semantics { heading() })
    }
}

/** A book with a line or two of quiet text: the same row as the library's list. */
@Composable
internal fun StatsBookRow(
    title: String,
    supporting: List<String>,
    coverImagePath: String?,
    removed: Boolean,
    spoken: String,
    modifier: Modifier = Modifier,
    // At the row's end.
    value: String? = null,
    // How this book compares with the one read most (0..1), as a bar in its cover's colour.
    share: Float? = null,
    tone: Int? = null,
) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 104.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (removed) RemovedBooksThumb(width = 56.dp) else CoverThumb(path = coverImagePath, title = title, width = 56.dp)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = StackType.Row, color = stack.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (value != null) Text(text = value, style = StackType.Body, color = stack.muted, maxLines = 1)
            }
            supporting.forEach { line ->
                Text(text = line, style = StackType.Value, color = stack.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (share != null) {
                val color = tone?.let { CoverTone.mark(Color(it), stack.isDark) } ?: stack.track
                Box(
                    Modifier.padding(top = 8.dp).fillMaxWidth().height(8.dp).drawBehind {
                        drawRoundRect(stack.raised, cornerRadius = CornerRadius(size.height / 2))
                        drawRoundRect(color, size = Size((size.width * share).coerceAtLeast(size.height), size.height), cornerRadius = CornerRadius(size.height / 2))
                    },
                )
            }
        }
    }
}

/** A section with nothing to show yet: one muted line where its rows would be. */
@Composable
internal fun SectionEmpty(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = StackType.BodySmall,
        color = YomuTheme.stack.muted,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = YomuTheme.space.sm),
    )
}

/**
 * A book's real cover, small, with Stack's cover shadow. Without a cover it is a raised block
 * holding the title's initial, never a drawn fake cover.
 */
@Composable
internal fun CoverThumb(path: String?, title: String, width: Dp, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    Box(
        modifier = modifier
            .size(width = width, height = width * 1.5f)
            .stackCoverShadow(ThumbShape)
            .clip(ThumbShape)
            .background(stack.raised),
        contentAlignment = Alignment.Center,
    ) {
        if (path != null) {
            AsyncImage(
                model = File(path),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = title.trim().take(1).uppercase(),
                style = StackType.Heading,
                color = stack.muted,
            )
        }
    }
}
