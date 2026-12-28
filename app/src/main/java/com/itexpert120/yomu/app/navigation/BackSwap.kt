package com.itexpert120.yomu.app.navigation

import com.itexpert120.yomu.core.designsystem.YomuMotion
import com.itexpert120.yomu.core.designsystem.backReleaseVelocity
import com.itexpert120.yomu.core.designsystem.backSpring

/**
 * A back on a page as two numbers: how far the finger has pulled it ([pull], 0 to 1), then how far
 * gone it is once let go ([gone], 0 to 1). Navigation runs every back as a seekable transition whose
 * linear clock lasts [YomuMotion.BackSlideMillis]: a gesture seeks it, then the platform plays the
 * rest on release (or seeks back to 0 on cancel); a back key plays it from 0. The release itself is
 * a spring in real time, about 0.2 s, made to land by the time the clock runs out.
 *
 * One per host; [update] is called while drawing, by every page the back moves.
 */
internal class BackSwap(private val stiffness: Float = PageStiffness) {
    var pull = 0f
        private set
    var gone = 0f
        private set

    private var releaseAt = 0f
    private var releasePull = 0f
    private var speed = 0f

    fun update(clock: Float, dragging: Boolean, tap: Boolean, fingerPull: Float, fingerVelocityDp: Float) {
        val t = clock.coerceIn(0f, 1f)
        when {
            // At rest: nothing from an earlier back carries over.
            t <= 0f -> {
                pull = 0f
                gone = 0f
                releaseAt = 0f
                releasePull = 0f
                speed = 0f
            }

            tap -> {
                pull = 0f
                release(t, from = 0f, speed = backReleaseVelocity(0f))
            }

            dragging -> {
                pull = fingerPull
                gone = 0f
                releaseAt = t
                releasePull = fingerPull
                speed = backReleaseVelocity(fingerVelocityDp)
            }

            // Cancelled (or not yet past the release point): the clock retraces the drag.
            t <= releaseAt -> {
                pull = releasePull * (t / releaseAt)
                gone = 0f
            }

            else -> release(t, releaseAt, speed)
        }
    }

    private fun release(t: Float, from: Float, speed: Float) {
        val seconds = YomuMotion.BackSlideMillis / 1000f
        val end = backSpring((1f - from) * seconds, stiffness, speed)
        gone = if (t >= 1f || end <= 0f) 1f else (backSpring((t - from) * seconds, stiffness, speed) / end).coerceIn(0f, 1f)
    }

    companion object {
        const val PageStiffness = 2200f
        const val PanelStiffness = 1300f
    }
}
