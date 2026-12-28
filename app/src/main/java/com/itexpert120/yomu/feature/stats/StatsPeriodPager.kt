package com.itexpert120.yomu.feature.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

/**
 * Which week or month the dashboard shows: a pager over [pages] (oldest first). A day is picked within
 * its week, so Day and Week share one. Swiping the figure and chart moves through past periods.
 */
@Stable
internal class StatsPeriodPager(
    val byMonth: Boolean,
    private val trend: () -> StatsTrend,
    val pagerState: PagerState,
) {
    val pages: List<StatsPage> get() = trend().pages(if (byMonth) StatsPeriod.Month else StatsPeriod.Week)

    /** The page that is (mostly) on screen; follows a swipe past its halfway point. */
    val current: StatsPage? get() = pages.getOrNull(pagerState.currentPage)

    /** The finger moved the pages since a day was last picked: only then does the page decide the day. */
    var swiped = false

    /** Goes to the page of [date], also from halfway to another one, when a pick interrupts the last. */
    suspend fun show(date: LocalDate, animate: Boolean, spec: AnimationSpec<Float>) {
        swiped = false
        val page = pages.indexOf(date)
        if (page < 0 || (page == pagerState.currentPage && abs(pagerState.currentPageOffsetFraction) < 0.001f)) return
        if (animate) pagerState.animateScrollToPage(page, animationSpec = spec) else pagerState.scrollToPage(page)
    }
}

/** Opens on the page holding [day]. */
@Composable
internal fun rememberStatsPeriodPager(trend: StatsTrend, byMonth: Boolean, day: LocalDate): StatsPeriodPager {
    val latest = rememberUpdatedState(trend)
    val period = if (byMonth) StatsPeriod.Month else StatsPeriod.Week
    val pages = trend.pages(period)
    // A new pager for weeks and for months: each opens where the other was.
    val pagerState = key(byMonth) {
        rememberPagerState(initialPage = pages.indexOf(day).coerceAtLeast(0)) { latest.value.pages(period).size }
    }
    // When a new week or month begins while the latest is shown, follow it there.
    var knownCount by remember(pagerState) { mutableIntStateOf(pages.size) }
    LaunchedEffect(pagerState, pages.size) {
        val wasLatest = pagerState.currentPage >= knownCount - 1
        if (pages.size > knownCount && wasLatest) pagerState.scrollToPage(pages.size - 1)
        knownCount = pages.size
    }
    return remember(byMonth, pagerState) { StatsPeriodPager(byMonth, { latest.value }, pagerState) }
}

/**
 * Day, Week or Month with arrows to the one before and after, then the figure and its chart, paging
 * together with the finger. Tapping a bar picks its day. Weeks and months cross-fade. [gutter] is the
 * screen's side margin: pages span the full width and slide out past it, so none is cut off at the margin.
 */
@Composable
internal fun PeriodOverview(
    pager: StatsPeriodPager,
    trend: StatsTrend,
    period: StatsPeriod,
    day: LocalDate,
    onPick: (StatsPeriod, LocalDate) -> Unit,
    wide: Boolean,
    modifier: Modifier = Modifier,
    gutter: Dp = 0.dp,
) {
    val enter = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val exit = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val move = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val animate = yomuAnimationsEnabled()
    // A day picked elsewhere (the squares, the arrows) brings its week along; a swipe takes the day along.
    if (period == StatsPeriod.Day) {
        LaunchedEffect(pager, day) { pager.show(day, animate, move) }
        val latestDay by rememberUpdatedState(day)
        val latestTrend by rememberUpdatedState(trend)
        val latestPick by rememberUpdatedState(onPick)
        LaunchedEffect(pager) {
            pager.pagerState.interactionSource.interactions.collect { if (it is DragInteraction.Start) pager.swiped = true }
        }
        LaunchedEffect(pager) {
            snapshotFlow { pager.pagerState.settledPage }.drop(1).collect {
                // A slide cut short by the next pick settles too, on a page nobody chose.
                if (!pager.swiped) return@collect
                val page = pager.pages.getOrNull(it) ?: return@collect
                val shown = latestTrend.dayIn(page, latestDay)
                if (shown != latestDay) latestPick(StatsPeriod.Day, shown)
            }
        }
    }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().padding(start = gutter, end = (gutter - 12.dp).coerceAtLeast(0.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PeriodPicker(
                selected = period,
                onSelect = { next ->
                    // The new one opens where this one was: at today, or at the end of what was shown.
                    val page = pager.current
                    val anchor = if (period == StatsPeriod.Day || page == null) day else minOf(page.end, trend.today)
                    onPick(next, anchor)
                },
            )
            Spacer(Modifier.weight(1f))
            PeriodArrows(pager, trend, period, day, onPick)
        }
        AnimatedContent(
            targetState = pager,
            contentKey = { it.byMonth },
            transitionSpec = { fadeIn(enter) togetherWith fadeOut(exit) },
            label = "statsPeriod",
            modifier = Modifier.padding(top = 20.dp),
        ) { shown ->
            HorizontalPager(
                state = shown.pagerState,
                contentPadding = PaddingValues(horizontal = gutter),
                // The neighbouring page starts just past the screen edge, so nothing peeks in.
                pageSpacing = gutter.coerceAtLeast(24.dp),
                beyondViewportPageCount = 1,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth(),
            ) { index ->
                val page = shown.pages.getOrNull(index) ?: return@HorizontalPager
                val picked = if (period == StatsPeriod.Day && !shown.byMonth) trend.dayIn(page, day) else null
                Column(Modifier.fillMaxWidth()) {
                    PeriodFigure(page = page, day = picked, today = trend.today)
                    TrendChart(
                        bars = page.bars,
                        picked = picked,
                        dense = shown.byMonth,
                        wide = wide,
                        onPick = { onPick(StatsPeriod.Day, it) },
                        modifier = Modifier.padding(top = 20.dp),
                    )
                }
            }
        }
    }
}

/** Back to the previous day, week or month, on to the next; each fades where it leads nowhere. */
@Composable
private fun PeriodArrows(pager: StatsPeriodPager, trend: StatsTrend, period: StatsPeriod, day: LocalDate, onPick: (StatsPeriod, LocalDate) -> Unit) {
    val scope = rememberCoroutineScope()
    val state = pager.pagerState
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val animate = yomuAnimationsEnabled()
    val byDay = period == StatsPeriod.Day
    val pageBack by remember(state) { derivedStateOf { state.currentPage > 0 } }
    val pageOn by remember(state) { derivedStateOf { state.currentPage < state.pageCount - 1 } }
    val noun = period.label.lowercase()
    fun go(step: Int) {
        if (byDay) {
            onPick(StatsPeriod.Day, day.plusDays(step.toLong()))
        } else {
            scope.launch {
                val page = state.currentPage + step
                if (animate) state.animateScrollToPage(page, animationSpec = spec) else state.scrollToPage(page)
            }
        }
    }
    Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        PeriodArrow(enabled = if (byDay) day > trend.firstDay else pageBack, onClick = { go(-1) }, description = "Previous $noun", next = false)
        PeriodArrow(enabled = if (byDay) day < trend.today else pageOn, onClick = { go(1) }, description = "Next $noun", next = true)
    }
}

@Composable
private fun PeriodArrow(enabled: Boolean, onClick: () -> Unit, description: String, next: Boolean) {
    val stack = YomuTheme.stack
    IconButton(onClick = onClick, enabled = enabled, shapes = IconButtonDefaults.shapes()) {
        Icon(
            imageVector = if (next) StackIcons.KeyboardArrowRight else StackIcons.KeyboardArrowLeft,
            contentDescription = description,
            tint = if (enabled) stack.muted else stack.track,
            modifier = Modifier.size(24.dp),
        )
    }
}
