package com.itexpert120.yomu.core.model

/** Reading time for one calendar day, for the dashboard chart. [date] is ISO `yyyy-MM-dd`. */
data class DailyReading(
    val date: String,
    val seconds: Long,
)

/**
 * One past reading session, projected for the history list. [sessionCount] is >1 when several
 * short, close-together sessions of the same book were consolidated into one row for display.
 */
data class ReadingSessionItem(
    val bookId: String?,
    val bookTitle: String,
    val coverImagePath: String?,
    val startedAt: Long,
    val seconds: Long,
    val sessionCount: Int = 1,
    // Pages read on, or null where they weren't counted yet.
    val pages: Double? = null,
)

/** A book read to its end, and when. */
data class FinishedBook(
    val bookId: String,
    val title: String,
    val coverImagePath: String?,
    val finishedAt: Long,
)

/** Aggregate reading statistics surfaced on the Stats screen. */
data class ReadingStats(
    val historicalSessionDetailIncomplete: Boolean = false,
    val totalReadingSeconds: Long = 0L,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val booksInLibrary: Int = 0,
    val booksStarted: Int = 0,
    val booksFinished: Int = 0,
    // Finished books whose finish falls in the current calendar year.
    val booksFinishedThisYear: Int = 0,
    val chaptersRead: Int = 0,
    val sessionCount: Int = 0,
    val averageSessionSeconds: Long = 0L,
    val longestSessionSeconds: Long = 0L,
    val daysRead: Int = 0,
    val averageSecondsPerActiveDay: Long = 0L,
    val secondsLast7Days: Long = 0L,
    val secondsLast30Days: Long = 0L,
)

/**
 * Lifetime reading time for one book. [bookId]/[coverImagePath] are null and [title] is a
 * placeholder when the book has since been removed — its time still counts toward the total.
 */
data class BookReadingTime(
    val bookId: String?,
    val title: String,
    val author: String?,
    val coverImagePath: String?,
    val seconds: Long,
    val sessionCount: Int,
)
