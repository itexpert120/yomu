package com.itexpert120.yomu.app.navigation

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.LayoutDirection
import com.itexpert120.yomu.core.designsystem.YomuFloatingPanelMargin
import com.itexpert120.yomu.core.designsystem.YomuMotion
import com.itexpert120.yomu.core.designsystem.rememberSettlingSpatialSpring
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.feature.bookdetails.bookPaneBesideLibrary
import com.itexpert120.yomu.feature.bookdetails.bookPaneWidth
import kotlin.math.roundToInt

/**
 * How far (px, from its start edge) the library beside a book pane is visible: its full width
 * [fullPx] less [roomPx] (the panel and its margin) by how far the pane is
 * open ([openness], 0..1). Both in px of the same window.
 */
internal fun libraryVisibleEdge(fullPx: Int, roomPx: Float, openness: Float): Int = (fullPx - (roomPx * openness.coerceIn(0f, 1f)).roundToInt()).coerceIn(0, fullPx)

/**
 * How far a book pane beside the library (medium widths and up) is open, [openness] 0..1, read
 * every frame while the library lays out, so the library's edge follows the pane's edge exactly —
 * opening, closing and through a back gesture 1:1 — and whether the pane is [moving] (its move or
 * a gesture is running), which holds the library grid's column count still until the move ends.
 * The book's frame publishes both; only the page that set them can clear them, so a book swapped
 * into the pane (two book pages briefly composed) never leaves the library full width.
 */
@Stable
internal class BookPaneSpace {
    var openness: (() -> Float)? by mutableStateOf(null)
        private set
    var moving: () -> Boolean = { false }
        private set
    private var owner: Any? = null

    fun publish(by: Any, openness: () -> Float, moving: () -> Boolean) {
        owner = by
        this.moving = moving
        this.openness = openness
    }

    fun release(by: Any) {
        if (owner === by) {
            owner = null
            moving = { false }
            openness = null
        }
    }
}

/**
 * The book's page as navigation frames it. In a window with room for both ([bookPaneBesideLibrary])
 * it is list-detail: the book is a pane that slides in at the end edge on the slow spatial spring
 * while the library column narrows beside it ([BookPaneSpace]); nothing overlaps or dims, and the
 * library stays in use (another book swaps the pane in place). Closing reverses both, a back gesture
 * scrubbing them ([BackSwap]). Everywhere else the book is a page like any other: navigation pushes
 * it in and [BackPreviewFrame] takes it away, and this frame draws it where it is.
 *
 * [content] is told whether the library is beside it, and whether the book is on screen to stay
 * (false from the moment it starts to leave).
 */
@Composable
internal fun AnimatedContentScope.BookPaneFrame(
    motion: BackMotion,
    pane: BookPaneSpace,
    content: @Composable (libraryBeside: Boolean, showing: Boolean) -> Unit,
) {
    val motionEnabled = yomuAnimationsEnabled()
    val paneMode = bookPaneInWindow()
    val scheme = MaterialTheme.motionScheme
    val slowSpring = remember(scheme) { scheme.slowSpatialSpec<Float>() }
    // 1 = off screen, 0 = at rest: the back clock (and the transition's length while opening).
    val hidden = transition.animateFloat(
        transitionSpec = {
            when {
                !paneMode -> snap()
                initialState == EnterExitState.PreEnter -> slowSpring
                else -> tween(YomuMotion.BackSlideMillis, easing = LinearEasing)
            }
        },
        label = "bookPane",
    ) { state -> if (motionEnabled && paneMode && state != EnterExitState.Visible) 1f else 0f }
    // Opening runs on its own clock, started only once the page's first frame (its heaviest, where
    // the whole page composes) has been drawn: the pane waits off screen through that frame and then
    // slides from its very start, instead of the spring's first steps being spent inside one long
    // frame (a jump).
    val entering = remember { paneMode && motionEnabled && transition.currentState == EnterExitState.PreEnter }
    val arriving = remember { Animatable(if (entering) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!entering) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        arriving.animateTo(0f, slowSpring)
    }
    val swap = remember { BackSwap(BackSwap.PanelStiffness) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // Which move is running is decided by navigation in the same pass, so it is read while
    // drawing: closing onto the library (also while a cancelled back gesture retraces), or
    // opening beside it. 0..1 of the pane's travel away from rest.
    fun travel(): Float {
        val leaving = transition.targetState == EnterExitState.PostExit
        return when {
            leaving && motion.popping -> {
                swap.update(hidden.value, dragging = !motion.released, tap = motion.tapPop, fingerPull = motion.finger.pull, fingerVelocityDp = motion.finger.velocityDp)
                swap.gone
            }

            !leaving && motion.paneEnter -> arriving.value

            else -> 0f
        }
    }

    // The library beside a pane follows its edge every frame (one push), and holds its grid's
    // columns still while the pane moves.
    val token = remember { Any() }
    val openness = remember { { (1f - travel()).coerceIn(0f, 1f) } }
    val moving = remember { { transition.currentState != transition.targetState || arriving.isRunning } }
    DisposableEffect(paneMode) {
        if (paneMode) pane.publish(token, openness, moving) else pane.release(token)
        onDispose { pane.release(token) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val paneWidthPx = with(LocalDensity.current) { (bookPaneWidth(maxWidth) + YomuFloatingPanelMargin).toPx() }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (!paneMode) return@graphicsLayer
                    translationX = paneWidthPx * travel() * (if (rtl) -1f else 1f)
                    // A back gesture draws it in against its edge before it goes.
                    val pulled = 1f - PanePullShrink * if (motion.popping) swap.pull else 0f
                    if (pulled < 1f) compositingStrategy = CompositingStrategy.Offscreen
                    scaleX = pulled
                    scaleY = pulled
                    transformOrigin = TransformOrigin(if (rtl) 0f else 1f, 0.5f)
                },
        ) { content(paneMode, transition.targetState == EnterExitState.Visible) }
    }
}

private const val PanePullShrink = 0.07f

/** Whether this window shows a book as a pane beside the library, rather than as a page. */
@Composable
internal fun bookPaneInWindow(): Boolean {
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { bookPaneBesideLibrary(size.width.toDp(), size.height.toDp()) }
}

/** The spatial default spring a cover travels to the page on, landing within a pixel's worth of its 0..1 travel. */
@Composable
internal fun rememberSheetSpring(): FiniteAnimationSpec<Float> = rememberSettlingSpatialSpring()
