package com.itexpert120.yomu.core.designsystem

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Where a sheet goes when it is let go. */
internal enum class SheetRest { Rest, Tall, Away }

/**
 * Where a sheet standing [size] px out of its edge, let go at [velocity] px/s (positive = growing),
 * comes to rest: it is carried on for [CarrySeconds], then goes to the nearer of its heights, or away
 * when that is under 62% of the resting one. [tall] is null for a sheet of one height.
 */
internal fun sheetRest(size: Float, velocity: Float, rest: Float, tall: Float?): SheetRest {
    val at = size + velocity * CarrySeconds
    return when {
        at < rest * AwayUnder -> SheetRest.Away
        tall != null && at > (rest + tall) / 2f -> SheetRest.Tall
        else -> SheetRest.Rest
    }
}

private const val CarrySeconds = 0.16f
private const val AwayUnder = 0.62f

/** A sheet drawn past its tallest gives this share of the finger's way. */
private const val SheetResistance = 0.18f

private val SheetMoveSpring = spring(stiffness = 520f, visibilityThreshold = 0.0005f)
private val SheetLeaveSpring = spring(stiffness = 1300f, visibilityThreshold = 0.0005f)
private val SheetReturnSpring = spring(stiffness = 1500f, visibilityThreshold = 0.0005f)

/**
 * Where a Stack sheet stands, as one value: 0 at its resting height, 1 fully off its edge, -1 at its
 * tall height. Everything that moves a sheet moves this one value (rising in, a drag by its handle or
 * past the top of its content, a tap on the handle, every dismissal), so two motions never fight over
 * it. The back gesture shrinks the sheet towards its edge first ([pull]); letting go drops it off.
 * Read [travel], [rise] and [pull] only while laying out or drawing.
 */
@Stable
class YomuSheetMotion internal constructor(
    private val scope: CoroutineScope,
    private val animate: Boolean,
    atRest: Boolean,
) {
    // Written synchronously by drags and by the one running animation (never two at once).
    private var value by mutableFloatStateOf(if (atRest) 0f else 1f)
    private var velocity = 0f
    private var running: Job? = null
    private var returning: Job? = null

    /** 0 at rest or taller, 1 fully away. */
    val travel: Float get() = value.coerceAtLeast(0f)

    /** 0 at rest, 1 at the tall height (a little past it while it resists). */
    val rise: Float get() = (-value).coerceAtLeast(0f)

    /** How far a back gesture has pulled the sheet, 0 to 1. */
    var pull by mutableFloatStateOf(0f)
        private set

    /** True while a finger moves the sheet: its handle widens. */
    var held by mutableStateOf(false)
        internal set

    /** The sheet's size along its axis at rest, with its margin, in px. */
    var extentPx: Float = 0f

    /** What the tall height adds, in px. */
    internal var risePx: Float = 0f

    /** Whether there is a tall height to go to: only when the resting one can't show everything. */
    internal var canRise by mutableStateOf(false)

    /** Whether the sheet stands (or is going) tall. */
    var tall by mutableStateOf(false)
        private set

    internal var spec: FiniteAnimationSpec<Float> = spring()
    internal var onGone: () -> Unit = {}

    /** True once a dismissal has begun; the sheet only moves away from then on. */
    var leaving by mutableStateOf(false)
        private set

    /** Asked before the sheet goes; false keeps it (it comes back to rest), say to ask about unsaved changes. */
    var mayLeave: () -> Boolean = { true }

    private fun scale() = if (value < 0f && risePx > 0f) risePx else extentPx

    /** Moves the sheet to [target] on [with], carrying the current velocity (or [velocityPx], positive towards its edge). */
    private fun animateTo(target: Float, with: FiniteAnimationSpec<Float>, velocityPx: Float? = null, then: () -> Unit = {}) {
        running?.cancel()
        if (velocityPx != null) velocity = scale().let { if (it > 0f) velocityPx / it else 0f }
        tall = target < 0f
        if (!animate) {
            value = target
            velocity = 0f
            then()
            return
        }
        running = scope.launch {
            animate(value, target, velocity, with) { v, speed ->
                value = v
                velocity = speed
            }
            velocity = 0f
            then()
        }
    }

    private fun stop() {
        running?.cancel()
        running = null
        velocity = 0f
    }

    internal fun show() {
        if (!leaving) animateTo(0f, spec)
    }

    /** Between the two heights: what a tap on the handle does. */
    fun toggle() {
        if (leaving) return
        if (canRise && !tall) animateTo(-1f, SheetMoveSpring) else settle()
    }

    /** Back to the resting height. */
    fun settle() {
        if (!leaving && value != 0f) animateTo(0f, SheetMoveSpring)
    }

    /** Slides the sheet off its edge, then calls the owner's dismissal. Safe to call repeatedly. [asked]: [mayLeave] has had its say. */
    fun dismiss(velocityPx: Float? = null, asked: Boolean = false) {
        if (leaving) return
        if (!asked && !mayLeave()) {
            cancelBack()
            animateTo(if (tall) -1f else 0f, SheetMoveSpring)
            return
        }
        leaving = true
        animateTo(1f, SheetLeaveSpring, velocityPx) { onGone() }
    }

    internal fun dragBy(deltaPx: Float) {
        if (leaving || extentPx <= 0f) return
        if (running != null) stop()
        val floor = if (canRise) -1f else 0f
        // Past its tallest the sheet gives less and less way.
        val moved = if (value < floor || (value == floor && deltaPx < 0f)) deltaPx * SheetResistance else deltaPx
        value = (value + moved / scale().coerceAtLeast(1f)).coerceAtMost(1f)
    }

    internal fun release(velocityPx: Float) {
        held = false
        if (leaving) return
        val size = if (value > 0f) extentPx * (1f - value) else extentPx + risePx * -value
        when (sheetRest(size, -velocityPx, extentPx, (extentPx + risePx).takeIf { canRise })) {
            SheetRest.Away -> dismiss(velocityPx.coerceAtLeast(0f))
            SheetRest.Tall -> animateTo(-1f, SheetMoveSpring, velocityPx)
            SheetRest.Rest -> animateTo(0f, SheetMoveSpring, velocityPx)
        }
    }

    internal fun followBack(amount: Float) {
        if (leaving || !animate) return
        returning?.cancel()
        pull = amount
    }

    internal fun cancelBack() {
        returning?.cancel()
        returning = scope.launch { animate(pull, 0f, 0f, SheetReturnSpring) { v, _ -> pull = v } }
    }

    // Where the sheet stood when the content's own scroll began to move it.
    private var pulledFrom: Float? = null

    /** Nested scrolling: content scrolls first; a pull past its top moves the sheet, and scrolling back takes the sheet back first. */
    internal val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val from = pulledFrom ?: return Offset.Zero
            if (source != NestedScrollSource.UserInput || available.y >= 0f || value <= from || leaving) return Offset.Zero
            val used = available.y.coerceAtLeast((from - value) * scale())
            dragBy(used)
            return Offset(0f, used)
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y <= 0f || leaving) return Offset.Zero
            if (pulledFrom == null) pulledFrom = value.coerceAtMost(0f)
            held = true
            dragBy(available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val from = pulledFrom ?: return Velocity.Zero
            pulledFrom = null
            held = false
            if (value <= from || leaving) return Velocity.Zero
            release(available.y)
            return available
        }
    }
}

private const val MaxLayoutFrames = 10

/**
 * A sheet's motion. It rises in on its first frame (or starts at rest in previews and with
 * animations off) and calls [onGone] once a dismissal has carried it off its edge.
 */
@Composable
fun rememberYomuSheetMotion(onGone: () -> Unit): YomuSheetMotion {
    val scope = rememberCoroutineScope()
    val inspection = LocalInspectionMode.current
    val animate = yomuAnimationsEnabled() && !inspection
    val motion = remember { YomuSheetMotion(scope, animate, atRest = !animate) }
    val latestOnGone by rememberUpdatedState(onGone)
    motion.onGone = { latestOnGone() }
    motion.spec = rememberSettlingSpatialSpring()
    LaunchedEffect(motion) {
        // The first layout of a full sheet can outlast a frame; a spring already running would skip
        // over that time. So it starts on the frame after the content is laid out, off its edge.
        var waited = 0
        while (motion.extentPx <= 0f && waited++ < MaxLayoutFrames) withFrameNanos { }
        if (animate) withFrameNanos { }
        motion.show()
    }
    return motion
}

/**
 * The system back gesture on a sheet: it shrinks towards its edge with the finger, then drops off it
 * or springs back. Call it inside the window that owns the sheet (a Dialog has its own back
 * dispatcher).
 */
@Composable
fun YomuSheetBackHandler(motion: YomuSheetMotion, enabled: Boolean = true) {
    val density = LocalDensity.current.density
    PredictiveBackHandler(enabled = enabled && !motion.leaving) { events ->
        val finger = BackFinger(density)
        try {
            events.collect {
                finger.add(it)
                motion.followBack(finger.pull)
            }
            motion.dismiss()
        } catch (e: CancellationException) {
            motion.cancelBack()
            throw e
        }
    }
}

/**
 * The default spatial spring, landing within a hair of its 0..1 target so a long move (a sheet's
 * full height, a page's width) settles smoothly instead of stopping a few pixels short.
 */
@Composable
fun rememberSettlingSpatialSpring(): FiniteAnimationSpec<Float> {
    val scheme = MaterialTheme.motionScheme
    return remember(scheme) {
        (scheme.defaultSpatialSpec<Float>() as? SpringSpec<Float>)?.let { spring(it.dampingRatio, it.stiffness, visibilityThreshold = 0.0005f) }
            ?: scheme.defaultSpatialSpec()
    }
}
