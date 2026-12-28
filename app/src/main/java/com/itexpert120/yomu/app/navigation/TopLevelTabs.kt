package com.itexpert120.yomu.app.navigation

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.itexpert120.yomu.core.designsystem.BackFinger
import com.itexpert120.yomu.core.designsystem.YomuMotion
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.rememberSettlingSpatialSpring
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One tab's place in [TopLevelTabs]: how visible it is and how far it is shifted, both read only
 * while drawing, and whether it is laid out at all.
 */
@Stable
private class TabSlot(shown: Boolean) {
    val alpha = Animatable(if (shown) 1f else 0f)
    val shift = Animatable(0f)

    // How far aside it is while pages slide side by side, in its own widths.
    var aside by mutableFloatStateOf(0f)

    // Placed (laid out, drawn, touchable) — the selected tab, and one still fading out or uncovered
    // by a back gesture. Every other visited tab stays composed but is not placed.
    var placed by mutableStateOf(shown)

    // Its laid-out width, for the back slide (written while drawing).
    var width = 0f
}

/**
 * The top-level destinations as one host that keeps every tab it has shown composed, so switching
 * back never rebuilds a page: each keeps its scroll and covers (nothing reloads or blinks). The
 * [ahead] tabs are also composed ahead, hidden, once Home has had a moment to settle, so even the
 * first switch has no page to build. Only the selected tab (and one moving out) is laid out and
 * drawn; a hidden tab's lifecycle sits at STARTED (it stays current, and its back handlers are
 * off), the selected one's follows the host's.
 *
 * On a phone ([motion] given) switching slides the two pages side by side at full width, the pill of
 * the floating tabs in step, and a tap meanwhile waits for them (only the last counts); a back
 * between tabs pulls the same two pages with the finger. On a wide window, as below.
 *
 * Switching is Stack's top-level move (motion spec): the content slides 24dp and fades through —
 * the outgoing tab fades out on the fast effects spring while sliding 24dp away, and the incoming
 * one fades in on the default effects spring while sliding the last 24dp into place, overlapping,
 * on the default spatial spring, toward the reading direction of the move. The bar stays put. All
 * of it is graphicsLayer alpha and translation: no layout, no recomposition per frame. A new tap
 * mid-switch retargets from wherever things are.
 *
 * Back from any other tab is Stack's one back slide: the tab follows the finger sideways
 * over Home underneath, then completes on the spatial spring (or springs back); a back key
 * plays the same commit from rest.
 */
@Composable
internal fun TopLevelTabs(
    selected: YomuTopLevelDestination,
    onSelectedChange: (YomuTopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    motion: TabMotion? = null,
    ahead: List<YomuTopLevelDestination> = PrewarmOrder,
    content: @Composable (YomuTopLevelDestination) -> Unit,
) {
    val slots = remember { YomuTopLevelDestination.entries.associateWith { TabSlot(shown = it == selected) } }
    // Tabs composed so far, in first-shown order; Home always first, so a tab moving away
    // over it in a back gesture is drawn above it.
    val composed = remember {
        mutableStateListOf(YomuTopLevelDestination.Home).apply { if (selected != YomuTopLevelDestination.Home) add(selected) }
    }
    if (selected !in composed) composed += selected

    // Compose the other tabs ahead, one at a time, once Home has settled.
    LaunchedEffect(Unit) {
        delay(PrewarmStartMillis)
        for (tab in ahead) {
            delay(PrewarmDelayMillis)
            if (tab !in composed) composed += tab
        }
    }

    val scope = rememberCoroutineScope()
    val animate = yomuAnimationsEnabled()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val travelPx = with(LocalDensity.current) { YomuMotion.ScreenTransitionDistance.toPx() }
    val scheme = MaterialTheme.motionScheme
    // The tab on screen; a new [selected] (a tab tapped in the bar, "open library" on Statistics)
    // switches to it. A back gesture's commit updates both itself.
    var shownTab by remember { mutableStateOf(selected) }
    val pages = remember { Mutex() }
    val wanted by rememberUpdatedState(selected)
    val animated by rememberUpdatedState(animate)
    if (motion != null) {
        LaunchedEffect(motion) {
            snapshotFlow { wanted }.conflate().collect { to ->
                pages.withLock {
                    val from = shownTab
                    if (from == to) return@withLock
                    shownTab = to
                    val start = motion.pill
                    motion.pagesMoving = true
                    try {
                        slidePages(slots, from, to, 0f, 0f, SlideStiffness.takeIf { animated }) { motion.follow(start + (to.ordinal - start) * it) }
                    } finally {
                        motion.pagesMoving = false
                    }
                }
            }
        }
    }
    LaunchedEffect(selected) {
        if (motion != null) return@LaunchedEffect
        val from = shownTab
        if (from == selected) return@LaunchedEffect
        shownTab = selected
        val forward = physicalDirection(selected.ordinal > from.ordinal, if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr)
        switchTabs(scope, slots, from, selected, animate, forward, travelPx, scheme)
    }

    // Back from any other tab: it slides away over Home with the finger.
    val spatial = rememberSettlingSpatialSpring()
    val density = LocalDensity.current.density
    PredictiveBackHandler(enabled = selected != YomuTopLevelDestination.Home) { events ->
        val from = selected
        if (motion != null) {
            val home = YomuTopLevelDestination.Home
            // After any slide still under way.
            pages.lock()
            motion.pagesMoving = true
            // Seen from the first of the pull.
            slots.getValue(home).run {
                alpha.snapTo(1f)
                shift.snapTo(0f)
            }
            val finger = BackFinger(density)
            var pulled = 0f
            val pill = { done: Float -> motion.follow(from.ordinal * (1f - done)) }
            try {
                events.collect { event ->
                    finger.add(event)
                    if (!animate) return@collect
                    val width = slots.getValue(from).width.coerceAtLeast(1f)
                    pulled = (finger.distanceDp * density / width).coerceIn(0f, 1f)
                    slots.placePages(from, home, pulled)
                    pill(pulled)
                }
                shownTab = home
                onSelectedChange(home)
                val speed = finger.velocityDp * density / slots.getValue(from).width.coerceAtLeast(1f)
                slidePages(slots, from, home, pulled, speed, BackSlideStiffness.takeIf { animate }, pill)
                motion.pagesMoving = false
                pages.unlock()
            } catch (e: CancellationException) {
                scope.launch {
                    try {
                        if (shownTab == from) {
                            slidePages(slots, home, from, 1f - pulled, 0f, BackSlideStiffness.takeIf { animate }) { pill(1f - it) }
                        } else {
                            slidePages(slots, from, home, 1f, 0f, null, pill)
                        }
                    } finally {
                        motion.pagesMoving = false
                        pages.unlock()
                    }
                }
                throw e
            }
            return@PredictiveBackHandler
        }
        val home = slots.getValue(YomuTopLevelDestination.Home)
        val leaving = slots.getValue(from)
        home.placed = true
        home.alpha.snapTo(1f)
        home.shift.snapTo(0f)
        var width = 0f
        // Always toward the end edge, whichever edge the finger pulled from.
        val direction = if (rtl) -1f else 1f
        try {
            events.collect { event ->
                width = leaving.width
                if (animate) leaving.shift.snapTo(width * event.progress * direction)
            }
            width = leaving.width
            if (animate) leaving.shift.animateTo(width * direction, spatial)
            shownTab = YomuTopLevelDestination.Home
            onSelectedChange(YomuTopLevelDestination.Home)
            leaving.placed = false
            leaving.alpha.snapTo(0f)
            leaving.shift.snapTo(0f)
        } catch (e: CancellationException) {
            scope.launch {
                leaving.shift.animateTo(0f, spatial)
                if (shownTab == from) {
                    home.placed = false
                    home.alpha.snapTo(0f)
                }
            }
            throw e
        }
    }

    val host = LocalLifecycleOwner.current
    val hostState by host.lifecycle.currentStateFlow.collectAsState()
    val desk = YomuTheme.stack.desk
    Layout(
        modifier = modifier,
        content = {
            composed.forEach { tab ->
                key(tab) {
                    val slot = slots.getValue(tab)
                    val active = tab == selected || slot.placed
                    val lifecycle = remember { TabLifecycleOwner() }
                    val target = if (active) hostState else minOf(hostState, Lifecycle.State.STARTED)
                    SideEffect { lifecycle.moveTo(target.coerceAtLeast(Lifecycle.State.CREATED)) }
                    DisposableEffect(lifecycle) { onDispose { lifecycle.moveTo(Lifecycle.State.DESTROYED) } }
                    val back = rememberNavigationEventDispatcherOwner(enabled = tab == selected)
                    CompositionLocalProvider(
                        LocalLifecycleOwner provides lifecycle,
                        LocalNavigationEventDispatcherOwner provides back,
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    slot.width = size.width
                                    alpha = slot.alpha.value
                                    translationX = slot.shift.value + slot.aside * size.width * if (rtl) -1f else 1f
                                }
                                // A tab sliding over Home is one opaque sheet of desk.
                                .drawBehind { if (slot.shift.value != 0f || slot.aside != 0f) drawRect(desk) }
                                .then(if (tab == selected) Modifier else Modifier.clearAndSetSemantics { }),
                        ) { content(tab) }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeables.forEachIndexed { index, placeable ->
                val tab = composed.getOrNull(index) ?: return@forEachIndexed
                if (slots.getValue(tab).placed) placeable.place(0, 0)
            }
        }
    }
}

/** [from] and [to] side by side in the tabs' order, [done] of the way across. */
private fun Map<YomuTopLevelDestination, TabSlot>.placePages(from: YomuTopLevelDestination, to: YomuTopLevelDestination, done: Float) {
    val side = if (to.ordinal > from.ordinal) 1f else -1f
    getValue(from).apply {
        placed = true
        aside = -side * done
    }
    getValue(to).apply {
        placed = true
        aside = side * (1f - done)
    }
}

/** Slides from [from] to [to], from [start] at [speed]; [stiffness] null is at once. */
private suspend fun slidePages(
    slots: Map<YomuTopLevelDestination, TabSlot>,
    from: YomuTopLevelDestination,
    to: YomuTopLevelDestination,
    start: Float,
    speed: Float,
    stiffness: Float?,
    onMove: (Float) -> Unit,
) {
    slots.getValue(to).run {
        alpha.snapTo(1f)
        shift.snapTo(0f)
    }
    if (stiffness != null) {
        slots.placePages(from, to, start)
        animate(start, 1f, speed, spring(stiffness = stiffness, visibilityThreshold = 0.001f)) { value, _ ->
            slots.placePages(from, to, value)
            onMove(value)
        }
    }
    slots.placePages(from, to, 1f)
    onMove(1f)
    slots.getValue(from).run {
        placed = false
        aside = 0f
        alpha.snapTo(0f)
    }
}

private const val SlideStiffness = 700f
private const val BackSlideStiffness = 620f

private fun switchTabs(
    scope: CoroutineScope,
    slots: Map<YomuTopLevelDestination, TabSlot>,
    from: YomuTopLevelDestination,
    to: YomuTopLevelDestination,
    animate: Boolean,
    forward: Boolean,
    travelPx: Float,
    scheme: androidx.compose.material3.MotionScheme,
) {
    val incoming = slots.getValue(to)
    val outgoing = slots.getValue(from)
    incoming.placed = true
    if (!animate) {
        scope.launch {
            incoming.alpha.snapTo(1f)
            incoming.shift.snapTo(0f)
            outgoing.alpha.snapTo(0f)
            outgoing.shift.snapTo(0f)
            outgoing.placed = false
        }
        return
    }
    val sign = if (forward) 1f else -1f
    // Each value moves on its own, so a new switch retargets any of them without cancelling the rest.
    scope.launch {
        if (incoming.alpha.value == 0f) incoming.shift.snapTo(travelPx * sign)
        incoming.shift.animateTo(0f, scheme.defaultSpatialSpec())
    }
    scope.launch { incoming.alpha.animateTo(1f, scheme.defaultEffectsSpec()) }
    scope.launch { outgoing.shift.animateTo(-travelPx * sign, scheme.defaultSpatialSpec()) }
    scope.launch {
        try {
            outgoing.alpha.animateTo(0f, scheme.fastEffectsSpec())
            // Faded out and not brought back meanwhile: stop laying it out.
            if (outgoing.alpha.value == 0f && outgoing !== incoming) {
                outgoing.placed = false
                outgoing.shift.snapTo(0f)
            }
        } catch (_: CancellationException) {
            // Retargeted by a newer switch, which now owns this tab.
        }
    }
}

/** A tab's own lifecycle (see [TopLevelTabs]). */
private class TabLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    fun moveTo(state: Lifecycle.State) {
        if (registry.currentState != Lifecycle.State.DESTROYED) registry.currentState = state
    }
}

/** The tabs composed ahead, hidden, after Home has settled, and how long apart. */
private val PrewarmOrder = listOf(YomuTopLevelDestination.Library, YomuTopLevelDestination.Statistics)
private const val PrewarmStartMillis = 1000L
private const val PrewarmDelayMillis = 800L
