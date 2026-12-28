package com.itexpert120.yomu.feature.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.node.Ref
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPopupEnter
import com.itexpert120.yomu.core.designsystem.yomuPopupExit
import com.itexpert120.yomu.core.designsystem.yomuPressable
import kotlinx.coroutines.launch

/** Something could not be saved: the only notice with an icon, and it stays until it is dealt with. */
@Composable
internal fun SaveFailureNotice(text: String?, onRetry: () -> Unit) {
    ReaderFloatingNotice(value = text) { shown ->
        ReaderNotice(text = shown, icon = StackIcons.Error, action = "Retry", onAction = onRetry)
    }
}

/**
 * The reader's one notice: a small capsule in the bottom margin, where the page number was, so it
 * never covers the text. A few words and at most one [action]; [onDismiss] adds a × for an offer
 * that would otherwise stay.
 */
@Composable
internal fun ReaderNotice(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    onDismiss: (() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            // A capsule of one line; a long device name or large text takes a second.
            .readerFloatingCard(RoundedCornerShape(24.dp))
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = stack.danger, modifier = Modifier.padding(start = 12.dp).size(20.dp))
        Text(
            text = text,
            color = stack.ink,
            style = StackType.Body.copy(fontWeight = FontWeight.Medium),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).padding(start = if (icon != null) 10.dp else 16.dp, end = if (action == null && onDismiss == null) 16.dp else 8.dp),
        )
        if (action != null) ReaderNoticeAction(action, onAction)
        if (onDismiss != null) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).yomuPressable(onClick = onDismiss, shape = CircleShape).semantics { contentDescription = "Dismiss" },
                contentAlignment = Alignment.Center,
            ) { Icon(StackIcons.Close, contentDescription = null, tint = stack.muted, modifier = Modifier.size(20.dp)) }
        }
    }
}

/** A notice's action: a raised capsule inside it. */
@Composable
private fun RowScope.ReaderNoticeAction(label: String, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Box(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .yomuPressable(onClick = onClick, shape = CircleShape)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = stack.ink, style = StackType.Body.copy(fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/**
 * Where a notice floats: the bottom margin, in a window of its own so it also stands over an open
 * sheet. It grows from the bottom edge and stays composed until its exit has played, still showing
 * the last [value]. With [onSwipeAway], pushing it down puts it away.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T : Any> ReaderFloatingNotice(value: T?, onSwipeAway: (() -> Unit)? = null, content: @Composable (T) -> Unit) {
    val visibleState = remember { MutableTransitionState(false) }
    if (visibleState.targetState != (value != null)) visibleState.targetState = value != null
    val last = remember { Ref<T>() }
    if (value != null) last.value = value
    if (!visibleState.currentState && !visibleState.targetState) return

    val margins = rememberReaderMargins()
    val scope = rememberCoroutineScope()
    val pushed = remember(value != null) { Animatable(0f) }
    val back = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val lift by animateDpAsState(LocalReaderNoticeLift.current, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "noticeLift")
    // Unclipped: clipping would move it up in one frame when the system's bars come with the controls.
    Popup(alignment = Alignment.BottomCenter, offset = IntOffset(0, with(LocalDensity.current) { -lift.roundToPx() }), properties = PopupProperties(clippingEnabled = false)) {
        AnimatedVisibility(visibleState = visibleState, enter = yomuPopupEnter(BottomCenterOrigin), exit = yomuPopupExit(BottomCenterOrigin)) {
            // The padding sits inside the popup window so the shadow isn't clipped by it.
            Box(
                modifier = Modifier
                    .padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = (margins.numberBottom - 16.dp).coerceAtLeast(8.dp))
                    .widthIn(max = 420.dp)
                    .graphicsLayer { translationY = pushed.value }
                    .then(
                        if (onSwipeAway == null) {
                            Modifier
                        } else {
                            Modifier.draggable(
                                state = rememberDraggableState { delta -> scope.launch { pushed.snapTo((pushed.value + delta).coerceAtLeast(0f)) } },
                                orientation = Orientation.Vertical,
                                onDragStopped = { velocity ->
                                    if (velocity > 600f || pushed.value > 40f) onSwipeAway() else pushed.animateTo(0f, back)
                                },
                            )
                        },
                    ),
            ) {
                last.value?.let { content(it) }
            }
        }
    }
}

/** How far notices stand above the bottom margin, while the progress bar is in it. */
internal val LocalReaderNoticeLift = compositionLocalOf { 0.dp }

private val BottomCenterOrigin = TransformOrigin(0.5f, 1f)
