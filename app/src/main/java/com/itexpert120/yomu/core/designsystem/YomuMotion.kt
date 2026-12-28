package com.itexpert120.yomu.core.designsystem

import android.animation.ValueAnimator
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.PathEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * Yomu's unified motion language, built on the Material 3 Expressive motion scheme so custom
 * transitions share the springs Material components use. Grammar: geometry (slide, scale, size,
 * shape) takes *spatial* springs, opacity and colour take *effects* springs; none of them
 * overshoots ([SettledMotionScheme]). Small elements use the fast tokens, surfaces the default ones. Screen-level
 * shared-axis transitions keep fixed timings so the handoff never shows a seam.
 */
object YomuMotion {
    val scheme: MotionScheme = SettledMotionScheme
    val Emphasized = PathEasing(
        Path().apply {
            moveTo(0f, 0f)
            cubicTo(0.05f, 0f, 0.133333f, 0.06f, 0.166666f, 0.4f)
            cubicTo(0.208333f, 0.82f, 0.25f, 1f, 1f, 1f)
        },
    )
    val EmphasizedDecel = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val EmphasizedAccel = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Something gliding to where it was sent, as fast as [stiffness] makes it, never past it. */
    fun <T> glide(stiffness: Float, visibilityThreshold: T? = null): FiniteAnimationSpec<T> = spring(Spring.DampingRatioNoBouncy, stiffness, visibilityThreshold)

    const val FadeThroughDurationMillis = 300
    const val FadeThroughScaleFrom = 0.92f
    const val ScreenTransitionDurationMillis = 300
    const val ScreenTransitionFadeOutMillis = 105
    const val ScreenTransitionFadeInMillis =
        ScreenTransitionDurationMillis - ScreenTransitionFadeOutMillis

    // Top-level switch: content slides 24dp and fades through (Stack motion spec).
    val ScreenTransitionDistance = 48.dp

    // Opening a child screen (yomuScreenPushEnter): the new page is opaque this fast.
    const val ScreenPushFadeInMillis = 150

    const val PopupScaleFrom = 0.90f

    // Stack's one back motion: the leaving page slides sideways off its edge over the page
    // underneath (sheets toward their own edge) — following the finger, then completing on the
    // spatial spring or retracing. Never a scale, corner rounding or darkening. A back runs as a
    // seekable transition this long (see app/navigation/BackSlide).
    const val BackSlideMillis = 360
}

/**
 * Material 3 Expressive's springs at the same stiffness but critically damped: things arrive and
 * stay. Menus, sheets, rows and panes never bounce past where they are going.
 */
private object SettledMotionScheme : MotionScheme by MotionScheme.expressive() {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = spring(Spring.DampingRatioNoBouncy, 380f)

    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spring(Spring.DampingRatioNoBouncy, 800f)

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spring(Spring.DampingRatioNoBouncy, 200f)
}

/** Honors the system's reduced-motion setting without calling the API 26 method on older devices. */
fun yomuAnimationsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

/**
 * Enter for edge-anchored chrome (bars, pills): fade + slide from its own edge — bottom-anchored
 * bars slide up from below, top-anchored bars slide down from above — so it reads as sliding off
 * its edge rather than materializing in place.
 */
fun yomuChromeEnter(fromBottom: Boolean = true): EnterTransition {
    if (!yomuAnimationsEnabled()) return EnterTransition.None
    val offset: (Int) -> Int = if (fromBottom) { h -> h / 3 } else { h -> -h / 3 }
    return fadeIn(YomuMotion.scheme.defaultEffectsSpec()) +
        slideInVertically(YomuMotion.scheme.defaultSpatialSpec(), initialOffsetY = offset)
}

fun yomuChromeExit(toBottom: Boolean = true): ExitTransition {
    if (!yomuAnimationsEnabled()) return ExitTransition.None
    val offset: (Int) -> Int = if (toBottom) { h -> h / 3 } else { h -> -h / 3 }
    return fadeOut(YomuMotion.scheme.fastEffectsSpec()) +
        slideOutVertically(YomuMotion.scheme.defaultSpatialSpec(), targetOffsetY = offset)
}

/** Enter for popups/menus that should "materialize" in place — scale + fade, no slide. */
fun yomuPopupEnter(origin: TransformOrigin = TransformOrigin.Center): EnterTransition = if (!yomuAnimationsEnabled()) {
    EnterTransition.None
} else {
    fadeIn(YomuMotion.scheme.fastEffectsSpec()) +
        scaleIn(
            animationSpec = YomuMotion.scheme.fastSpatialSpec(),
            initialScale = YomuMotion.PopupScaleFrom,
            transformOrigin = origin,
        )
}

fun yomuPopupExit(origin: TransformOrigin = TransformOrigin.Center): ExitTransition = if (!yomuAnimationsEnabled()) {
    ExitTransition.None
} else {
    fadeOut(YomuMotion.scheme.fastEffectsSpec()) +
        scaleOut(
            animationSpec = YomuMotion.scheme.fastEffectsSpec(),
            targetScale = YomuMotion.PopupScaleFrom,
            transformOrigin = origin,
        )
}

/** Fade-through for non-directional content handoffs, such as loading-to-library state changes. */
fun yomuFadeThroughEnter(): EnterTransition = if (!yomuAnimationsEnabled()) {
    EnterTransition.None
} else {
    val fadeOutMillis = (YomuMotion.FadeThroughDurationMillis * 0.35f).toInt()
    fadeIn(
        tween(
            durationMillis = YomuMotion.FadeThroughDurationMillis - fadeOutMillis,
            delayMillis = fadeOutMillis,
            easing = YomuMotion.EmphasizedDecel,
        ),
    ) + scaleIn(
        animationSpec = tween(
            durationMillis = YomuMotion.FadeThroughDurationMillis,
            easing = YomuMotion.EmphasizedDecel,
        ),
        initialScale = YomuMotion.FadeThroughScaleFrom,
    )
}

fun yomuFadeThroughExit(): ExitTransition = if (!yomuAnimationsEnabled()) {
    ExitTransition.None
} else {
    val fadeOutMillis = (YomuMotion.FadeThroughDurationMillis * 0.35f).toInt()
    fadeOut(
        tween(
            durationMillis = fadeOutMillis,
            easing = YomuMotion.EmphasizedAccel,
        ),
    ) + scaleOut(
        animationSpec = tween(
            durationMillis = YomuMotion.FadeThroughDurationMillis,
            easing = YomuMotion.EmphasizedAccel,
        ),
        targetScale = YomuMotion.FadeThroughScaleFrom,
    )
}

/**
 * A Material shared-axis X handoff tuned for Yomu. Both surfaces travel the same short, fixed
 * distance, while a 35% fade-through removes the outgoing surface before revealing the incoming
 * one. By the time the incoming surface is visible, the emphasized spatial curve has brought its
 * boundary to the viewport edge, avoiding a hard vertical seam or translucent content overlap.
 */
fun yomuScreenEnter(
    travelDistancePx: Int,
    forward: Boolean = true,
): EnterTransition = if (!yomuAnimationsEnabled()) {
    EnterTransition.None
} else {
    fadeIn(
        animationSpec = tween(
            durationMillis = YomuMotion.ScreenTransitionFadeInMillis,
            delayMillis = YomuMotion.ScreenTransitionFadeOutMillis,
            easing = YomuMotion.EmphasizedDecel,
        ),
    ) + slideInHorizontally(
        animationSpec = tween(
            durationMillis = YomuMotion.ScreenTransitionDurationMillis,
            easing = YomuMotion.Emphasized,
        ),
        initialOffsetX = { width ->
            val travel = travelDistancePx.coerceAtMost(width).coerceAtLeast(1)
            if (forward) travel else -travel
        },
    )
}

/**
 * Opening a child screen: the new page fades in quickly while travelling a short way in, on top of
 * the page it covers, which stays opaque underneath and only drifts back. Unlike a fade-through,
 * there is never an empty frame between the two pages, even when the new page is slow to compose.
 */
fun yomuScreenPushEnter(
    travelDistancePx: Int,
    forward: Boolean = true,
): EnterTransition = if (!yomuAnimationsEnabled()) {
    EnterTransition.None
} else {
    fadeIn(
        animationSpec = tween(
            durationMillis = YomuMotion.ScreenPushFadeInMillis,
            easing = YomuMotion.EmphasizedDecel,
        ),
    ) + slideInHorizontally(
        animationSpec = tween(
            durationMillis = YomuMotion.ScreenTransitionDurationMillis,
            easing = YomuMotion.EmphasizedDecel,
        ),
        initialOffsetX = { width ->
            val travel = travelDistancePx.coerceAtMost(width).coerceAtLeast(1)
            if (forward) travel else -travel
        },
    )
}

/** The page under a push: opaque, drifting back a little until the new page covers it. */
fun yomuScreenPushExit(
    travelDistancePx: Int,
    forward: Boolean = true,
): ExitTransition = if (!yomuAnimationsEnabled()) {
    ExitTransition.None
} else {
    slideOutHorizontally(
        animationSpec = tween(
            durationMillis = YomuMotion.ScreenTransitionDurationMillis,
            easing = YomuMotion.EmphasizedDecel,
        ),
        targetOffsetX = { width ->
            val travel = (travelDistancePx / 2).coerceAtMost(width).coerceAtLeast(1)
            if (forward) -travel else travel
        },
    )
}

fun yomuScreenExit(
    travelDistancePx: Int,
    forward: Boolean = true,
): ExitTransition = if (!yomuAnimationsEnabled()) {
    ExitTransition.None
} else {
    fadeOut(
        animationSpec = tween(
            durationMillis = YomuMotion.ScreenTransitionFadeOutMillis,
            easing = YomuMotion.EmphasizedAccel,
        ),
    ) +
        slideOutHorizontally(
            animationSpec = tween(
                durationMillis = YomuMotion.ScreenTransitionDurationMillis,
                easing = YomuMotion.Emphasized,
            ),
            targetOffsetX = { width ->
                val travel = travelDistancePx.coerceAtMost(width).coerceAtLeast(1)
                if (forward) -travel else travel
            },
        )
}

/**
 * A directional content swap for tab/segment changes: the incoming content slides in horizontally
 * (toward the left when moving forward, right when moving back) with a cross-fade, so the tabs feel
 * like they move with the content. [forward] is true when switching to a later tab than the
 * current one.
 */
fun <S> AnimatedContentTransitionScope<S>.yomuContentSwap(forward: Boolean = true): ContentTransform {
    if (!yomuAnimationsEnabled()) {
        return EnterTransition.None togetherWith ExitTransition.None
    }
    val direction = if (forward) {
        AnimatedContentTransitionScope.SlideDirection.Left
    } else {
        AnimatedContentTransitionScope.SlideDirection.Right
    }
    val slide = YomuMotion.scheme.defaultSpatialSpec<IntOffset>()
    return (
        fadeIn(YomuMotion.scheme.defaultEffectsSpec()) +
            slideIntoContainer(direction, animationSpec = slide)
        ) togetherWith (
        fadeOut(YomuMotion.scheme.fastEffectsSpec()) +
            slideOutOfContainer(direction, animationSpec = slide)
        )
}
