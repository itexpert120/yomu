package com.itexpert120.yomu.feature.stats

import com.itexpert120.yomu.core.model.DailyReading
import com.itexpert120.yomu.core.model.ReadingSessionItem
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class DayPartsTest {
    private val day = LocalDate.of(2026, 12, 23)

    private fun session(book: String?, hour: Int, seconds: Long, on: LocalDate = day) = ReadingSessionItem(
        bookId = book,
        bookTitle = book.orEmpty(),
        coverImagePath = book,
        startedAt = on.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        seconds = seconds,
    )

    @Test
    fun `a day is split by book, the most read first`() {
        val tones = mapOf("a" to 1, "b" to 2)
        val parts = dayParts(listOf(session("a", 8, 60), session("b", 9, 300), session("a", 20, 120), session(null, 21, 30)), ZoneOffset.UTC) { tones[it] }
        assertEquals(listOf(TrendPart(2, 300), TrendPart(1, 180), TrendPart(null, 30)), parts[day])
    }

    @Test
    fun `bars carry their day's parts`() {
        val parts = mapOf(day to listOf(TrendPart(7, 600)))
        val trend = buildStatsTrend(listOf(DailyReading(day.toString(), 600)), Locale.UK, parts)
        assertEquals(listOf(TrendPart(7, 600)), trend.weeks.last().bars.single { it.isCurrent }.parts)
        assertEquals(listOf(TrendPart(7, 600)), trend.months.last().bars.single { it.isCurrent }.parts)
    }
}
