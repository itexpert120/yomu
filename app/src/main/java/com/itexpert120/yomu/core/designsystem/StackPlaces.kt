package com.itexpert120.yomu.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.itexpert120.yomu.core.designsystem.icons.StackIcons

/**
 * The top of a wide window: the app's places in the middle, the one you are in on a soft pill, and
 * the gear at the end. Drawn once over the top-level screens, so it holds still while the page under
 * it changes. In a narrower window the words start at the margin, clear of the actions at the end.
 */
@Composable
fun StackPlaces(
    places: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onOpenSettings: () -> Unit,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
        // Laid out at the start and drawn where the visible width puts it, so while a book pane
        // narrows the library the words keep to the middle of what is left, frame by frame.
        val move = LocalYomuWidthMove.current
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val density = LocalDensity.current
        val fullWidth = constraints.maxWidth
        val centred by remember(move, fullWidth, density) {
            derivedStateOf { fullWidth - move.endShift() >= with(density) { CentredFrom.toPx() } }
        }
        val centring by animateFloatAsState(if (centred) 1f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "placesCentring")
        // The pill glides between the words; where each word lies is only read while drawing.
        val bounds = remember(places) { mutableStateListOf(*Array(places.size) { Rect.Zero }) }
        val at by animateFloatAsState(selected.toFloat(), MaterialTheme.motionScheme.defaultSpatialSpec(), label = "placePill")
        Row(
            Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer {
                    val middle = (fullWidth - move.endShift() - size.width) / 2
                    val start = lerp((PlacesGutter - PlaceInset).toPx(), middle, centring)
                    translationX = if (rtl) -start else start
                }
                .widthIn(max = maxWidth - PlacesGutter - GearRoom)
                .horizontalScroll(rememberScrollState())
                .selectableGroup()
                .drawBehind {
                    val position = at.coerceIn(0f, places.lastIndex.toFloat())
                    val from = bounds[position.toInt()]
                    val to = bounds[(position.toInt() + 1).coerceAtMost(places.lastIndex)]
                    val share = position - position.toInt()
                    val pill = PillHeight.toPx()
                    drawRoundRect(
                        color = stack.raised,
                        topLeft = Offset(lerp(from.left, to.left, share), (size.height - pill) / 2),
                        size = Size(lerp(from.width, to.width, share), pill),
                        cornerRadius = CornerRadius(pill / 2),
                    )
                },
        ) {
            places.forEachIndexed { index, place ->
                val here = index == selected
                val color by animateColorAsState(
                    if (here) stack.ink else stack.muted,
                    MaterialTheme.motionScheme.defaultEffectsSpec(),
                    label = "place",
                )
                Box(
                    Modifier
                        .onPlaced { bounds[index] = it.boundsInParent() }
                        .heightIn(min = 48.dp)
                        // The pill gliding here is the answer to a tap; no tint under it.
                        .yomuPressable(onClick = { onSelect(index) }, role = Role.Tab, shape = CircleShape, pressOutset = 0.dp, pressColor = Color.Transparent)
                        .semantics { this.selected = here }
                        .padding(horizontal = PlaceInset),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(place, style = StackType.Button, color = color, maxLines = 1, softWrap = false)
                }
            }
        }
        YomuIconButton(
            StackIcons.Settings,
            "Settings",
            onOpenSettings,
            modifier = Modifier.align(Alignment.CenterEnd).yomuFollowVisibleEnd().padding(end = PlacesGutter - 12.dp),
            tint = stack.ink,
        )
    }
}

/** From this width the places stand in the middle with room on both sides for a screen's actions. */
private val CentredFrom = 760.dp

/** The margin of a wide window's top-level screens. */
private val PlacesGutter = 40.dp
private val PlaceInset = 18.dp
private val PillHeight = 38.dp
private val GearRoom = 84.dp
