@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.app.navigation.LocalYomuNavigationBarShown
import com.itexpert120.yomu.core.designsystem.StackCompactHeader
import com.itexpert120.yomu.core.designsystem.StackHeaderFadeDistance
import com.itexpert120.yomu.core.designsystem.StackHeaderSnap
import com.itexpert120.yomu.core.designsystem.StackTitleRow
import com.itexpert120.yomu.core.designsystem.YomuAppSurface
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuEmptyState
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.rememberStackHeaderFling
import com.itexpert120.yomu.core.model.BookReadingTime
import com.itexpert120.yomu.core.model.DailyReading
import com.itexpert120.yomu.core.model.FinishedBook
import com.itexpert120.yomu.core.model.ReadingSessionItem
import com.itexpert120.yomu.core.model.ReadingStats
import java.time.LocalDate
import java.time.ZoneId

/** [onOpenLibrary] is the "no reading yet" state's way out; the state shows no button without it. */
@Composable
fun StatsRoute(onOpenLibrary: (() -> Unit)? = null, onOpenBook: ((String) -> Unit)? = null) {
    val viewModel: StatsViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(StatsPeriod.Week) }
    // The picked day; until one is picked, today, whichever day that comes to be.
    var pickedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    val today = state.trend.today
    StatsScreen(
        state = state,
        period = period,
        day = pickedDay?.let(LocalDate::ofEpochDay)?.coerceIn(state.trend.firstDay, today) ?: today,
        onPick = { next, day ->
            period = next
            pickedDay = day.takeIf { it != today }?.toEpochDay()
        },
        onRetry = viewModel::retry,
        onOpenLibrary = onOpenLibrary,
        onOpenBook = onOpenBook,
    )
}

private enum class StatsPhase { Loading, Error, Empty, Content }

private val StatsUiState.phase: StatsPhase
    get() = when {
        isLoading -> StatsPhase.Loading
        error != null -> StatsPhase.Error
        !stats.hasActivity && bookTimes.isEmpty() && year.finished.isEmpty() -> StatsPhase.Empty
        else -> StatsPhase.Content
    }

/**
 * Statistics: the year first (books finished, their covers), every day you read, then a day, week or
 * month at a time with the books it went to, how you read, and all time by book.
 */
@Composable
fun StatsScreen(
    state: StatsUiState,
    period: StatsPeriod,
    day: LocalDate,
    onPick: (StatsPeriod, LocalDate) -> Unit,
    onRetry: () -> Unit = {},
    onOpenLibrary: (() -> Unit)? = null,
    onOpenBook: ((String) -> Unit)? = null,
) {
    YomuAppSurface {
        val widthClass = YomuWidthClass.fromWidth(maxWidth)
        val wide = widthClass.isWide
        val gutter = if (wide) 40.dp else 24.dp
        val fade = fadeTransition()
        AnimatedContent(
            targetState = state.phase,
            transitionSpec = { fade },
            label = "statsPhase",
        ) { phase ->
            when (phase) {
                StatsPhase.Loading -> StatsSkeleton(gutter)

                StatsPhase.Error -> StatsStatePane(gutter) {
                    YomuEmptyState(
                        title = "Couldn’t load your reading history",
                        body = "Your books and progress are safe.",
                        actions = { YomuButton(text = "Try again", onClick = onRetry) },
                    )
                }

                StatsPhase.Empty -> StatsStatePane(gutter) {
                    YomuEmptyState(
                        title = "No reading time yet",
                        body = "The time you spend in each book will be here.",
                        actions = onOpenLibrary?.let { open -> { YomuButton(text = "Open library", onClick = open) } },
                    )
                }

                StatsPhase.Content -> StatsContent(state, period, day, onPick, onOpenBook, wide, widthClass.isExpanded, gutter)
            }
        }
    }
}

@Composable
private fun fadeTransition(): ContentTransform {
    val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    return remember(enter, exit) { fadeIn(enter) togetherWith fadeOut(exit) }
}

@Composable
private fun StatsContent(
    state: StatsUiState,
    period: StatsPeriod,
    day: LocalDate,
    onPick: (StatsPeriod, LocalDate) -> Unit,
    onOpenBook: ((String) -> Unit)?,
    wide: Boolean,
    sideBySide: Boolean,
    gutter: Dp,
    scroll: ScrollState = rememberScrollState(),
) {
    val navBottom = if (LocalYomuNavigationBarShown.current) {
        0.dp
    } else {
        WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    }
    val fadeDistance = with(LocalDensity.current) { StackHeaderFadeDistance.toPx() }
    val headerProgress = remember(scroll, fadeDistance) { { (scroll.value / fadeDistance).coerceIn(0f, 1f) } }
    StackHeaderSnap(scroll)
    val pager = rememberStatsPeriodPager(state.trend, byMonth = period == StatsPeriod.Month, day = day)
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll, flingBehavior = rememberStackHeaderFling(scroll))
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .padding(bottom = navBottom + 24.dp),
        ) {
            StackTitleRow(title = "Statistics", gutter = gutter, collapse = headerProgress)
            YearOverview(state.year, gutter, onOpenBook, Modifier.padding(top = 16.dp))
            ActivityGrid(
                weeks = state.activity,
                picked = day.takeIf { period == StatsPeriod.Day },
                onPick = { onPick(StatsPeriod.Day, it.coerceIn(state.trend.firstDay, state.trend.today)) },
                gutter = gutter,
                // The covers bring room of their own.
                modifier = Modifier.padding(top = if (state.year.finished.isEmpty()) 32.dp else 8.dp),
            )
            val books = @Composable { modifier: Modifier ->
                pager.current?.let { page ->
                    val shown = if (period == StatsPeriod.Day) state.trend.dayIn(page, day) else null
                    PeriodBooks(
                        sessions = state.sessions,
                        start = shown ?: page.start,
                        end = shown ?: page.end,
                        seconds = if (shown == null) page.seconds else page.bars.firstOrNull { it.date == shown }?.seconds ?: 0L,
                        onOpenBook = onOpenBook,
                        modifier = modifier,
                    )
                }
            }
            if (sideBySide) {
                Row(Modifier.padding(horizontal = gutter).padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                    PeriodOverview(pager, state.trend, period, day, onPick, wide = true, modifier = Modifier.weight(1.4f))
                    books(Modifier.weight(1f).padding(top = 8.dp))
                }
            } else {
                PeriodOverview(pager, state.trend, period, day, onPick, wide = wide, gutter = gutter, modifier = Modifier.padding(top = 28.dp))
                books(Modifier.padding(horizontal = gutter).padding(top = 12.dp))
            }
            FactsSection(
                stats = state.stats,
                habits = state.habits,
                year = state.year,
                bestDaySeconds = state.trend.bestDaySeconds,
                wide = wide,
                modifier = Modifier.padding(horizontal = gutter).padding(top = 24.dp),
            )
            BookTimeSection(state.bookTimes, state.tones, state.habits.paceByBook, onOpenBook, Modifier.padding(horizontal = gutter).padding(top = 16.dp))
        }
        StackCompactHeader(title = "Statistics", progress = headerProgress, gutter = gutter)
    }
}

/** Error and "no reading yet": the title, then the one message. */
@Composable
private fun StatsStatePane(gutter: Dp, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility),
    ) {
        StackTitleRow(title = "Statistics", gutter = gutter)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 120.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(Modifier.widthIn(max = 480.dp)) { content() }
        }
    }
}

/** Raised blocks where the year, its covers and the days are about to be. */
@Composable
private fun StatsSkeleton(gutter: Dp) {
    val block = Modifier
        .clip(RoundedCornerShape(8.dp))
        .background(YomuTheme.stack.raised)
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .clearAndSetSemantics { },
    ) {
        StackTitleRow(title = "Statistics", gutter = gutter)
        Column(Modifier.padding(horizontal = gutter).padding(top = 16.dp)) {
            Box(Modifier.padding(top = 6.dp).size(width = 180.dp, height = 40.dp).then(block))
            Box(Modifier.padding(top = 10.dp).size(width = 220.dp, height = 16.dp).then(block))
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(4) { Box(Modifier.size(width = 72.dp, height = 108.dp).then(block)) }
            }
            Box(Modifier.padding(top = 72.dp).fillMaxWidth().height(119.dp).then(block))
        }
    }
}

// --- Previews ---

private fun previewState(): StatsUiState {
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    val minutes = listOf(42, 25, 58, 30, 0, 64, 52)
    val days = (0 until 340).map { back ->
        val date = today.minusDays(back.toLong())
        val seconds = if (back < 7) minutes[6 - back] * 60L else ((back * 37) % 70).let { if (it < 12) 0L else it * 60L }
        DailyReading(date.toString(), seconds)
    }.reversed()
    fun at(daysBack: Long, hour: Int, minute: Int) = today.minusDays(daysBack).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    return StatsUiState(
        isLoading = false,
        stats = ReadingStats(
            totalReadingSeconds = 38 * 3600L + 12 * 60,
            currentStreakDays = 2,
            longestStreakDays = 14,
            booksInLibrary = 24,
            booksStarted = 9,
            booksFinished = 2,
            booksFinishedThisYear = 2,
            chaptersRead = 63,
            sessionCount = 104,
            averageSessionSeconds = 22 * 60L,
            longestSessionSeconds = 112 * 60L,
            daysRead = 61,
            averageSecondsPerActiveDay = 37 * 60L,
            secondsLast7Days = 4 * 3600L + 21 * 60,
            secondsLast30Days = 16 * 3600L + 5 * 60,
        ),
        bookTimes = listOf(
            BookReadingTime("1", "The Wind in the Willows", "Kenneth Grahame", null, 11 * 3600L + 5 * 60, 31),
            BookReadingTime("2", "Mrs. Dalloway", "Virginia Woolf", null, 6 * 3600L + 52 * 60, 18),
            BookReadingTime("3", "Frankenstein", "Mary Shelley", null, 6 * 3600L + 6 * 60, 17),
            BookReadingTime("4", "The Hound of the Baskervilles", "Arthur Conan Doyle", null, 5 * 3600L + 14 * 60, 12),
            BookReadingTime("5", "Pride and Prejudice", "Jane Austen", null, 3 * 3600L + 8 * 60, 9),
            BookReadingTime("6", "Anna Karenina", "Leo Tolstoy", null, 2 * 3600L + 20 * 60, 6),
            BookReadingTime(null, "Removed book", null, null, 40 * 60L, 3),
            BookReadingTime(null, "Removed book", null, null, 12 * 60L, 1),
        ),
        year = YearReading(today.year, (1..5).map { FinishedBook("f$it", "Book $it", null, at(it * 9L, 20, 0)) }, 164 * 3600L, 4_210),
        habits = ReadingHabits(pagesPerHour = 41, usualHour = 21, paceByBook = mapOf("1" to 44)),
        activity = activityWeeks(days, today),
        sessions = sessionsByDay(
            listOf(
                ReadingSessionItem("1", "The Wind in the Willows", null, at(0, 20, 12), 32 * 60L, pages = 21.0),
                ReadingSessionItem("3", "Frankenstein", null, at(0, 7, 30), 20 * 60L, pages = 12.0),
                ReadingSessionItem("1", "The Wind in the Willows", null, at(1, 21, 40), 44 * 60L),
            ),
        ),
        trend = buildStatsTrend(days),
    )
}

@Composable
private fun StatsPreview(state: StatsUiState, mode: YomuThemeMode = YomuThemeMode.Light, period: StatsPeriod = StatsPeriod.Week) {
    YomuDesignTheme(themeMode = mode) {
        StatsScreen(state = state, period = period, day = LocalDate.now(), onPick = { _, _ -> }, onOpenLibrary = {})
    }
}

@Preview(name = "Phone", widthDp = 390, heightDp = 1500)
@Composable
private fun StatsPhonePreview() = StatsPreview(previewState())

@Preview(name = "Phone dark", widthDp = 390, heightDp = 1500)
@Composable
private fun StatsPhoneDarkPreview() = StatsPreview(previewState(), YomuThemeMode.Dark)

@Preview(name = "Phone month", widthDp = 390, heightDp = 844)
@Composable
private fun StatsPhoneMonthPreview() = StatsPreview(previewState(), period = StatsPeriod.Month)

@Preview(name = "Phone month, black", widthDp = 390, heightDp = 844)
@Composable
private fun StatsPhoneMonthBlackPreview() = StatsPreview(previewState(), YomuThemeMode.Oled, StatsPeriod.Month)

@Preview(name = "Phone day", widthDp = 390, heightDp = 1500)
@Composable
private fun StatsPhoneDayPreview() = StatsPreview(previewState(), period = StatsPeriod.Day)

@Preview(name = "Loading", widthDp = 390, heightDp = 844)
@Composable
private fun StatsLoadingPreview() = StatsPreview(StatsUiState())

@Preview(name = "Empty", widthDp = 390, heightDp = 844)
@Composable
private fun StatsEmptyPreview() = StatsPreview(StatsUiState(isLoading = false))

@Preview(name = "Error dark", widthDp = 390, heightDp = 844)
@Composable
private fun StatsErrorPreview() = StatsPreview(StatsUiState(isLoading = false, error = "x"), YomuThemeMode.Dark)

@Preview(name = "Sections empty", widthDp = 390, heightDp = 1100)
@Composable
private fun StatsSectionsEmptyPreview() = StatsPreview(
    previewState().copy(sessions = emptyMap(), year = YearReading(), habits = ReadingHabits(), bookTimes = emptyList(), trend = buildStatsTrend(listOf(DailyReading(LocalDate.now().toString(), 0L)))),
)

@Preview(name = "Tablet", widthDp = 1200, heightDp = 800)
@Composable
private fun StatsTabletPreview() = StatsPreview(previewState())

@Preview(name = "Tablet dark", widthDp = 1200, heightDp = 800)
@Composable
private fun StatsTabletDarkPreview() = StatsPreview(previewState(), YomuThemeMode.Dark)

@Preview(name = "Tablet loading", widthDp = 1200, heightDp = 800)
@Composable
private fun StatsTabletLoadingPreview() = StatsPreview(StatsUiState())
