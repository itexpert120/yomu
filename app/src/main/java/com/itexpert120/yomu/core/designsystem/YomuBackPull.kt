package com.itexpert120.yomu.core.designsystem

import androidx.activity.BackEventCompat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/** Finger travel at which a page is pulled all the way back, in dp. */
private const val FullPullDp = 300f

/** How far a surface is pulled, 0 to 1, for [distanceDp] of the finger: quick at first, then settling. */
fun backPull(distanceDp: Float): Float {
    val left = 1f - (distanceDp / FullPullDp).coerceIn(0f, 1f)
    return 1f - left * left
}

/** Speed of the release's 0 to 1 when a page is let go at [velocityDp] dp/s: never slow, never wild. */
fun backReleaseVelocity(velocityDp: Float): Float = 11f + (abs(velocityDp) / 250f).coerceAtMost(8f)

/** How far a page that won't leave gives way, in dp, for [distanceDp] of the finger. */
fun backResistance(distanceDp: Float): Float = 64f * (1f - exp(-distanceDp.coerceAtLeast(0f) / 110f))

/** What a back gesture's events add up to: the finger's distance and speed in dp. */
class BackFinger(private val density: Float) {
    private var startX = Float.NaN
    private var lastX = 0f
    private var lastAt = 0L

    var distanceDp = 0f
        private set
    var velocityDp = 0f
        private set

    val pull: Float get() = backPull(distanceDp)

    fun reset() {
        startX = Float.NaN
        distanceDp = 0f
        velocityDp = 0f
    }

    fun add(event: BackEventCompat) = add(event.touchX, event.progress)

    fun add(touchX: Float, progress: Float) {
        val now = System.nanoTime()
        if (startX.isNaN()) {
            startX = touchX
        } else if (now > lastAt) {
            val speed = abs(touchX - lastX) / density / ((now - lastAt) / 1e9f)
            velocityDp = velocityDp * 0.6f + speed * 0.4f
        }
        lastX = touchX
        lastAt = now
        // A gesture without a finger (some keyboards and tests) only reports how far along it is.
        distanceDp = if (touchX.isFinite()) abs(touchX - startX) / density else progress * FullPullDp
    }
}

/** Where a release is after [seconds]: a critically damped spring from 0 to 1, starting at [speed] a second. */
fun backSpring(seconds: Float, stiffness: Float, speed: Float): Float {
    val w = sqrt(stiffness)
    return (1f + (-1f + (speed - w) * seconds) * exp(-w * seconds)).coerceIn(0f, 1f)
}

/** The black that lies over the page underneath, for how far the one above is pulled and gone. */
fun backShade(pull: Float, gone: Float, dark: Boolean): Float = (if (dark) 0.5f else 0.3f) * (pull / 0.25f).coerceIn(0f, 1f) * (1f - (gone / 0.8f).coerceIn(0f, 1f))

const val BackPageScale = 0.9f
const val BackInnerScale = 0.94f
private const val LeavingFade = 0.42f

/** The page leaving by a back: smaller as it is pulled, then drifting off and fading. */
fun GraphicsLayerScope.leaveByBack(pull: Float, gone: Float, shiftPx: Float, corner: Dp, towardStart: Boolean, small: Float = BackPageScale) {
    val scale = 1f - (1f - small) * pull
    scaleX = scale
    scaleY = scale
    translationX = shiftPx * gone * if (towardStart) -1f else 1f
    alpha = 1f - (gone / LeavingFade).coerceIn(0f, 1f)
    clip = true
    shape = RoundedCornerShape(corner)
}

/** The page a back returns to: waiting small and a little aside, then coming to rest. */
fun GraphicsLayerScope.returnByBack(gone: Float, shiftPx: Float, towardStart: Boolean, small: Float = BackPageScale) {
    val scale = small + (1f - small) * gone
    scaleX = scale
    scaleY = scale
    translationX = -shiftPx * (1f - gone) * if (towardStart) -1f else 1f
}

/** A page's own colour, so what surrounds it while it is drawn small is more of the same page. */
@Stable
class YomuPageBackdrop {
    var color by mutableStateOf(Color.Unspecified)
}

val LocalYomuPageBackdrop = staticCompositionLocalOf<YomuPageBackdrop?> { null }

/** Tells the navigation around this page what colour it is. */
@Composable
fun YomuPageBackdropColor(color: Color) {
    val backdrop = LocalYomuPageBackdrop.current ?: return
    SideEffect { backdrop.color = color }
}
