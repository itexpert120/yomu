package com.itexpert120.yomu.feature.stats

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackColors
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.yomuPressable
import java.time.LocalDate

/** The one thing the page says first: what you finished this year, then those books' covers. */
@Composable
internal fun YearOverview(year: YearReading, gutter: Dp, onOpenBook: ((String) -> Unit)?, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    val time = formatYearTime(year.seconds)
    val count = year.finished.size
    // Until the year has a finished book, its time is the figure.
    val figure = if (count > 0) plural(count, "book") else time
    val caption = if (count > 0) "finished in ${year.year}, in $time" else "read in ${year.year}"
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = gutter).semantics(mergeDescendants = true) {
                heading()
                contentDescription = "$figure $caption"
            },
        ) {
            Text(figure, style = StackType.Figure, color = stack.ink)
            Text(caption, style = StackType.Body, color = stack.muted, modifier = Modifier.padding(top = 2.dp))
        }
        if (count > 0) {
            LazyRow(
                contentPadding = PaddingValues(start = gutter, end = gutter, top = 4.dp, bottom = CoverShadowRoom),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                items(year.finished, key = { it.bookId }) { book ->
                    CoverThumb(
                        path = book.coverImagePath,
                        title = book.title,
                        width = 72.dp,
                        modifier = Modifier
                            .then(if (onOpenBook != null) Modifier.yomuPressable(onClick = { onOpenBook(book.bookId) }, role = Role.Button, shape = ThumbShape, pressOutset = 0.dp) else Modifier)
                            .semantics { contentDescription = book.title },
                    )
                }
            }
        }
    }
}

/** "164 hours", "42 min": a year is told in whole hours. */
private fun formatYearTime(seconds: Long): String = if (seconds >= 3600L) plural((seconds + 1800) / 3600, "hour") else formatReadingTime(seconds, zero = "0 min")

/** Under a row of covers, so their shadow isn't cut off. */
private val CoverShadowRoom = 24.dp

private val Square = 14.dp
private val SquareGap = 3.dp
private val MonthLine = 20.dp

/**
 * "Days you read": a square a day, a column a week, darker the longer you read; it opens on today and
 * scrolls back to the first day. Tapping a square picks its day, which [picked] outlines.
 */
@Composable
internal fun ActivityGrid(weeks: List<ActivityWeek>, picked: LocalDate?, onPick: (LocalDate) -> Unit, gutter: Dp, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    val shades = remember(stack) { activityShades(stack) }
    val description = remember(weeks) {
        val recent = weeks.takeLast(26).flatMap { it.levels }.filterNotNull()
        "Days you read: ${recent.count { it > 0 }} of the last ${recent.size}"
    }
    Column(modifier.fillMaxWidth()) {
        // The legend goes under the heading when large text leaves it no room beside it.
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = gutter),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            SectionHeading("Days you read", Modifier.width(IntrinsicSize.Max).padding(end = 16.dp))
            Row(Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SquareGap)) {
                Text("Less", style = StackType.Caption, color = stack.muted, modifier = Modifier.padding(end = 3.dp))
                shades.forEach { shade -> Box(Modifier.size(10.dp).drawBehind { drawRoundRect(shade, cornerRadius = CornerRadius(2.5.dp.toPx())) }) }
                Text("More", style = StackType.Caption, color = stack.muted, modifier = Modifier.padding(start = 3.dp))
            }
        }
        BoxWithConstraints(Modifier.padding(top = 4.dp)) {
            // The exact days are in the chart below, which TalkBack reads one by one.
            val spoken = Modifier.clearAndSetSemantics { contentDescription = description }
            // Each column keeps its gap after the square, so the last square ends on the margin.
            val padding = PaddingValues(start = gutter, end = gutter - SquareGap)
            val fits = ((maxWidth - gutter * 2 + SquareGap) / (Square + SquareGap)).toInt().coerceAtLeast(1)
            val read = remember(weeks) { weeks.indexOfFirst { it.hasReading }.let { first -> if (first < 0) 0 else weeks.size - first } }
            if (read <= fits) {
                // All there is to see fits: the weeks share the width out, from margin to margin.
                Row(spoken.fillMaxWidth().padding(padding)) {
                    weeks.takeLast(fits).forEach { WeekColumn(it, picked, shades, stack.ink, onPick, Modifier.weight(1f)) }
                }
            } else {
                // Back to the first reading, laid out from today backwards, so it opens on today.
                val shown = remember(weeks, read) { weeks.takeLast(read).asReversed() }
                LazyRow(reverseLayout = true, contentPadding = padding, modifier = spoken) {
                    items(shown.size, key = { shown[it].start.toEpochDay() }) { index ->
                        WeekColumn(shown[index], picked, shades, stack.ink, onPick, Modifier.width(Square + SquareGap))
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekColumn(week: ActivityWeek, picked: LocalDate?, shades: List<Color>, ink: Color, onPick: (LocalDate) -> Unit, modifier: Modifier) {
    val pick by rememberUpdatedState(onPick)
    Column(modifier) {
        Box(Modifier.height(MonthLine)) {
            if (week.month != null) {
                Text(week.month, style = StackType.Caption, color = YomuTheme.stack.muted, softWrap = false, maxLines = 1, modifier = Modifier.wrapContentWidthUnbounded(centered = false))
            }
        }
        val pickedRow = picked?.let { it.toEpochDay() - week.start.toEpochDay() }?.takeIf { it in 0..6 }?.toInt()
        Spacer(
            Modifier
                .fillMaxWidth()
                .height((Square + SquareGap) * 7)
                .pointerInput(week) {
                    detectTapGestures { at ->
                        val row = (at.y / (size.height / 7f)).toInt().coerceIn(0, 6)
                        if (week.levels[row] != null) pick(week.start.plusDays(row.toLong()))
                    }
                }
                .drawBehind {
                    val side = Square.toPx()
                    val step = side + SquareGap.toPx()
                    val corner = CornerRadius(3.5.dp.toPx())
                    week.levels.forEachIndexed { row, level ->
                        if (level == null) return@forEachIndexed
                        val top = row * step
                        if (row == pickedRow) {
                            // The square steps in from its ring, so the ring shows on the darkest too.
                            val line = 1.5.dp.toPx()
                            val inset = 3.dp.toPx()
                            drawRoundRect(ink, Offset(line / 2, top + line / 2), Size(side - line, side - line), corner, style = Stroke(line))
                            drawRoundRect(shades[level], Offset(inset, top + inset), Size(side - inset * 2, side - inset * 2), CornerRadius(1.5.dp.toPx()))
                        } else {
                            drawRoundRect(shades[level], Offset(0f, top), Size(side, side), corner)
                        }
                    }
                },
        )
    }
}

/** Nothing, then four steps toward ink. */
private fun activityShades(stack: StackColors): List<Color> = listOf(stack.raised) + listOf(0.22f, 0.42f, 0.66f, 1f).map { lerp(stack.raised, stack.ink, it) }
