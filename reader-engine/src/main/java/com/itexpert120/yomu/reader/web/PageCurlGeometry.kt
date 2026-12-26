package com.itexpert120.yomu.reader.web

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * The shape of a page curl, in the curl's own ("canonical") coordinates: the turning leaf is hinged
 * at [hinge] (the spine: the screen's left edge for a single page, its middle for a spread) and lies
 * to its right, [leafWidth] wide and [height] tall. Every turn is drawn in these terms; a turn the
 * other way (back a page in a spread, or forward in a right-to-left book) is the same picture
 * mirrored.
 *
 * The leaf's free-edge point [corner] (the corner the finger took, or the middle of the edge) has
 * been carried to [point]. The paper between the hinge and the fold lies flat; past the fold it wraps
 * round a cylinder of [radius] lying on the page and comes back flat over the top, upside down, so
 * the corner lands at [point] — the same model as a page lifted by its edge and rolled back.
 */
internal data class CurlShape(
    val hinge: Float,
    val leafWidth: Float,
    val height: Float,
    /** Where the free-edge point rests when the page is flat. */
    val cornerX: Float,
    val cornerY: Float,
    /** Where that point is now. */
    val pointX: Float,
    val pointY: Float,
    /** How loosely the paper rolls, as a share of the usual radius (a fast sweep rolls looser). */
    val looseness: Float = 1f,
) {
    /** The fold's normal, pointing at the lifted paper (toward the free edge), and its length. */
    val distance: Float = hypot(cornerX - pointX, cornerY - pointY)
    val normalX: Float = if (distance > EPSILON) (cornerX - pointX) / distance else 1f
    val normalY: Float = if (distance > EPSILON) (cornerY - pointY) / distance else 0f

    /** The turned-over rest of the free-edge point: [corner] mirrored about the hinge. */
    val turnedX: Float get() = 2 * hinge - cornerX

    /**
     * The cylinder's radius: none on flat paper (it grows over the first stretch of a lift) or on a
     * page that has landed on the other side, so both ends of a turn are perfectly flat.
     */
    val radius: Float = run {
        // A spine away from the screen's edge is a spread's: a tighter roll there, so the
        // turned-back page lies flat enough to read instead of showing only its margin.
        val fraction = if (hinge > 0f) SPREAD_RADIUS_FRACTION else MAX_RADIUS_FRACTION
        val max = leafWidth * fraction * looseness
        val ramp = leafWidth * RADIUS_RAMP_FRACTION
        val lifted = (distance / ramp).coerceIn(0f, 1f)
        val landing = (hypot(pointX - turnedX, pointY - cornerY) / ramp).coerceIn(0f, 1f)
        max * smooth(lifted) * smooth(landing)
    }

    /**
     * Distance from the free-edge point back to the fold's axis, along the normal: the corner lands
     * on [point] after half a turn round the cylinder (πR) and the flat stretch back. Near the spine
     * the fold stops at it instead: the roll keeps its size and the corner trails the finger a
     * little, rather than the roll thinning into a flat, sharp flap.
     */
    val axisOffset: Float = run {
        val toTop = (cornerX - hinge) * normalX + cornerY * normalY
        val toBottom = (cornerX - hinge) * normalX + (cornerY - height) * normalY
        // A single page's spine is the screen's edge: there the fold may go a roll's width past it,
        // so the roll slides off the screen (and in, coming back) instead of parking and popping.
        val past = if (hinge > 0f) 0f else radius
        min((distance + PI.toFloat() * radius) / 2f, min(toTop, toBottom).coerceAtLeast(0f) + past)
    }

    /** A point on the fold's axis (where the cylinder touches the page). */
    val axisX: Float get() = cornerX - axisOffset * normalX
    val axisY: Float get() = cornerY - axisOffset * normalY

    /** How far through the turn this is, 0 (flat) .. 1 (landed on the other side), by the point's x. */
    val progress: Float get() = ((cornerX - pointX) / (cornerX - turnedX)).coerceIn(0f, 1f)

    companion object {
        const val EPSILON = 0.5f

        /** The curl's radius at most, as a share of the leaf's width. */
        const val MAX_RADIUS_FRACTION = 0.14f
        const val SPREAD_RADIUS_FRACTION = 0.065f

        /** Over how much travel (from flat, or from landing) the radius grows to its full size. */
        const val RADIUS_RAMP_FRACTION = 0.12f

        private fun smooth(t: Float) = t * t * (3 - 2 * t)
    }
}

/**
 * Where a turn's free-edge point is taken from and how a finger moves it. A drag holds the leaf by
 * its edge at the finger's height: the top or bottom corner when the finger starts near one (so the
 * page tilts as it turns), else the middle of the edge (a turn that stays nearly upright).
 */
internal class CurlGrip(
    private val hinge: Float,
    private val leafWidth: Float,
    private val height: Float,
    /** Where the drag began, canonical coordinates. */
    private val startX: Float,
    private val startY: Float,
    /** True when the leaf starts turned over (back a page on a single page: it comes back in). */
    private val fromTurned: Boolean,
) {
    val cornerX: Float = hinge + leafWidth
    val cornerY: Float = when {
        startY < height * CORNER_BAND -> 0f
        startY > height * (1 - CORNER_BAND) -> height
        else -> startY
    }
    private val tilt = if (cornerY == 0f || cornerY == height) CORNER_TILT else MIDDLE_TILT
    private val turnedX = 2 * hinge - cornerX

    /**
     * The point for a finger at ([x], [y]). Turning over, the finger's way from where it began to the
     * far edge of the screen (canonical 0) carries the point from the free edge to its turned-over
     * rest, so the curl keeps up with the finger wherever the drag began; coming back in, the way
     * from where it began to the near edge brings it back.
     */
    fun point(x: Float, y: Float): Pair<Float, Float> {
        val t = if (!fromTurned) {
            val span = max(startX, MIN_SPAN)
            ((startX - x) / span)
        } else {
            val span = max(cornerX - startX, MIN_SPAN)
            1f - (x - startX) / span
        }.coerceIn(-0.05f, 1.05f)
        val px = cornerX + (turnedX - cornerX) * t
        // The finger's height eases into what the bound paper allows, rather than hitting it.
        val cx = px.coerceIn(hinge - leafWidth, hinge + leafWidth)
        val (low, high) = heightRange(cx)
        val wanted = (y - startY) * tilt
        val room = (if (wanted < 0) cornerY - low else high - cornerY) * HEADROOM
        val rise = if (room > 0f) room * tanh(wanted / room) else 0f
        return constrain(cx, cornerY + rise)
    }

    /**
     * Keeps the paper whole and bound: the point stays no further from either end of the spine than
     * the paper between them reaches, so the fold never crosses the spine and slices the page.
     */
    fun constrain(px: Float, py: Float): Pair<Float, Float> {
        val x = px.coerceIn(hinge - leafWidth, hinge + leafWidth)
        val (low, high) = heightRange(x)
        return x to py.coerceIn(low, high)
    }

    /** The heights the free-edge point can be at, carried to [x]. */
    private fun heightRange(x: Float): Pair<Float, Float> {
        val across = x - hinge
        fun reach(spineY: Float): Float {
            val length = hypot(leafWidth, cornerY - spineY)
            return sqrt((length * length - across * across).coerceAtLeast(0f))
        }
        val low = height - reach(height)
        val high = reach(0f)
        // Rounding can cross the two where they meet, at the rests.
        return min(low, cornerY) to max(high, cornerY)
    }

    /** The rest positions: flat ([commit] false) and turned over ([commit] true). */
    fun rest(commit: Boolean): Pair<Float, Float> = if (commit != fromTurned) turnedX to cornerY else cornerX to cornerY

    /**
     * Whether letting go turns the page (or, coming back in, lands it): a fling along the turn, else
     * past a third of the way. [velocityX] in canonical px/s; [minFling] the platform's fling speed.
     */
    fun commits(pointX: Float, velocityX: Float, minFling: Float): Boolean {
        val travel = cornerX - turnedX
        val along = (cornerX - pointX) / travel // 0 flat .. 1 turned
        val toward = if (fromTurned) velocityX else -velocityX
        if (abs(velocityX) > minFling * FLING_FACTOR) return toward > 0
        return if (fromTurned) along < 1 - COMMIT_SHARE else along > COMMIT_SHARE
    }

    companion object {
        /** The top and bottom bands of the edge that take a corner. */
        const val CORNER_BAND = 0.28f

        /** How much of the finger's rise or fall tilts the page: held by a corner, or mid-edge. */
        const val CORNER_TILT = 0.6f
        const val MIDDLE_TILT = 0.1f

        const val COMMIT_SHARE = 0.33f
        const val FLING_FACTOR = 3f

        /** How much of the height the paper allows a drag uses, leaving the roll room. */
        const val HEADROOM = 0.9f
        private const val MIN_SPAN = 48f
    }
}

/**
 * A tap's turn: the free-edge point at [cornerY] (the top or bottom corner, or mid-edge) sweeps over
 * in a shallow arc bowed toward the middle of the page, as a thumb turns one. [arc] varies its depth.
 */
internal fun tapPath(hinge: Float, leafWidth: Float, height: Float, cornerY: Float, t: Float, arc: Float = 1f): Pair<Float, Float> {
    val cornerX = hinge + leafWidth
    val turnedX = hinge - leafWidth
    val x = cornerX + (turnedX - cornerX) * t
    val lift = min(height * TAP_LIFT, leafWidth * 0.5f) * arc
    // Mid-edge the page barely tilts, so the roll stays nearly upright.
    val bow = when {
        cornerY >= height -> -lift
        cornerY <= 0f -> lift
        else -> (if (cornerY > height / 2) -lift else lift) * MIDDLE_TAP_SHARE
    }
    return x to cornerY + bow * kotlin.math.sin(PI.toFloat() * t)
}

private const val TAP_LIFT = 0.06f
private const val MIDDLE_TAP_SHARE = 0.25f

/** Whether this device can draw the page curl (an AGSL shader: Android 13 and up). */
object PageCurlSupport {
    val supported: Boolean get() = android.os.Build.VERSION.SDK_INT >= 33
}
