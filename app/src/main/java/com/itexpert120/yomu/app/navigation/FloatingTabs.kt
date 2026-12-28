package com.itexpert120.yomu.app.navigation

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.designsystem.yomuStretchShadow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor

/**
 * Where the pill of the floating tabs stands, in tabs from the first. The pages move it as they slide
 * ([TopLevelTabs]); a finger along the capsule moves it on its own springs. Read only while drawing.
 */
@Stable
internal class TabMotion(start: Int) {
    var pill by mutableFloatStateOf(start.toFloat())
        private set
    var pillSpeed by mutableFloatStateOf(0f)
        private set

    /** Set while the pages slide; a finger waits for them. */
    var pagesMoving = false

    private var spring: Job? = null

    /** The pages have the pill now. */
    fun follow(position: Float) {
        spring?.cancel()
        spring = null
        pill = position
        pillSpeed = 0f
    }

    fun springTo(scope: CoroutineScope, tab: Int, stiffness: Float, damping: Float, animate: Boolean) {
        spring?.cancel()
        if (!animate) {
            follow(tab.toFloat())
            return
        }
        spring = scope.launch {
            animate(pill, tab.toFloat(), pillSpeed, spring(damping, stiffness, visibilityThreshold = 0.001f)) { value, speed ->
                pill = value
                pillSpeed = speed
            }
            pillSpeed = 0f
        }
    }
}

/** Height of the capsule and of the search button beside it. */
internal val FloatingTabsHeight = 64.dp
private val CapsuleWidth = 252.dp
private val TabWidth = 80.dp
private val PillHeight = 52.dp
private val CapsuleInset = 6.dp

/** The pill's size at full speed. */
private val PillFastWidth = 102.dp
private val PillFastHeight = 42.dp
private const val PillFullSpeed = 14f

private const val HoldMillis = 280L
private val SlipDistance = 8.dp

/**
 * A phone's tabs: three icons in a capsule floating over the page, and search in a round button of
 * its own beside it. Tap a tab, or slide a finger along the capsule: the pill springs after it, the
 * tab's name shows above, and lifting opens it.
 */
@Composable
internal fun FloatingTabs(
    selected: YomuTopLevelDestination,
    motion: TabMotion,
    onSelected: (YomuTopLevelDestination) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TabCapsule(selected, motion, onSelected)
        Box(
            Modifier
                .floatingSurface()
                .size(FloatingTabsHeight)
                .yomuPressable(onClick = onSearch, role = Role.Button, shape = CircleShape, pressOutset = 0.dp)
                .semantics { contentDescription = "Search library" },
            contentAlignment = Alignment.Center,
        ) { Icon(StackIcons.Search, contentDescription = null, tint = stack.ink, modifier = Modifier.size(24.dp)) }
    }
}

@Composable
private fun TabCapsule(selected: YomuTopLevelDestination, motion: TabMotion, onSelected: (YomuTopLevelDestination) -> Unit) {
    val stack = YomuTheme.stack
    val tabs = YomuTopLevelDestination.entries
    val scope = rememberCoroutineScope()
    val animate by rememberUpdatedState(yomuAnimationsEnabled())
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val current by rememberUpdatedState(selected)
    val open by rememberUpdatedState(onSelected)
    var slipping by remember { mutableStateOf(false) }
    var under by remember { mutableIntStateOf(selected.ordinal) }
    val bubble = remember { TabMotion(selected.ordinal) }

    Box(
        Modifier
            .floatingSurface()
            .size(CapsuleWidth, FloatingTabsHeight)
            .drawBehind {
                val fast = (abs(motion.pillSpeed) / PillFullSpeed).coerceAtMost(1f)
                val width = (TabWidth + (PillFastWidth - TabWidth) * fast).toPx()
                val height = (PillHeight + (PillFastHeight - PillHeight) * fast).toPx()
                val along = (CapsuleInset + TabWidth / 2).toPx() + motion.pill * TabWidth.toPx()
                val middle = if (rtl) size.width - along else along
                drawRoundRect(stack.raised, Offset(middle - width / 2, (size.height - height) / 2), Size(width, height), CornerRadius(height / 2))
            }
            .pointerInput(rtl) {
                fun near(x: Float): Int {
                    val along = (if (rtl) size.width - x else x) - CapsuleInset.toPx()
                    return floor(along / TabWidth.toPx()).toInt().coerceIn(0, tabs.lastIndex)
                }

                fun slip(to: Int) {
                    if (!slipping) {
                        bubble.follow(motion.pill)
                    } else if (to == under) {
                        return
                    }
                    under = to
                    slipping = true
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    motion.springTo(scope, to, stiffness = 1500f, damping = 0.8f, animate = animate)
                    bubble.springTo(scope, to, stiffness = 700f, damping = 0.8f, animate = animate)
                }
                awaitEachGesture {
                    // Ahead of the tabs under it, which only answer keys and TalkBack themselves.
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    down.consume()
                    var x = down.position.x
                    var lifted = false
                    var waiting = true
                    try {
                        while (true) {
                            val event = if (waiting) {
                                val left = HoldMillis - (System.nanoTime() / 1_000_000 - down.uptimeMillis)
                                try {
                                    withTimeout(left.coerceAtLeast(1)) { awaitPointerEvent(PointerEventPass.Initial) }
                                } catch (_: PointerEventTimeoutCancellationException) {
                                    waiting = false
                                    if (!motion.pagesMoving) slip(near(x))
                                    continue
                                }
                            } else {
                                awaitPointerEvent(PointerEventPass.Initial)
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) {
                                lifted = true
                                break
                            }
                            x = change.position.x
                            if (slipping || (!motion.pagesMoving && abs(x - down.position.x) > SlipDistance.toPx())) {
                                waiting = false
                                slip(near(x))
                            }
                        }
                    } finally {
                        val slipped = slipping
                        slipping = false
                        val to = if (slipped) under else near(x)
                        if (lifted && (!slipped || to != current.ordinal)) {
                            open(tabs[to])
                        } else if (slipped) {
                            motion.springTo(scope, current.ordinal, stiffness = 900f, damping = 1f, animate = animate)
                        }
                    }
                }
            },
    ) {
        tabs.forEachIndexed { index, tab ->
            Box(
                Modifier
                    .offset(x = CapsuleInset + TabWidth * index, y = CapsuleInset)
                    .size(TabWidth, PillHeight)
                    .yomuPressable(onClick = { onSelected(tab) }, role = Role.Tab, shape = CircleShape, pressOutset = 0.dp)
                    .semantics {
                        contentDescription = tab.label
                        this.selected = tab == selected
                    },
                contentAlignment = Alignment.Center,
            ) {
                val filled = { (1f - abs(motion.pill - index)).coerceIn(0f, 1f) }
                Icon(tab.icon, contentDescription = null, tint = stack.ink, modifier = Modifier.size(24.dp).graphicsLayer { alpha = 1f - filled() })
                Icon(tab.selectedIcon, contentDescription = null, tint = stack.ink, modifier = Modifier.size(24.dp).graphicsLayer { alpha = filled() })
            }
        }
        TabNameBubble(tabs[under].label, shown = slipping) { bubble.pill }
    }
}

/** The name of the tab under the finger, in ink above the capsule. */
@Composable
private fun TabNameBubble(name: String, shown: Boolean, position: () -> Float) {
    val stack = YomuTheme.stack
    val show = animateFloatAsState(if (shown) 1f else 0f, MaterialTheme.motionScheme.fastEffectsSpec(), label = "tabName")
    Box(
        Modifier
            .clearAndSetSemantics { }
            // Takes no room in the capsule: centred over the pill, 12dp above it.
            .layout { measurable, constraints ->
                val name = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(0, 0) {
                    val along = (CapsuleInset + TabWidth / 2).toPx() + position() * TabWidth.toPx()
                    name.placeRelativeWithLayer((along - name.width / 2f).toInt(), -name.height - 12.dp.roundToPx()) {
                        val s = show.value
                        alpha = s
                        scaleX = 0.75f + 0.25f * s
                        scaleY = scaleX
                        translationY = 16.dp.toPx() * (1f - s)
                    }
                }
            }
            .background(stack.ink, CircleShape),
    ) {
        Text(
            name,
            style = StackType.Heading,
            color = stack.onInk,
            maxLines = 1,
            modifier = Modifier.layout { measurable, constraints ->
                val text = measurable.measure(constraints)
                val height = maxOf(40.dp.roundToPx(), text.height + 12.dp.roundToPx())
                layout(text.width + 36.dp.roundToPx(), height) { text.place(18.dp.roundToPx(), (height - text.height) / 2) }
            },
        )
    }
}

/** What floats over a page: the elevated sheet's colour, a hairline and a soft shadow. */
@Composable
private fun Modifier.floatingSurface(): Modifier {
    val stack = YomuTheme.stack
    val dark = MaterialTheme.colorScheme.surface.red < 0.5f
    val shadow = remember(dark) { Shadow(radius = 32.dp, offset = DpOffset(0.dp, 12.dp), color = Color.Black.copy(alpha = if (dark) 0.5f else 0.2f)) }
    return yomuStretchShadow(FloatingTabsHeight / 2, shadow)
        .background(stack.elevated, CircleShape)
        .border(1.dp, stack.rule, CircleShape)
}
