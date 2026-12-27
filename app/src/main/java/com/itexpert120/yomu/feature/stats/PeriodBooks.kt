package com.itexpert120.yomu.feature.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.yomuClockRange
import com.itexpert120.yomu.core.designsystem.yomuClockTime
import com.itexpert120.yomu.core.designsystem.yomuUses24HourClock
import com.itexpert120.yomu.core.model.ReadingSessionItem
import java.time.LocalDate
import kotlin.math.roundToInt

private const val FirstBooks = 4

/** The books of the day, week or month the chart shows, the most read first; a day says when, too. */
@Composable
internal fun PeriodBooks(
    sessions: Map<LocalDate, List<ReadingSessionItem>>,
    start: LocalDate,
    end: LocalDate,
    seconds: Long,
    onOpenBook: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val current = PeriodRead(remember(sessions, start, end) { booksRead(sessions, start, end) }, start, end, seconds)
    val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val size = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    AnimatedContent(
        targetState = current,
        contentKey = { it.start to it.end },
        transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) using SizeTransform(clip = false) { _, _ -> size } },
        label = "periodBooks",
        modifier = modifier.fillMaxWidth(),
    ) { shown -> PeriodBookRows(shown, onOpenBook) }
}

/** What was read from [start] to [end]. */
private data class PeriodRead(val books: List<BookReading>, val start: LocalDate, val end: LocalDate, val seconds: Long)

@Composable
private fun PeriodBookRows(period: PeriodRead, onOpenBook: ((String) -> Unit)?) {
    val (books, start, end, seconds) = period
    var all by remember { mutableStateOf(false) }
    val oneDay = start == end
    val hours24 = yomuUses24HourClock()
    Column(Modifier.fillMaxWidth().animateSizeUnclipped()) {
        when {
            seconds == 0L && books.isEmpty() -> SectionEmpty(if (oneDay) "Nothing read this day." else "Nothing read yet.")
            books.isEmpty() -> SectionEmpty("This far back, only the time is kept.")
        }
        (if (all) books else books.take(FirstBooks)).forEach { book ->
            val pages = book.pages?.roundToInt()?.takeIf { it > 0 }?.let { plural(it, "page") }
            val time = formatReadingTime(book.seconds)
            StatsBookRow(
                title = book.title,
                supporting = listOfNotNull(
                    listOfNotNull(if (oneDay) formatSessionTimes(book.sessions, hours24) else null, pages).joinToString(", ").takeIf { it.isNotEmpty() },
                ),
                value = time,
                coverImagePath = book.coverImagePath,
                removed = book.bookId == null,
                spoken = listOfNotNull(book.title, speakReadingTime(book.seconds), pages).joinToString(", "),
                coverWidth = 40.dp,
                onClick = book.bookId?.let { id -> onOpenBook?.let { open -> { open(id) } } },
            )
        }
        if (books.size > FirstBooks) {
            SectionTextAction(text = if (all) "Show fewer" else "Show ${books.size - FirstBooks} more", onClick = { all = !all })
        }
    }
}

/** "8:12 – 8:44 PM" for one sitting, "from 8:12 AM" for several. */
private fun formatSessionTimes(sessions: List<ReadingSessionItem>, hours24: Boolean): String {
    val first = sessions.first()
    val start = clockTime(first.startedAt)
    return if (sessions.size == 1) {
        yomuClockRange(start, clockTime(first.startedAt + first.seconds * 1000), hours24)
    } else {
        "from ${yomuClockTime(start, hours24)}"
    }
}
