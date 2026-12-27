package com.itexpert120.yomu.feature.stats

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuNotice
import com.itexpert120.yomu.core.designsystem.YomuNoticeTone
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.model.ReadingSessionItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val HistoryFirst = 3
private const val HistoryPage = 12
private const val MergeGapSeconds = 20 * 60L
private const val ShortSessionSeconds = 3 * 60L

/**
 * Recent reading sessions, newest first, grouped by day. Short sessions of the same book close
 * together are shown as one row; the list grows a page at a time.
 */
@Composable
internal fun HistorySection(
    history: List<ReadingSessionItem>,
    historicalDetailIncomplete: Boolean,
    modifier: Modifier = Modifier,
) {
    val consolidated = remember(history) { consolidateSessions(history) }
    var visibleCount by rememberSaveable { mutableIntStateOf(HistoryFirst) }
    val byDay = remember(consolidated, visibleCount) {
        consolidated.take(visibleCount).groupBy { session ->
            Instant.ofEpochMilli(session.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
    ) {
        SectionHeading("Recent reading")
        if (consolidated.isEmpty()) {
            SectionEmpty("Each time you read will be here.")
        }
        val today = LocalDate.now()
        byDay.forEach { (day, sessions) ->
            HistoryDayHeader(day, today)
            sessions.forEach { session -> HistoryRow(session) }
        }
        if (consolidated.size > visibleCount) {
            SectionTextAction(
                text = "Show more",
                onClick = { visibleCount += HistoryPage },
            )
        }
        if (historicalDetailIncomplete) {
            SectionEmpty("Some older reading is kept only as daily totals, so it isn’t listed by book.")
        }
    }
}

@Composable
private fun HistoryDayHeader(day: LocalDate, today: LocalDate) {
    Text(
        text = formatDayHeader(day, today),
        style = StackType.Label,
        color = YomuTheme.stack.muted,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun HistoryRow(session: ReadingSessionItem) {
    // A consolidated row spans gaps, so it shows when it started rather than a range.
    val range = if (session.sessionCount > 1) formatClock(session.startedAt) else formatClockRange(session.startedAt, session.seconds)
    val removed = session.bookId == null
    val title = if (removed) "Removed book" else session.bookTitle
    StatsBookRow(
        title = title,
        supporting = listOf(range),
        value = formatMinutesRead(session.seconds),
        coverImagePath = session.coverImagePath,
        removed = removed,
        spoken = "$title, ${speakReadingTime(session.seconds)}, ${formatClock(session.startedAt)}",
    )
}

private fun formatMinutesRead(seconds: Long): String {
    val minutes = seconds / 60
    return if (minutes > 0) formatReadingTime(seconds) else "<1 min"
}

internal fun consolidateSessions(history: List<ReadingSessionItem>): List<ReadingSessionItem> {
    if (history.size < 2) return history
    val merged = mutableListOf<ReadingSessionItem>()
    var current = history.first()
    for (next in history.drop(1)) {
        val gapSeconds = current.startedAt / 1000 - (next.startedAt / 1000 + next.seconds)
        val bothShort = current.seconds <= ShortSessionSeconds && next.seconds <= ShortSessionSeconds
        // A removed book has no title or cover left to tell its sessions apart: a day's run of
        // them reads as one row.
        val bothRemoved = current.bookId == null && next.bookId == null && sameDay(current.startedAt, next.startedAt)
        current = if (
            bothRemoved ||
            (
                current.bookId != null &&
                    current.bookId == next.bookId &&
                    bothShort &&
                    gapSeconds <= MergeGapSeconds
                )
        ) {
            current.copy(
                seconds = current.seconds + next.seconds,
                sessionCount = current.sessionCount + next.sessionCount,
            )
        } else {
            merged += current
            next
        }
    }
    merged += current
    return merged
}

private fun sameDay(a: Long, b: Long): Boolean {
    val zone = ZoneId.systemDefault()
    return Instant.ofEpochMilli(a).atZone(zone).toLocalDate() == Instant.ofEpochMilli(b).atZone(zone).toLocalDate()
}
