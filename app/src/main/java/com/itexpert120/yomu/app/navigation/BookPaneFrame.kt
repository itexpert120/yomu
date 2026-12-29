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
 * opening and closing — and whether the pane is [moving], which holds the library grid's column
 * count still until the move ends. A finger pulling the pane back isn't a move yet: the library
 * holds still until the pane is let go.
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
 * it is list-detail: the book is a pane that slides in at the end edge on the default spatial spring
 * while the library column narrows beside it ([BookPaneSpace]); nothing overlaps or dims, and the
 * library stays in use (another book swaps the pane in place). Closing reverses both; a back
 * gesture first draws the pane some of the way out with the finger ([BackSwap]). Everywhere else the book is a page like any other: navigation pushes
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
        arriving.animateTo(0f, scheme.defaultSpatialSpec())
    }
    val swap = remember { BackSwap(BackSwap.PanelStiffness) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // Which move is running is decided by navigation in the same pass, so it is read while
    // drawing: closing onto the library (also while a cancelled back gesture retraces), or
    // opening beside it. 0..1 of the way from rest to gone, that of the library's edge; a finger
    // on a back doesn't count yet.
    fun gone(): Float {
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

    // The pane's own travel: a back draws it out with the finger, and it goes on from there.
    fun travel(): Float {
        val gone = gone()
        return if (motion.popping) panePulled(swap.pull, gone) else gone
    }

    // The library beside a pane follows its edge every frame (one push), and holds its grid's
    // columns still while the pane moves. Another book swapped into the pane, or the reader opening
    // over it, moves nothing.
    val token = remember { Any() }
    val openness = remember { { (1f - gone()).coerceIn(0f, 1f) } }
    val moving = remember { { gone() > 0f } }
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
                },
        ) { content(paneMode, transition.targetState == EnterExitState.Visible) }
    }
}

/** How much of its way out a finger can pull the pane before letting go. */
private const val PanePullShare = 0.25f

/** How far out the pane is, 0..1: pulled so far by the finger, then [gone] the rest of the way. */
internal fun panePulled(pull: Float, gone: Float): Float {
    val pulled = PanePullShare * pull.coerceIn(0f, 1f)
    return pulled + (1f - pulled) * gone.coerceIn(0f, 1f)
}

/** Whether this window shows a book as a pane beside the library, rather than as a page. */
@Composable
internal fun bookPaneInWindow(): Boolean {
    val size = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) { bookPaneBesideLibrary(size.width.toDp(), size.height.toDp()) }
}

/** The spatial default spring a cover travels to the page on, landing within a pixel's worth of its 0..1 travel. */
@Composable
internal fun rememberSheetSpring(): FiniteAnimationSpec<Float> = rememberSettlingSpatialSpring()
