package com.itexpert120.yomu.core.designsystem

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** How far a predictive back swipe has travelled on a surface (0 = at rest, 1 = full swipe). */
@Stable
class YomuBackPreviewState internal constructor() {
    internal val progress = Animatable(0f)
    internal val gone = Animatable(0f)

    /** How far it is pulled, 0 to 1. */
    val pull: Float get() = progress.value

    suspend fun pullTo(amount: Float) = progress.snapTo(amount)

    /** Back to rest, after a cancelled swipe. */
    suspend fun settle() {
        progress.animateTo(0f, BackCancelSpring)
    }

    /** For a surface that stays composed: at rest again before it next shows. */
    suspend fun reset() {
        progress.snapTo(0f)
        gone.snapTo(0f)
    }
}

@Composable
fun rememberYomuBackPreviewState(): YomuBackPreviewState = remember { YomuBackPreviewState() }

/**
 * Makes a dialog-like surface follow the system back gesture: [state] tracks the swipe, [onBack]
 * runs when the gesture commits, and a cancelled swipe springs back to rest on the default spatial
 * spring. Call it inside the window that owns the surface (a Dialog has its own back dispatcher),
 * and pair it with [yomuBackPreview]. (Sheets use [YomuSheetBackHandler] on their own motion.)
 */
@Composable
fun YomuBackPreviewHandler(state: YomuBackPreviewState, enabled: Boolean = true, onBack: () -> Unit) {
    val latestOnBack by rememberUpdatedState(onBack)
    val scope = rememberCoroutineScope()
    val animate = yomuAnimationsEnabled()
    val density = LocalDensity.current.density
    PredictiveBackHandler(enabled = enabled) { events ->
        val finger = BackFinger(density)
        try {
            events.collect {
                finger.add(it)
                if (animate) state.progress.snapTo(finger.pull)
            }
            if (animate) state.gone.animateTo(1f, BackSpring, backReleaseVelocity(finger.velocityDp))
            latestOnBack()
        } catch (e: CancellationException) {
            // This coroutine is already cancelled, so the settle runs on the composition's scope.
            scope.launch { state.progress.animateTo(0f, BackCancelSpring) }
            throw e
        }
    }
}

/**
 * The back motion of a dialog, card or full-screen picture: it shrinks to 90% towards [origin] (what
 * opened it) with the finger, then to 86% while it fades.
 */
fun Modifier.yomuBackPreview(
    state: YomuBackPreviewState,
    origin: TransformOrigin = TransformOrigin.Center,
    // It draws a shadow outside itself, which being scaled as a picture would cut off.
    shadowed: Boolean = false,
): Modifier = graphicsLayer {
    val pulled = 1f - 0.1f * state.progress.value
    val gone = state.gone.value.coerceIn(0f, 1f)
    val scale = pulled + (0.86f - pulled) * gone
    if (scale < 1f && !shadowed) compositingStrategy = CompositingStrategy.Offscreen
    scaleX = scale
    scaleY = scale
    alpha = 1f - (gone / 0.7f).coerceIn(0f, 1f)
    transformOrigin = origin
}
