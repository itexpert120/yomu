package com.itexpert120.yomu.feature.stats

import com.itexpert120.yomu.core.model.DailyReading
import com.itexpert120.yomu.core.model.FinishedBook
import com.itexpert120.yomu.core.model.ReadingSessionItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class StatsYearTest {
    // A Wednesday.
    private val today = LocalDate.of(2026, 12, 23)
    private val zone = ZoneOffset.UTC

    private fun at(date: LocalDate, hour: Int, minute: Int = 0) = date.atTime(hour, minute).toInstant(zone).toEpochMilli()

    private fun session(book: String?, date: LocalDate, hour: Int, seconds: Long, pages: Double? = null, minute: Int = 0) = ReadingSessionItem(book, book.orEmpty(), null, at(date, hour, minute), seconds, pages = pages)

    @Test
    fun `the year holds only its own books, time and pages`() {
        val lastYear = LocalDate.of(2025, 12, 31)
        val year = yearReading(
            today,
            finished = listOf(FinishedBook("a", "A", null, at(today, 9)), FinishedBook("b", "B", null, at(lastYear, 23))),
            days = listOf(DailyReading("2025-12-31", 600), DailyReading("2026-01-01", 60), DailyReading("2026-12-23", 120)),
            sessions = listOf(session("a", today, 9, 60, 3.4), session("a", today, 10, 60), session("b", lastYear, 9, 60, 50.0)),
            zone = zone,
        )
        assertEquals(listOf("a"), year.finished.map { it.bookId })
        assertEquals(180L, year.seconds)
        assertEquals(3, year.pages)
    }

    @Test
    fun `pace counts only sessions that counted their pages`() {
        val habits = readingHabits(
            listOf(session("a", today, 9, 1800, 20.0), session("a", today, 11, 3600), session("b", today, 12, 600, 10.0)),
            today,
            zone,
        )
        assertEquals(45, habits.pagesPerHour) // 30 pages in 40 minutes
        assertEquals(mapOf("a" to 40), habits.paceByBook) // ten minutes of b is too little to go on
    }

    @Test
    fun `the usual hour needs a few days and splits a session over its hours`() {
        val few = (0L..3L).map { session("a", today.minusDays(it), 21, 1200) }
        assertNull(readingHabits(few, today, zone).usualHour)
        // From 20:30 for two hours, every evening: 20 has 30 minutes, 21 an hour, 22 half an hour.
        val evenings = (0L..5L).map { session("a", today.minusDays(it), 20, 7200, minute = 30) }
        assertEquals(21, readingHabits(evenings, today, zone).usualHour)
    }

    @Test
    fun `reading round midnight has one usual hour`() {
        val nights = (0L..5L).map { session("a", today.minusDays(it), 23, 7200) }
        assertEquals(0, readingHabits(nights + session("a", today, 1, 600), today, zone).usualHour)
    }

    @Test
    fun `the squares run by week to today, the days to come left out`() {
        val weeks = activityWeeks(listOf(DailyReading("2026-12-21", 7200), DailyReading("2026-12-23", 60)), today, atLeast = 5, locale = Locale.UK)
        assertEquals(5, weeks.size)
        assertEquals(LocalDate.of(2026, 12, 21), weeks.last().start)
        assertEquals(listOf(4, 0, 1, null, null, null, null), weeks.last().levels)
        assertEquals(listOf(null, "Dec", null, null, null), weeks.map { it.month })
    }

    @Test
    fun `a period's books, the most read first`() {
        val sessions = sessionsByDay(
            listOf(session("a", today, 9, 60, 1.0), session("b", today, 10, 600), session("a", today.minusDays(1), 9, 700, 2.0), session("c", today.minusDays(9), 9, 60)),
            zone,
        )
        val week = booksRead(sessions, today.minusDays(6), today)
        assertEquals(listOf("a" to 760L, "b" to 600L), week.map { it.bookId to it.seconds })
        assertEquals(3.0, week.first().pages!!, 0.0)
        assertNull(week.last().pages)
        assertEquals(listOf("b", "a"), booksRead(sessions, today, today).map { it.bookId })
    }

    @Test
    fun `a swipe keeps the weekday, within the days that can be picked`() {
        val days = (0L..20L).map { DailyReading(today.minusDays(20 - it).toString(), 60) } // from Thu 3 Dec
        val trend = buildStatsTrend(days, Locale.UK)
        val lastWeek = trend.weeks[trend.weeks.size - 2]
        assertEquals(LocalDate.of(2026, 12, 16), trend.dayIn(lastWeek, today))
        assertEquals(today, trend.dayIn(trend.weeks.last(), LocalDate.of(2026, 12, 20))) // Sunday hasn't come
        assertEquals(LocalDate.of(2026, 12, 3), trend.dayIn(trend.weeks.first(), LocalDate.of(2026, 12, 8))) // before the first day
        assertEquals(trend.weeks.lastIndex, trend.weeks.indexOf(today))
        assertEquals(0, trend.weeks.indexOf(LocalDate.of(2026, 12, 4)))
    }
}
