package com.itexpert120.yomu.feature.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.itexpert120.yomu.core.designsystem.CoverTone
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.bleedHorizontally
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuClockHour
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.designsystem.yomuUses24HourClock
import com.itexpert120.yomu.core.model.ReadingStats
import java.io.File
import java.time.LocalDate

internal val ThumbShape = RoundedCornerShape(3.dp)

internal val ReadingStats.hasActivity: Boolean
    get() = sessionCount != 0 || totalReadingSeconds != 0L

/**
 * The Day / Week / Month choice: a raised pill with a lifted chip under the chosen period. The chip glides between options on the default spatial spring, read in the draw phase.
 */
@Composable
internal fun PeriodPicker(
    selected: StatsPeriod,
    onSelect: (StatsPeriod) -> Unit,
    modifier: Modifier = Modifier,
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
                    .heightIn(min = 40.dp)
                    .clip(CircleShape)
                    // The chip answers the tap itself; a tint under it would read as a second chip.
                    .selectable(
                        selected = isSelected,
                        interactionSource = null,
                        indication = null,
                        role = Role.RadioButton,
                        onClick = {
                            if (!isSelected) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(option)
                            }
                        },
                    )
                    .padding(horizontal = 15.dp),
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

internal val StatsPeriod.label: String
    get() = when (this) {
        StatsPeriod.Day -> "Day"
        StatsPeriod.Week -> "Week"
        StatsPeriod.Month -> "Month"
    }

/** The reading time of [page], or of the [day] picked in it, with what it covers under it. */
@Composable
internal fun PeriodFigure(page: StatsPage, day: LocalDate?, today: LocalDate, modifier: Modifier = Modifier) {
    val seconds = if (day == null) page.seconds else page.bars.firstOrNull { it.date == day }?.seconds ?: 0L
    val caption = if (day == null) "${page.title}, ${page.summary.caption}" else formatDayHeader(day, today)
    val spoken = if (day == null) page.summary.spoken else "$caption, ${speakReadingTime(seconds)}"
    Column(
        modifier.semantics(mergeDescendants = true) {
            heading()
            contentDescription = spoken
        },
    ) {
        // Another day, or its whole week, on the same chart: the words fade over, in place.
        val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedContent(
            targetState = formatReadingTime(seconds, zero = "0 min") to caption,
            transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) using null },
            label = "periodFigure",
        ) { (figure, words) ->
            Column {
                Text(figure, style = StackType.Title, color = YomuTheme.stack.ink, maxLines = 1)
                Text(words, style = StackType.Body, color = YomuTheme.stack.muted, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

/**
 * Minutes per day: the [picked] day, or today, in ink and the rest grey; a sliver for days without
 * reading, nothing yet for days still to come. Bars grow to their height on the spatial spring, read
 * in the draw phase. Tapping anywhere over a bar picks its day. A [dense] chart (a month) labels one
 * bar a week.
 */
@Composable
internal fun TrendChart(
    bars: List<TrendBar>,
    picked: LocalDate?,
    dense: Boolean,
    wide: Boolean,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    val max = chartCeiling(bars.maxOfOrNull { it.seconds } ?: 0L)
    val scale = rememberChartScale(max)
    val chartHeight = if (wide) 200.dp else 150.dp
    val gap = if (dense) 4.dp else 14.dp
    val animate = yomuAnimationsEnabled()
    val growSpec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val rest = lerp(stack.track, stack.muted, 0.3f)
    fun isMarked(bar: TrendBar) = if (picked != null) bar.date == picked else bar.isCurrent
    Box(modifier) {
        Column(Modifier.clearAndSetSemantics { }) {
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
                    val color = animateColorAsState(
                        targetValue = when {
                            isMarked(bar) && bar.seconds > 0L -> stack.ink
                            bar.seconds > 0L -> rest
                            else -> stack.rule
                        },
                        animationSpec = colorSpec,
                        label = "bar",
                    )
                    val radius = if (dense) 2.dp else 4.dp
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .drawBehind {
                                if (bar.isFuture) return@drawBehind
                                val least = 4.dp.toPx()
                                val shown = if (bar.seconds == 0L) least else (size.height * fraction.value).coerceAtLeast(least)
                                val width = size.width.coerceAtMost(MaxBarWidth.toPx())
                                val r = radius.toPx()
                                // Rounded at the top; the foot stands square on the line, clipped there.
                                clipRect {
                                    drawRoundRect(color.value, Offset((size.width - width) / 2f, size.height - shown), Size(width, shown + r), CornerRadius(r))
                                }
                            },
                    )
                }
            }
            Box(Modifier.padding(end = scale.room)) { TrendLabels(bars, ::isMarked, wide = wide, dense = dense, gap = gap) }
        }
        // The whole height over a bar and its label is the target, wider than the bar itself.
        Row(Modifier.matchParentSize().padding(end = scale.room).selectableGroup()) {
            bars.forEach { bar ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = bar.date == picked,
                            enabled = !bar.isFuture,
                            role = Role.RadioButton,
                            interactionSource = null,
                            indication = null,
                            onClick = { onPick(bar.date) },
                        )
                        .semantics { contentDescription = "${bar.spokenLabel}, ${speakReadingTime(bar.seconds)}" },
                )
            }
        }
    }
}

private val MaxBarWidth = 24.dp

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
private fun TrendLabels(bars: List<TrendBar>, isMarked: (TrendBar) -> Boolean, wide: Boolean, dense: Boolean, gap: Dp) {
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
                                color = labelColor(bar, isMarked(bar)),
                                fontWeight = if (isMarked(bar)) FontWeight.Bold else null,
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
                    color = labelColor(bar, isMarked(bar)),
                    fontWeight = if (isMarked(bar)) FontWeight.Bold else null,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun labelColor(bar: TrendBar, marked: Boolean): Color {
    val stack = YomuTheme.stack
    return when {
        marked -> stack.ink
        bar.isFuture -> stack.faint
        else -> stack.muted
    }
}

/** Lets a label be wider than its bar's slot (overhanging its neighbours). */
internal fun Modifier.wrapContentWidthUnbounded(centered: Boolean = true): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Constraints.Infinity))
        val width = constraints.maxWidth
        layout(width, placeable.height) {
            placeable.place(if (centered) (width - placeable.width) / 2 else 0, 0)
        }
    },
)

/** One fact: a value with its caption underneath. */
@Composable
private fun StatFact(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(text = value, style = StackType.Title, color = YomuTheme.stack.ink, maxLines = 1)
        Text(text = label, style = StackType.Value, color = YomuTheme.stack.muted, modifier = Modifier.padding(top = 2.dp))
    }
}

/** How you read, in short: runs of days, pace, the usual hour. What isn't known yet is left out. */
@Composable
internal fun FactsSection(stats: ReadingStats, habits: ReadingHabits, year: YearReading, bestDaySeconds: Long, wide: Boolean, modifier: Modifier = Modifier) {
    val hours24 = yomuUses24HourClock()
    val facts = listOfNotNull(
        formatDays(stats.currentStreakDays) to "in a row",
        formatDays(stats.longestStreakDays) to "longest run",
        habits.usualHour?.let { yomuClockHour(it, hours24) to "usual reading time" },
        formatReadingTime(bestDaySeconds, zero = "0 min") to "longest day",
        habits.pagesPerHour?.let { plural(it, "page") to "an hour" },
        year.pages?.let { "${formatGrouped(it.toLong())} ${if (it == 1) "page" else "pages"}" to "read in ${year.year}" },
    )
    val columns = when {
        LocalDensity.current.fontScale > 1.3f -> 1
        wide -> 3
        else -> 2
    }
    Column(modifier.fillMaxWidth()) {
        SectionHeading("How you read")
        facts.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { (value, label) -> StatFact(value, label, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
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
    coverWidth: Dp = 56.dp,
    onClick: (() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.yomuPressable(onClick = onClick, role = Role.Button, shape = RoundedCornerShape(16.dp), pressOutset = 8.dp, pressedScale = 1f) else Modifier)
            .heightIn(min = coverWidth * 1.5f + 20.dp)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (removed) RemovedBooksThumb(width = coverWidth) else CoverThumb(path = coverImagePath, title = title, width = coverWidth)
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

/** Follows its content's height, with room all round for the covers' shadows, which the change of size clips. */
@Composable
internal fun Modifier.animateSizeUnclipped(): Modifier = bleedHorizontally(CoverShadowReach)
    .layout { measurable, constraints ->
        val reach = CoverShadowReach.roundToPx()
        val placeable = measurable.measure(constraints)
        layout(placeable.width, (placeable.height - reach * 2).coerceAtLeast(0)) { placeable.place(0, -reach) }
    }
    .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
    .padding(CoverShadowReach)

/** As far as a small cover's shadow ([stackCoverShadow]) can be seen. */
private val CoverShadowReach = 24.dp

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
