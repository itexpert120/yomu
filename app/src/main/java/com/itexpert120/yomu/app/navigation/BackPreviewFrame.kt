package com.itexpert120.yomu.app.navigation

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.NavigationEventTransitionState
import com.itexpert120.yomu.core.designsystem.BackFinger
import com.itexpert120.yomu.core.designsystem.LocalYomuPageBackdrop
import com.itexpert120.yomu.core.designsystem.YomuMotion
import com.itexpert120.yomu.core.designsystem.YomuPageBackdrop
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.backShade
import com.itexpert120.yomu.core.designsystem.leaveByBack
import com.itexpert120.yomu.core.designsystem.rememberDisplayCornerRadii
import com.itexpert120.yomu.core.designsystem.returnByBack
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import kotlinx.coroutines.flow.first

/**
 * What a NavHost's running transition is, as its pages need to know while drawing. Navigation
 * decides the transition in the same pass its pages compose (through the spec lambdas below), so
 * these are plain fields read in the draw phase, never in composition.
 */
internal class BackMotion {
    // The running transition is a back (pop): the leaving page slides off (BackPreviewFrame).
    var popping = false

    // NavigationEvent.EDGE_LEFT / EDGE_RIGHT: the leaving page slides away from the edge it was pulled from.
    var swipeEdge = NavigationEvent.EDGE_LEFT

    // NavHost resets its edge to EDGE_NONE as a gesture ends, and some events carry no edge; only a
    // real left/right edge replaces the one this gesture started with.
    fun recordEdge(edge: Int) {
        if (edge == NavigationEvent.EDGE_LEFT || edge == NavigationEvent.EDGE_RIGHT) swipeEdge = edge
    }

    // False while a finger is on a back gesture: the pop follows the finger until then.
    var released = true

    // A back tap / back key / close button (no gesture): the same slide, committing from rest.
    var tapPop = false

    // From a gesture's first event until its pop finishes or its cancel settles back to rest.
    var gestureInFlight = false

    // The book is opening as a pane beside the library (not returning from the reader or the editor).
    var paneEnter = false

    // A forward move is still animating; a back gesture can't be previewed until it settles.
    var opening by mutableStateOf(false)

    // A back is running (from its first gesture frame, or a tap's pop) until a forward move or a
    // cancelled gesture's return to rest: whatever lies under the leaving page must be drawn.
    var backInProgress by mutableStateOf(false)

    /** The finger on the running gesture. */
    var finger = BackFinger(1f)

    /** The leaving page's clock (0 at rest, 1 gone), which every page the back moves is drawn by. */
    var clock by mutableStateOf<State<Float>?>(null)
    private val swap = BackSwap()

    /** Where the running back stands; read while drawing. Null when none is. */
    fun swap(): BackSwap? {
        if (!popping) return null
        val t = clock?.value ?: return null
        if (t <= 0f && released) return null
        swap.update(t, dragging = !released, tap = tapPop, fingerPull = finger.pull, fingerVelocityDp = finger.velocityDp)
        return swap
    }

    /**
     * The page leaving on [of] has gone: every page is at rest again. Without this the page returned
     * to kept whatever it was last drawn with, small and shaded, if the clock's end was never drawn.
     */
    fun rest(of: State<Float>) {
        if (clock !== of) return
        popping = false
        tapPop = false
        clock = null
    }

    // Pops the top page; called once a back taken during [opening] has been let go.
    var popSettled: () -> Unit = {}

    // --- The spec lambdas: every NavHost using this motion calls these from its transitions. ---

    /** A forward move: nothing from an earlier back carries over. */
    fun forward(changesEntry: Boolean) {
        popping = false
        tapPop = false
        gestureInFlight = false
        backInProgress = false
        if (changesEntry) opening = true
    }

    /**
     * A pop by tap/key/close button. [changesEntry] false: NavHost re-running a finished
     * transition. NavHost also re-runs this when a released gesture commits, which is not a tap
     * ([gestureInFlight]). Returns whether the leaving page is kept to slide away.
     */
    fun recordPop(changesEntry: Boolean, motionEnabled: Boolean, rtl: Boolean): Boolean {
        paneEnter = false
        if (!changesEntry || !motionEnabled) {
            popping = false
            return false
        }
        popping = true
        backInProgress = true
        if (!gestureInFlight) {
            tapPop = true
            swipeEdge = if (rtl) NavigationEvent.EDGE_RIGHT else NavigationEvent.EDGE_LEFT
        }
        return true
    }

    /** A back gesture's pop: both pages hold still and the frames draw it. */
    fun recordPredictivePop(swipeEdge: Int, motionEnabled: Boolean) {
        paneEnter = false
        popping = motionEnabled
        tapPop = false
        gestureInFlight = true
        backInProgress = true
        recordEdge(swipeEdge)
    }
}

/** A NavHost's pop exit under [motion]: the leaving page stays while its frame slides it away. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.backPopExit(motion: BackMotion, motionEnabled: Boolean, layoutDirection: LayoutDirection): ExitTransition = if (motion.recordPop(initialState.id != targetState.id, motionEnabled, layoutDirection == LayoutDirection.Rtl)) {
    ExitTransition.KeepUntilTransitionsFinished
} else {
    ExitTransition.None
}

/** A NavHost's predictive pop exit under [motion]: both pages hold still while the frames draw it. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.backPredictivePopExit(motion: BackMotion, swipeEdge: Int, motionEnabled: Boolean): ExitTransition {
    motion.recordPredictivePop(swipeEdge, motionEnabled)
    return ExitTransition.KeepUntilTransitionsFinished
}

/**
 * Keeps [motion] told whether a finger is on a back gesture (public navigation-event state, read
 * from the activity's dispatcher), and when [navController]'s forward moves have settled.
 */
@Composable
internal fun TrackBackMotion(motion: BackMotion, navController: NavHostController) {
    val activity = LocalActivity.current
    val density = LocalDensity.current.density
    remember(density) { BackFinger(density).also { motion.finger = it } }
    LaunchedEffect(activity, motion) {
        val dispatcher = (activity as? NavigationEventDispatcherOwner)?.navigationEventDispatcher ?: return@LaunchedEffect
        dispatcher.transitionState.collect { state ->
            if (state is NavigationEventTransitionState.InProgress) {
                if (motion.released) motion.finger.reset()
                motion.finger.add(state.latestEvent.touchX, state.latestEvent.progress)
                motion.released = false
                motion.gestureInFlight = true
                motion.recordEdge(state.latestEvent.swipeEdge)
            } else {
                motion.released = true
            }
        }
    }
    val visibleEntries by navController.visibleEntries.collectAsStateWithLifecycle()
    LaunchedEffect(visibleEntries.size) {
        if (visibleEntries.size <= 1) motion.opening = false
    }
    motion.popSettled = { if (navController.previousBackStackEntry != null) navController.popBackStack() }
}

/**
 * The app's one back motion on a page, for a gesture, a back tap or key and a close button alike. The
 * leaving page shrinks in place with the finger, and once let go drifts off to the end and fades; the
 * page it returns to waits small behind it, in its own colour to every edge under one even shade, and
 * comes to rest ([BackSwap]). A cancel retraces it. Forward moves are untouched (NavHost's push).
 * [slides] false leaves the page to its own frame (a book pane, [BookPaneFrame]). Every value is read
 * while drawing.
 */
@Composable
internal fun AnimatedContentScope.BackPreviewFrame(
    motion: BackMotion,
    slides: Boolean = true,
    content: @Composable () -> Unit,
) {
    val leaving = transition.targetState == EnterExitState.PostExit
    val motionEnabled = yomuAnimationsEnabled()
    // 0 on the resting page, 1 at the far end of a back (PostExit for the leaving page). NavHost
    // seeks this with the gesture, then plays the rest on commit, or back to 0 on cancel.
    val clock = transition.animateFloat(
        transitionSpec = { tween(YomuMotion.BackSlideMillis, easing = LinearEasing) },
        label = "backSlide",
    ) { state -> if (motionEnabled && state != EnterExitState.Visible) 1f else 0f }
    if (leaving && slides) SideEffect { motion.clock = clock }
    // The leaving page is removed once its pop has played out.
    DisposableEffect(Unit) {
        onDispose {
            if (motion.released) motion.gestureInFlight = false
            motion.rest(clock)
        }
    }
    // A back gesture begun while a page is still opening can't be previewed: NavHost would seek a
    // transition that is already running toward that page, which leaves the page frozen under the
    // finger and then cuts. The page takes those backs itself (its handler is registered after
    // NavHost's, so it wins) and pops once it has settled, so the back plays as it does for a tap.
    // It stays enabled until its gesture ends: disabling a handler mid-gesture completes the gesture.
    var earlyBack by remember { mutableStateOf(false) }
    PredictiveBackHandler(enabled = motion.opening || earlyBack) { progress ->
        earlyBack = true
        try {
            progress.collect { }
            snapshotFlow { motion.opening }.first { !it }
            motion.popSettled()
        } finally {
            earlyBack = false
        }
    }
    // A page that has finished arriving ends the opening, however its entries were reported.
    val arrived = !leaving && transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
    LaunchedEffect(arrived) { if (arrived) motion.opening = false }
    // Every back leaves toward the end edge (right, or left under RTL), whichever edge the finger
    // pulled from: one direction, for gestures, the back key and close buttons alike.
    val towardStart = LocalLayoutDirection.current == LayoutDirection.Rtl
    val stack = YomuTheme.stack
    val corner = backPageCorner()
    val backdrop = remember { YomuPageBackdrop() }
    BackStatusIcons(motion, returning = slides && !leaving) { backdrop.color.takeOrElse { stack.desk } }
    Box(
        modifier = Modifier
            .fillMaxSize()
            // The page returned to keeps its own colour to every edge, whatever size it is drawn at.
            .drawWithContent {
                val swap = if (leaving) null else motion.swap()
                // A pane has the library beside it, not its own colour.
                if (swap != null && slides) drawRect(backdrop.color.takeOrElse { stack.desk })
                drawContent()
                if (swap != null) drawRect(Color.Black.copy(alpha = backShade(swap.pull, swap.gone, stack.isDark)))
            }
            .graphicsLayer {
                if (clock.value <= 0f && motion.released && motion.gestureInFlight) {
                    // A cancelled gesture has retraced to rest.
                    motion.gestureInFlight = false
                    if (leaving || !motion.popping) motion.backInProgress = false
                }
                val swap = (if (slides) motion.swap() else null) ?: return@graphicsLayer
                if (leaving) {
                    leaveByBack(swap.pull, swap.gone, BackShift.toPx(), corner, towardStart)
                } else {
                    returnByBack(swap.pull, swap.gone)
                }
            }
            // The leaving page is one opaque sheet, whatever it draws itself.
            .drawBehind { if (slides && leaving && motion.popping) drawRect(backdrop.color.takeOrElse { stack.desk }) }
            // An opaque page takes every touch in its area: the library is live beneath the host.
            .then(if (slides) Modifier.pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } } else Modifier),
    ) {
        CompositionLocalProvider(LocalYomuPageBackdrop provides backdrop) { content() }
    }
}

/** How far the leaving page of a back drifts off. */
internal val BackShift = 72.dp

/** A page drawn small has the display's corners; a large screen's window has softer ones. */
@Composable
internal fun backPageCorner(): Dp {
    val display = rememberDisplayCornerRadii()?.let { maxOf(it.top, it.bottom) }?.takeIf { it > 0.dp }
    return display ?: 28.dp
}

/** Past this much of the pull the status bar's icons suit the page returned to. */
private const val IconsSwitchAt = 0.55f

/** While a back returns to a page of [color], the status bar's icons turn to suit it. */
@Composable
internal fun BackStatusIcons(motion: BackMotion, returning: Boolean, color: () -> Color) {
    val window = LocalActivity.current?.window ?: return
    LaunchedEffect(window, motion, returning) {
        if (!returning) return@LaunchedEffect
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        var before: Boolean? = null
        var let = false
        snapshotFlow { motion.swap()?.let { (it.pull > IconsSwitchAt || it.gone > 0f) to (it.gone > 0f) } }.collect { state ->
            if (state?.second == true) let = true
            if (state?.first == true) {
                if (before == null) before = bars.isAppearanceLightStatusBars
                bars.isAppearanceLightStatusBars = color().luminance() > 0.5f
            } else {
                // Not gone after all: as they were. Gone: the page itself has them now.
                if (!let) before?.let { bars.isAppearanceLightStatusBars = it }
                before = null
                let = false
            }
        }
    }
}
