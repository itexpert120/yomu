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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.app.navigation.LocalYomuNavigationBarShown
import com.itexpert120.yomu.core.designsystem.StackCompactHeader
import com.itexpert120.yomu.core.designsystem.StackCompactHeaderHeight
import com.itexpert120.yomu.core.designsystem.StackHeaderFadeDistance
import com.itexpert120.yomu.core.designsystem.StackHeaderSnap
import com.itexpert120.yomu.core.designsystem.StackTitleRow
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuAppSurface
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuEmptyState
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.rememberStackHeaderFling
import com.itexpert120.yomu.core.designsystem.stackPinnedEdgeFade
import com.itexpert120.yomu.core.designsystem.yomuScrollEdgeRule
import com.itexpert120.yomu.core.model.BookReadingTime
import com.itexpert120.yomu.core.model.DailyReading
import com.itexpert120.yomu.core.model.ReadingSessionItem
import com.itexpert120.yomu.core.model.ReadingStats
import java.time.LocalDate
import java.time.ZoneId

/** [onOpenLibrary] is the "no reading yet" state's way out; the state shows no button without it. */
@Composable
fun StatsRoute(onOpenLibrary: (() -> Unit)? = null) {
    val viewModel: StatsViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(StatsPeriod.Week) }
    StatsScreen(
        state = state,
        period = period,
        onPeriodChange = { period = it },
        onRetry = viewModel::retry,
        onOpenLibrary = onOpenLibrary,
    )
}

private enum class StatsPhase { Loading, Error, Empty, Content }

private val StatsUiState.phase: StatsPhase
    get() = when {
        isLoading -> StatsPhase.Loading
        error != null -> StatsPhase.Error
        !stats.hasActivity && bookTimes.isEmpty() && history.isEmpty() -> StatsPhase.Empty
        else -> StatsPhase.Content
    }

/**
 * Statistics: how long you read this week or month and its chart, three facts, then the books the
 * time went to and the last few times you read. One plain column on the page at every width.
 */
@Composable
fun StatsScreen(
    state: StatsUiState,
    period: StatsPeriod,
    onPeriodChange: (StatsPeriod) -> Unit,
    onRetry: () -> Unit = {},
    onOpenLibrary: (() -> Unit)? = null,
) {
    YomuAppSurface {
        val wide = YomuWidthClass.fromWidth(maxWidth).isWide
        val gutter = if (wide) 40.dp else 24.dp
        val fade = fadeTransition()
        AnimatedContent(
            targetState = state.phase,
            transitionSpec = { fade },
            label = "statsPhase",
        ) { phase ->
            when (phase) {
                StatsPhase.Loading -> StatsSkeleton(period, onPeriodChange, wide, gutter)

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

                StatsPhase.Content -> StatsContent(state, period, onPeriodChange, wide, gutter)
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

/** The title row with the Week / Month choice; its track ends 12dp short of the content's edge. */
@Composable
private fun StatsTitle(
    period: StatsPeriod?,
    onPeriodChange: (StatsPeriod) -> Unit,
    gutter: Dp,
    collapse: (() -> Float)? = null,
) {
    StackTitleRow(
        title = "Statistics",
        gutter = gutter,
        endPadding = gutter - 12.dp,
        collapse = collapse,
        actions = period?.let { { PeriodPicker(selected = it, onSelect = onPeriodChange) } },
    )
}

@Composable
private fun StatsContent(
    state: StatsUiState,
    period: StatsPeriod,
    onPeriodChange: (StatsPeriod) -> Unit,
    wide: Boolean,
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
    val pager = rememberStatsPeriodPager(state.trend, period)
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll, flingBehavior = rememberStackHeaderFling(scroll))
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .padding(bottom = navBottom + 24.dp),
        ) {
            StatsTitle(period, onPeriodChange, gutter, collapse = headerProgress)
            PeriodOverview(pager, wide = wide, gutter = gutter, modifier = Modifier.padding(top = 20.dp))
            FactsRow(
                stats = state.stats,
                bestDaySeconds = state.trend.bestDaySeconds,
                modifier = Modifier.padding(horizontal = gutter).padding(top = if (wide) 32.dp else 28.dp),
            )
            BookTimeSection(state.bookTimes, Modifier.padding(horizontal = gutter).padding(top = 22.dp))
            HistorySection(
                history = state.history,
                historicalDetailIncomplete = state.stats.historicalSessionDetailIncomplete,
                modifier = Modifier.padding(horizontal = gutter).padding(top = 12.dp),
            )
        }
        StackCompactHeader(
            title = "Statistics",
            progress = headerProgress,
            gutter = gutter,
            endPadding = gutter - 12.dp,
            actions = { PeriodPicker(selected = period, onSelect = onPeriodChange, compact = true) },
        )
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
        StatsTitle(period = null, onPeriodChange = {}, gutter = gutter)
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

/** Raised blocks where the figure, the chart and the facts are about to be. */
@Composable
private fun StatsSkeleton(period: StatsPeriod, onPeriodChange: (StatsPeriod) -> Unit, wide: Boolean, gutter: Dp) {
    val block = Modifier
        .clip(RoundedCornerShape(8.dp))
        .background(YomuTheme.stack.raised)
    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .clearAndSetSemantics { },
    ) {
        StatsTitle(period, onPeriodChange, gutter)
        Column(Modifier.padding(horizontal = gutter).padding(top = 20.dp)) {
            Box(Modifier.padding(top = 6.dp).size(width = 200.dp, height = 36.dp).then(block))
            Box(Modifier.padding(top = 14.dp).size(width = 160.dp, height = 14.dp).then(block))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp)
                    .height(if (wide) 220.dp else 150.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                listOf(0.6f, 0.4f, 0.8f, 0.5f, 0.3f, 0.9f, 0.7f).forEach { fraction ->
                    Box(Modifier.weight(1f).fillMaxHeight(fraction).then(block))
                }
            }
            Row(Modifier.padding(top = 56.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) { Box(Modifier.weight(1f).height(40.dp).then(block)) }
            }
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
            estimatedWordsRead = 412_000,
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
        history = listOf(
            ReadingSessionItem("1", "The Wind in the Willows", null, at(0, 20, 12), 32 * 60L),
            ReadingSessionItem("3", "Frankenstein", null, at(0, 7, 30), 20 * 60L),
            ReadingSessionItem("1", "The Wind in the Willows", null, at(1, 21, 40), 44 * 60L),
            ReadingSessionItem("5", "Pride and Prejudice", null, at(3, 15, 5), 21 * 60L, sessionCount = 3),
            ReadingSessionItem("1", "The Wind in the Willows", null, at(3, 10, 2), 43 * 60L),
        ),
        trend = buildStatsTrend(days),
    )
}

@Composable
private fun StatsPreview(state: StatsUiState, mode: YomuThemeMode = YomuThemeMode.Light, period: StatsPeriod = StatsPeriod.Week) {
    YomuDesignTheme(themeMode = mode) {
        StatsScreen(state = state, period = period, onPeriodChange = {}, onOpenLibrary = {})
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
    previewState().copy(history = emptyList(), bookTimes = emptyList(), trend = buildStatsTrend(listOf(DailyReading(LocalDate.now().toString(), 0L)))),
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
