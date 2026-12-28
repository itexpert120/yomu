package com.itexpert120.yomu.core.designsystem

import androidx.activity.BackEventCompat
import kotlin.math.abs
import kotlin.math.exp

/** Finger travel at which a page is pulled all the way back, in dp. */
private const val FullPullDp = 300f

/** How far a surface is pulled, 0 to 1, for [distanceDp] of the finger: quick at first, then settling. */
internal fun backPull(distanceDp: Float): Float {
    val left = 1f - (distanceDp / FullPullDp).coerceIn(0f, 1f)
    return 1f - left * left
}

/** Speed of the release's 0 to 1 when a page is let go at [velocityDp] dp/s: never slow, never wild. */
internal fun backReleaseVelocity(velocityDp: Float): Float = 11f + (abs(velocityDp) / 250f).coerceAtMost(8f)

/** How far a page that won't leave gives way, in dp, for [distanceDp] of the finger. */
internal fun backResistance(distanceDp: Float): Float = 64f * (1f - exp(-distanceDp.coerceAtLeast(0f) / 110f))

/** What a back gesture's events add up to: the finger's distance and speed in dp. */
internal class BackFinger(private val density: Float) {
    private var startX = Float.NaN
    private var lastX = 0f
    private var lastAt = 0L

    var distanceDp = 0f
        private set
    var velocityDp = 0f
        private set

    val pull: Float get() = backPull(distanceDp)

    fun add(event: BackEventCompat) {
        val now = System.nanoTime()
        if (startX.isNaN()) {
            startX = event.touchX
        } else if (now > lastAt) {
            val speed = (event.touchX - lastX) / density / ((now - lastAt) / 1e9f)
            velocityDp = velocityDp * 0.6f + speed * 0.4f
        }
        lastX = event.touchX
        lastAt = now
        // A button press through the same path reports no finger at all.
        distanceDp = if (event.touchX.isFinite()) abs(event.touchX - startX) / density else event.progress * FullPullDp
    }
}
