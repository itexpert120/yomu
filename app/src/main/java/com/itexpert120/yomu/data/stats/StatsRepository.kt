package com.itexpert120.yomu.data.stats

import androidx.room.withTransaction
import com.itexpert120.yomu.core.database.BookDao
import com.itexpert120.yomu.core.database.ReadingDayEntity
import com.itexpert120.yomu.core.database.ReadingSessionEntity
import com.itexpert120.yomu.core.database.ReadingTotalEntity
import com.itexpert120.yomu.core.database.ReadingWriteReceipt
import com.itexpert120.yomu.core.database.YomuDatabase
import com.itexpert120.yomu.core.model.BookId
import com.itexpert120.yomu.core.model.BookReadingTime
import com.itexpert120.yomu.core.model.DailyReading
import com.itexpert120.yomu.core.model.FinishedBook
import com.itexpert120.yomu.core.model.ManualStatus
import com.itexpert120.yomu.core.model.ReadingSessionItem
import com.itexpert120.yomu.core.model.ReadingStats
import com.itexpert120.yomu.core.model.ShelfStatus
import com.itexpert120.yomu.data.books.ChapterReading
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reading statistics and history. Each reading session is logged ([recordSession]) for the history
 * list, and the same write incrementally rolls up per-day totals so streaks/totals stay cheap. The
 * session and rollup are committed in one Room transaction so partial writes cannot diverge.
 *
 * Distributions (weekday, hour-of-day) and session aggregates derive from the session log; daily
 * trend + streaks + heatmap derive from the per-day rollup.
 */
@Singleton
class StatsRepository internal constructor(
    private val dao: BookDao,
    private val database: YomuDatabase,
    dates: Flow<LocalDate>,
    chaptersRead: Flow<Int> = ChapterReading(dao, database).observeReadCount(),
) {
    @Inject constructor(
        dao: BookDao,
        database: YomuDatabase,
        calendar: ReadingCalendar,
        chapterReading: ChapterReading,
    ) : this(dao, database, calendar.dates, chapterReading.observeReadCount())

    /** Total time spent reading a single book (seconds), as a live flow. */
    fun bookReadingSeconds(bookId: BookId): Flow<Long> = dao.observeBookReadingSeconds(bookId.value)
        .distinctUntilChanged()
        .onEach { lastReadingSeconds = bookId to it }

    /** [bookId]'s reading time if it was the one last observed, so reopening it needs no wait. */
    fun peekBookReadingSeconds(bookId: BookId): Long? = lastReadingSeconds?.takeIf { it.first == bookId }?.second

    @Volatile
    private var lastReadingSeconds: Pair<BookId, Long>? = null

    /** Logs a finished reading session and folds its time into the day it started. */
    suspend fun recordSession(
        bookId: BookId,
        startedAtMillis: Long,
        seconds: Long,
        operationId: String = UUID.randomUUID().toString(),
        pages: Double? = null,
    ) {
        if (seconds <= 0L) return
        database.withTransaction {
            insertSessionWithRollups(
                bookId = bookId.value,
                bookSha256 = dao.getBook(bookId.value)?.sha256,
                startedAtMillis = startedAtMillis,
                seconds = seconds,
                uuid = operationId,
                pages = pages,
            )
        }
    }

    /**
     * Folds in a session recorded on another device, exactly once (keyed by its [uuid]). [bookId]
     * is the local book, or a `sync:<sha256>` placeholder until that book is imported here.
     */
    suspend fun applySyncedSession(uuid: String, bookId: String, bookSha256: String, startedAtMillis: Long, seconds: Long, pages: Double? = null) {
        if (seconds <= 0L) return
        database.withTransaction {
            insertSessionWithRollups(bookId, bookSha256, startedAtMillis, seconds, uuid, pages)
        }
    }

    /** Must run inside a transaction. The receipt makes a retried or re-synced write a no-op. */
    private suspend fun insertSessionWithRollups(
        bookId: String,
        bookSha256: String?,
        startedAtMillis: Long,
        seconds: Long,
        uuid: String,
        pages: Double?,
    ) {
        if (dao.insertReadingWriteReceipt(ReadingWriteReceipt(uuid)) == -1L) return
        dao.insertReadingSession(
            ReadingSessionEntity(
                bookId = bookId,
                startedAt = startedAtMillis,
                seconds = seconds,
                uuid = uuid,
                bookSha256 = bookSha256,
                pages = pages,
            ),
        )
        // Bucket by the session's start day (local) so a session that crosses midnight isn't
        // misattributed to the flush time.
        val date = Instant.ofEpochMilli(startedAtMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toString()
        val current = dao.getReadingDaySeconds(date) ?: 0L
        dao.upsertReadingDay(ReadingDayEntity(date, current + seconds))
        val lifetime = dao.getReadingTotal(bookId)
        dao.upsertReadingTotal(
            ReadingTotalEntity(
                bookId,
                (lifetime?.seconds ?: 0L) + seconds,
                (lifetime?.sessionCount ?: 0) + 1,
                maxOf(lifetime?.longestSeconds ?: 0L, seconds),
            ),
        )
        // The prune sorts the whole table, so it only runs once the cap is overshot by some slack.
        if (dao.countReadingSessions() > MAX_RETAINED_SESSIONS + PRUNE_SLACK_SESSIONS) {
            dao.pruneReadingSessions(MAX_RETAINED_SESSIONS)
        }
    }

    // Day-derived figures recompute only when reading-day data actually changes (not on every book
    // or chapter edit), avoiding repeated date parsing + streak scans during active reading.
    private val dayStats: Flow<DayStats> = combine(dao.observeReadingDays(), dates) { days, today ->
        val active = days
            .filter { it.seconds > 0L }
            .mapNotNull { day ->
                runCatching { LocalDate.parse(day.date) }.getOrNull()?.let { it to day.seconds }
            }
        val activeDates = active.map { it.first }.toSortedSet()
        val total = days.sumOf { it.seconds }
        DayStats(
            totalSeconds = total,
            currentStreak = currentStreak(activeDates, today),
            longestStreak = longestStreak(activeDates),
            daysRead = activeDates.size,
            secondsLast7Days = total(active, 7, today),
            secondsLast30Days = total(active, 30, today),
        )
    }
        .distinctUntilChanged()

    // Session-derived aggregates: count / average / longest. Independent of the day rollup so they
    // recompute only when the session log changes.
    private val sessionStats: Flow<SessionStats> = dao.observeSessionAggregate()
        .map { aggregate ->
            SessionStats(
                count = aggregate.count,
                averageSeconds = aggregate.averageSeconds,
                longestSeconds = aggregate.longestSeconds,
                seconds = aggregate.seconds,
            )
        }
        .distinctUntilChanged()

    val stats: Flow<ReadingStats> = combine(
        dao.observeBooks(),
        dayStats,
        chaptersRead,
        sessionStats,
    ) { books, day, chaptersRead, session ->
        ReadingStats(
            totalReadingSeconds = day.totalSeconds,
            currentStreakDays = day.currentStreak,
            longestStreakDays = day.longestStreak,
            booksInLibrary = books.size,
            booksStarted = books.count { it.startedAt > 0L || it.lastOpenedAt > 0L },
            // On hold / Dropped books never count as finished, whatever their progress.
            booksFinished = books.count {
                ShelfStatus.of(it.progress, ManualStatus.fromStoredName(it.manualStatus)) == ShelfStatus.Finished
            },
            booksFinishedThisYear = LocalDate.now().year.let { year ->
                books.count {
                    it.finishedAt > 0L &&
                        Instant.ofEpochMilli(it.finishedAt).atZone(ZoneId.systemDefault()).year == year &&
                        ShelfStatus.of(it.progress, ManualStatus.fromStoredName(it.manualStatus)) == ShelfStatus.Finished
                }
            },
            chaptersRead = chaptersRead,
            sessionCount = session.count,
            averageSessionSeconds = session.averageSeconds,
            longestSessionSeconds = session.longestSeconds,
            historicalSessionDetailIncomplete = session.seconds < day.totalSeconds,
            daysRead = day.daysRead,
            averageSecondsPerActiveDay =
            if (day.daysRead > 0) day.totalSeconds / day.daysRead else 0L,
            secondsLast7Days = day.secondsLast7Days,
            secondsLast30Days = day.secondsLast30Days,
        )
    }

    /**
     * Seconds read on each day from the first day with reading (or today) up to today, oldest first
     * and zero-filled, for the dashboard's week and month pages.
     */
    val dailyReading: Flow<List<DailyReading>> = combine(dao.observeReadingDays(), dates) { days, today ->
        val byDate = days.associate { it.date to it.seconds }
        val start = days.asSequence()
            .filter { it.seconds > 0L }
            .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            .minOrNull()
            ?.takeIf { it.isBefore(today) }
            ?: today
        generateSequence(start) { it.plusDays(1) }
            .takeWhile { !it.isAfter(today) }
            .map { date -> date.toString().let { DailyReading(it, byDate[it] ?: 0L) } }
            .toList()
    }.distinctUntilChanged()

    /** Lifetime reading time per book, longest first, joined to current library metadata. */
    val bookReadingTimes: Flow<List<BookReadingTime>> = combine(
        dao.observeReadingTotals(),
        dao.observeBooks(),
    ) { totals, books ->
        val byId = books.associateBy { it.id }
        totals.map { total ->
            val book = byId[total.bookId]
            BookReadingTime(
                bookId = book?.id,
                title = book?.title ?: "Removed book",
                author = book?.author?.takeIf { it.isNotBlank() },
                coverImagePath = book?.coverImagePath,
                seconds = total.seconds,
                sessionCount = total.sessionCount,
            )
        }
    }.distinctUntilChanged()

    /** Every session still kept, newest first. */
    val sessions: Flow<List<ReadingSessionItem>> = combine(
        dao.observeRecentSessions(MAX_RETAINED_SESSIONS),
        dao.observeBooks(),
    ) { sessions, books ->
        val byId = books.associateBy { it.id }
        sessions.map {
            val book = byId[it.bookId]
            ReadingSessionItem(
                bookId = book?.id,
                bookTitle = book?.title ?: "Unknown book",
                coverImagePath = book?.coverImagePath,
                startedAt = it.startedAt,
                seconds = it.seconds,
                pages = it.pages,
            )
        }
    }.distinctUntilChanged()

    /** Books read to their end, latest first; On hold and Dropped ones never count. */
    val finishedBooks: Flow<List<FinishedBook>> = dao.observeBooks().map { books ->
        books
            .filter { it.finishedAt > 0L && ShelfStatus.of(it.progress, ManualStatus.fromStoredName(it.manualStatus)) == ShelfStatus.Finished }
            .sortedByDescending { it.finishedAt }
            .map { FinishedBook(it.id, it.title, it.coverImagePath, it.finishedAt) }
    }.distinctUntilChanged()

    private fun total(active: List<Pair<LocalDate, Long>>, windowDays: Int, today: LocalDate): Long {
        val cutoff = today.minusDays((windowDays - 1).toLong())
        return active.filter { !it.first.isBefore(cutoff) && !it.first.isAfter(today) }.sumOf { it.second }
    }

    /** Consecutive days with reading ending today (a day's grace if today hasn't been read yet). */
    private fun currentStreak(dates: Set<LocalDate>, today: LocalDate): Int {
        if (dates.isEmpty()) return 0
        var day = if (today in dates) today else today.minusDays(1)
        if (day !in dates) return 0
        var streak = 0
        while (day in dates) {
            streak++
            day = day.minusDays(1)
        }
        return streak
    }

    private fun longestStreak(dates: Set<LocalDate>): Int {
        var longest = 0
        var run = 0
        var previous: LocalDate? = null
        for (date in dates) {
            run = if (previous != null && previous.plusDays(1) == date) run + 1 else 1
            if (run > longest) longest = run
            previous = date
        }
        return longest
    }

    private data class DayStats(
        val totalSeconds: Long,
        val currentStreak: Int,
        val longestStreak: Int,
        val daysRead: Int,
        val secondsLast7Days: Long,
        val secondsLast30Days: Long,
    )

    private data class SessionStats(
        val count: Int,
        val averageSeconds: Long,
        val longestSeconds: Long,
        val seconds: Long,
    )

    private companion object {
        const val MAX_RETAINED_SESSIONS = 10_000
        const val PRUNE_SLACK_SESSIONS = 500
    }
}
