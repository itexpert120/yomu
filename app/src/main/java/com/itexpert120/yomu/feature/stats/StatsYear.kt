package com.itexpert120.yomu.feature.stats

import androidx.compose.runtime.Immutable
import com.itexpert120.yomu.core.model.DailyReading
import com.itexpert120.yomu.core.model.FinishedBook
import com.itexpert120.yomu.core.model.ReadingSessionItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

/** The year so far: the books finished in it (latest first), its reading time and its pages. */
@Immutable
data class YearReading(
    val year: Int = LocalDate.now().year,
    val finished: List<FinishedBook> = emptyList(),
    val seconds: Long = 0L,
    // Null until a session has counted its pages.
    val pages: Int? = null,
)

/** How you read: what the sessions say about pace and time of day. Null until there is enough to go on. */
@Immutable
data class ReadingHabits(
    val pagesPerHour: Int? = null,
    // The hour of the day (0..23) most of the reading gathers around.
    val usualHour: Int? = null,
    val paceByBook: Map<String, Int> = emptyMap(),
)

/** One column of "Days you read": a week from its first day, each day 0 (nothing) to 4, or null still to come. */
@Immutable
data class ActivityWeek(val start: LocalDate, val levels: List<Int?>, val month: String?) {
    val hasReading: Boolean get() = levels.any { it != null && it > 0 }
}

/** One book's part of a day, week or month. */
@Immutable
data class BookReading(
    // Null once the book has been removed.
    val bookId: String?,
    val title: String,
    val coverImagePath: String?,
    val seconds: Long,
    val pages: Double?,
    val sessions: List<ReadingSessionItem>,
)

internal fun yearReading(
    today: LocalDate,
    finished: List<FinishedBook>,
    days: List<DailyReading>,
    sessions: List<ReadingSessionItem>,
    zone: ZoneId = ZoneId.systemDefault(),
): YearReading = YearReading(
    year = today.year,
    finished = finished.filter { dateOf(it.finishedAt, zone).year == today.year },
    seconds = days.sumOf { if (it.date.startsWith("${today.year}-")) it.seconds else 0L },
    pages = sessions.filter { it.pages != null && dateOf(it.startedAt, zone).year == today.year }
        .takeIf { it.isNotEmpty() }
        ?.sumOf { it.pages ?: 0.0 }
        ?.roundToInt()
        ?.takeIf { it > 0 },
)

internal fun readingHabits(sessions: List<ReadingSessionItem>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): ReadingHabits {
    val counted = sessions.filter { it.pages != null }
    return ReadingHabits(
        pagesPerHour = pace(counted),
        usualHour = usualHour(sessions.filter { dateOf(it.startedAt, zone).isAfter(today.minusDays(HABIT_DAYS)) }, zone),
        paceByBook = counted.filter { it.bookId != null }.groupBy { it.bookId!! }.mapNotNull { (id, times) -> pace(times)?.let { id to it } }.toMap(),
    )
}

/** Pages an hour over [sessions], once there is a quarter of an hour to go on. */
private fun pace(sessions: List<ReadingSessionItem>): Int? {
    val seconds = sessions.sumOf { it.seconds }
    if (seconds < MIN_PACE_SECONDS) return null
    return (sessions.sumOf { it.pages ?: 0.0 } / (seconds / 3600.0)).roundToInt().takeIf { it > 0 }
}

/** The hour in the middle of the three that hold the most reading, once there are a few days of it. */
private fun usualHour(sessions: List<ReadingSessionItem>, zone: ZoneId): Int? {
    if (sessions.map { dateOf(it.startedAt, zone) }.distinct().size < MIN_HABIT_DAYS) return null
    val byHour = LongArray(24)
    sessions.forEach { session ->
        // Split over the clock hours it ran through.
        var at = Instant.ofEpochMilli(session.startedAt).atZone(zone)
        var left = session.seconds
        while (left > 0) {
            val inHour = minOf(left, 3600L - at.minute * 60L - at.second)
            byHour[at.hour] += inHour
            left -= inHour
            at = at.plusSeconds(inHour)
        }
    }
    return (0 until 24).maxBy { hour -> byHour[(hour + 23) % 24] + 2 * byHour[hour] + byHour[(hour + 1) % 24] }
}

/** Every week from the first with reading (and at least [atLeast] of them, to fill a wide window) to this one, oldest first. */
internal fun activityWeeks(days: List<DailyReading>, today: LocalDate, atLeast: Int = MIN_WEEKS, locale: Locale = Locale.getDefault()): List<ActivityWeek> {
    val byDate = days.associate { it.date to it.seconds }
    val firstDay = TemporalAdjusters.previousOrSame(WeekFields.of(locale).firstDayOfWeek)
    val thisWeek = today.with(firstDay)
    val first = days.firstOrNull { it.seconds > 0L }?.let { LocalDate.parse(it.date).with(firstDay) } ?: thisWeek
    val monthName = DateTimeFormatter.ofPattern("LLL", locale)
    val monthYear = DateTimeFormatter.ofPattern("LLL yyyy", locale)
    return generateSequence(minOf(first, thisWeek.minusWeeks(atLeast - 1L))) { it.plusWeeks(1) }
        .takeWhile { !it.isAfter(thisWeek) }
        .map { start ->
            val opens = (0L..6L).map(start::plusDays).firstOrNull { it.dayOfMonth == 1 && !it.isAfter(today) }
            ActivityWeek(
                start = start,
                levels = (0L..6L).map { start.plusDays(it) }.map { if (it.isAfter(today)) null else activityLevel(byDate[it.toString()] ?: 0L) },
                // January says which year begins.
                month = opens?.let { if (it.monthValue == 1) monthYear.format(it) else monthName.format(it) },
            )
        }
        .toList()
}

/** Fixed steps, so a square means the same on every day: any reading, 15 minutes, half an hour, an hour. */
internal fun activityLevel(seconds: Long): Int = when {
    seconds <= 0L -> 0
    seconds < 15 * 60L -> 1
    seconds < 30 * 60L -> 2
    seconds < 60 * 60L -> 3
    else -> 4
}

/** The books read from [start] to [end], the most read first. */
internal fun booksRead(sessions: Map<LocalDate, List<ReadingSessionItem>>, start: LocalDate, end: LocalDate): List<BookReading> = generateSequence(start) { it.plusDays(1) }
    .takeWhile { !it.isAfter(end) }
    .flatMap { sessions[it].orEmpty() }
    .groupBy { it.bookId }
    .map { (id, times) ->
        BookReading(
            bookId = id,
            title = if (id == null) "Removed books" else times.first().bookTitle,
            coverImagePath = times.first().coverImagePath,
            seconds = times.sumOf { it.seconds },
            pages = times.mapNotNull { it.pages }.takeIf { it.isNotEmpty() }?.sum(),
            sessions = times.sortedBy { it.startedAt },
        )
    }
    .sortedByDescending { it.seconds }

internal fun sessionsByDay(sessions: List<ReadingSessionItem>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, List<ReadingSessionItem>> = sessions.groupBy { dateOf(it.startedAt, zone) }

private fun dateOf(millis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

private const val HABIT_DAYS = 90L
private const val MIN_HABIT_DAYS = 5
private const val MIN_PACE_SECONDS = 15 * 60L

private const val MIN_WEEKS = 80
