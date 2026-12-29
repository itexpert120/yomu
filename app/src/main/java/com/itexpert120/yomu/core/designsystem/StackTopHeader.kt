@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.core.designsystem

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.spring
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import kotlin.math.roundToInt

/*
 * The top of Stack's top-level screens (Home, Library, Statistics, Settings): one title at the same
 * place on all of them, which on a phone shrinks as the page scrolls. Driven by a progress lambda
 * read only while laying out and drawing, so scrolling never recomposes it.
 */

/** Space between the status bar and the large title row on a phone… */
val StackTitleRowTop: Dp = 16.dp

/** …and beside a navigation rail (from 600dp wide), as on the tablet boards. */
val StackTitleRowTopWide: Dp = 16.dp

/** Minimum height of the large title row (its actions are 48dp targets). */
val StackTitleRowHeight: Dp = 48.dp

/**
 * Where a top-level header's move comes to rest: a move whose natural landing ([projected]) falls
 * strictly between the two detents [low] and [high] settles on the nearer one; anything else lands
 * where it would (null). Shared by the scroll-driven headers (Settings, Statistics) and the
 * library's sheet lift, so all three snap alike.
 */
fun stackSnapRest(projected: Float, low: Float, high: Float): Float? {
    if (high <= low || projected <= low || projected >= high) return null
    return if (projected - low < high - projected) low else high
}

/**
 * A fling for a top-level screen's scroll whose header collapses over its first [fadeDistance]:
 * a fling (or a plain release, at zero speed) that would come to rest inside that range carries
 * on, from its own speed, to the nearer end on the default spatial spring — it never stops
 * mid-way and corrects. Any other fling decays as usual.
 */
@Composable
fun rememberStackHeaderFling(fadeDistance: Dp = StackHeaderFadeDistance): FlingBehavior {
    val fade = with(LocalDensity.current) { fadeDistance.toPx() }
    val decay = rememberSplineBasedDecay<Float>()
    return remember(fade, decay) { StackHeaderFling(fade, decay, StackHeaderSpring) }
}

private class StackHeaderFling(
    private val fade: Float,
    private val decay: DecayAnimationSpec<Float>,
    private val spring: AnimationSpec<Float>,
) : FlingBehavior {
    // The scroll position isn't passed in, so it is tracked from where scrolling starts: a
    // ScrollScope only scrolls by deltas. [ScrollState] callers pass it through [position].
    var position: () -> Float = { Float.NaN }

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        val start = position()
        val target = if (start.isNaN()) null else stackSnapRest(decay.calculateTargetValue(start, initialVelocity), 0f, fade)
        var last = if (start.isNaN()) 0f else start
        var left = initialVelocity
        if (target != null) {
            AnimationState(last, initialVelocity).animateTo(target, spring, sequentialAnimation = false) {
                scrollBy(value - last)
                last = value
            }
            return 0f
        }
        AnimationState(last, initialVelocity).animateDecay(decay) {
            val delta = value - last
            val used = scrollBy(delta)
            last = value
            left = velocity
            if (kotlin.math.abs(delta - used) > 0.5f) cancelAnimation()
        }
        return left
    }
}

/** [rememberStackHeaderFling] for a [ScrollState]-driven screen. */
@Composable
fun rememberStackHeaderFling(scroll: ScrollState, fadeDistance: Dp = StackHeaderFadeDistance): FlingBehavior {
    val fling = rememberStackHeaderFling(fadeDistance) as StackHeaderFling
    fling.position = { scroll.value.toFloat() }
    return fling
}

/**
 * Keeps a top-level screen's header from resting half-collapsed: whenever [scroll] comes to rest
 * inside the header's fade (0 < value < [fadeDistance]) it settles to the nearer end on the default
 * spatial spring, so the large title and the compact header are never both partly shown at rest.
 */
@Composable
fun StackHeaderSnap(scroll: ScrollState, fadeDistance: Dp = StackHeaderFadeDistance) {
    val fade = with(LocalDensity.current) { fadeDistance.toPx() }
    LaunchedEffect(scroll, fade) {
        snapshotFlow { scroll.isScrollInProgress }.collect { scrolling ->
            if (scrolling) return@collect
            val value = scroll.value
            if (value > 0 && value < fade) {
                scroll.animateScrollTo(if (value < fade / 2f) 0 else fade.roundToInt(), StackHeaderSpring)
            }
        }
    }
}

/**
 * Height of the row of places ([StackPlaces]) pinned across the top of a wide window, or null where
 * there is none (a phone). There a screen's large title starts under the row and scrolls away
 * beneath it, and [StackCompactHeader] is that row's ground: the place's name already stands in it,
 * so only the screen's actions come in, beside the gear.
 */
val LocalStackPlacesHeight = compositionLocalOf<Dp?> { null }

/** The gear's place at the end of the row of places. */
private val StackPlacesGear = 52.dp

/** From this width the row of places has room for a scrolled screen's actions too. */
private val StackPlacesActionsWidth = 600.dp

/** How a header let go part-way settles to its nearer end. */
val StackHeaderSpring: AnimationSpec<Float> = spring(stiffness = 700f, visibilityThreshold = 0.5f)

/** Height of a phone's header under the status bar: at rest, and once the page has scrolled. */
private val StackHeaderHeight: Dp = StackTitleRowTop + StackTitleRowHeight
private val StackHeaderSmallHeight: Dp = 52.dp

/** The title once small, against its size at rest: 17 over 32. */
private const val StackTitleSmall = 17f / 32f

/** From the bottom of a phone's screen to the top of its floating tabs, or null where there are none. */
val LocalFloatingTabsClearance = compositionLocalOf<Dp?> { null }

/** What a top-level page leaves clear at its end: the floating tabs, or the gesture area. */
@Composable
fun stackPageBottom(): Dp = LocalFloatingTabsClearance.current
    ?: WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

/** Over how much scrolling the title goes from large to small. */
val StackHeaderFadeDistance: Dp = 56.dp

/**
 * The large title of a top-level screen: Display 32/600 at [gutter] from the start, [StackTitleRowTop]
 * under the status bar (the caller pads for the status bar), with [actions] at the end. If the
 * actions don't fit beside the title (large font sizes) they wrap under it rather than squeeze it.
 * [collapse] (0 → 1) fades the row out as the compact header takes over.
 */
@Composable
fun StackTitleRow(
    title: String,
    modifier: Modifier = Modifier,
    gutter: Dp = 24.dp,
    collapse: (() -> Float)? = null,
    // Icon-button actions carry their own 12dp inset, so the row ends 12dp (8dp beside a rail) in
    // by default; a bare control (e.g. a segmented choice) asks for its own.
    endPadding: Dp? = null,
    // The page has a [StackTopHeader] over it: on a phone that is the title, and this only its room.
    pinned: Boolean = false,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val places = LocalStackPlacesHeight.current
    if (pinned && places == null) {
        Spacer(modifier.height(StackHeaderHeight))
        return
    }
    val stack = YomuTheme.stack
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    // The boards end an icon-button row 12dp in on a phone and 8dp in beside a rail.
    val end = endPadding ?: if (actions == null) {
        gutter
    } else if (wide) {
        YomuTheme.space.xs
    } else {
        12.dp
    }
    val top = when {
        places != null -> places + 8.dp
        wide -> StackTitleRowTopWide
        else -> StackTitleRowTop
    }
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .then(if (collapse != null) Modifier.graphicsLayer { alpha = 1f - collapse().coerceIn(0f, 1f) } else Modifier)
            .padding(start = gutter, end = end, top = top),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = StackTitleRowHeight)
                .padding(end = YomuTheme.space.sm),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = title,
                style = StackType.Display,
                color = stack.ink,
                modifier = Modifier.semantics { heading() },
            )
        }
        if (actions != null) {
            Row(
                // Beside a moving book pane the actions ride the library's visible end edge.
                modifier = Modifier.yomuFollowVisibleEnd().heightIn(min = StackTitleRowHeight),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}

/**
 * The header of a top-level screen, over the content that scrolls under it. On a phone it is the one
 * title and set of [actions]: over the first [StackHeaderFadeDistance] of scrolling ([progress], 0 to
 * 1) the drawn title shrinks from 32 to 17 about its start edge, following the finger, and the row
 * moves up a little; nothing is swapped. On a wide window it is the ground of the row of places, with
 * the actions fading in beside the gear.
 */
@Composable
fun StackTopHeader(
    title: String,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    gutter: Dp = 24.dp,
    background: Color = YomuTheme.stack.desk,
    endPadding: Dp? = null,
    // How much of its end a floating pane covers ([yomuPaneRoom]).
    paneRoom: Dp = 0.dp,
    navigation: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    val end = endPadding ?: if (actions != null) YomuTheme.space.xs else gutter
    val shown by remember(progress) { derivedStateOf { progress() > 0f } }
    LocalStackPlacesHeight.current?.let { height ->
        BoxWithConstraints(
            modifier
                .fillMaxWidth()
                .background(background)
                .yomuPinnedHeaderRule { progress() > 0f }
                .pointerInput(Unit) { detectTapGestures { } }
                .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .height(height),
        ) {
            if (shown && actions != null && maxWidth - paneRoom >= StackPlacesActionsWidth) {
                Row(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .yomuFollowVisibleEnd()
                        .padding(end = paneRoom + end + StackPlacesGear)
                        .graphicsLayer { alpha = progress().coerceIn(0f, 1f) },
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        }
        return
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier
            .fillMaxWidth()
            .background(background)
            .drawBehind {
                // Comes in over the last of the shrinking.
                val line = ((progress() - 40f / 56f) / (16f / 56f)).coerceIn(0f, 1f)
                val y = size.height - 0.5.dp.toPx()
                if (line > 0f) drawLine(stack.rule, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), alpha = line)
            }
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .layout { measurable, constraints ->
                val p = progress().coerceIn(0f, 1f)
                val row = measurable.measure(constraints.copy(minHeight = 0))
                val top = lerp(StackTitleRowTop, (StackHeaderSmallHeight - StackTitleRowHeight) / 2, p).roundToPx()
                layout(row.width, lerp(StackHeaderHeight, StackHeaderSmallHeight, p).roundToPx()) { row.place(0, top) }
            },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(StackTitleRowHeight)
                .padding(start = if (navigation != null) 12.dp else gutter, end = end),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (navigation != null) {
                navigation()
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = title,
                style = StackType.Display,
                color = stack.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .wrapContentHeight(unbounded = true)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f)
                        val scale = 1f - (1f - StackTitleSmall) * progress().coerceIn(0f, 1f)
                        scaleX = scale
                        scaleY = scale
                    }
                    .semantics { heading() },
            )
            if (actions != null) Row(Modifier.yomuFollowVisibleEnd(), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}
