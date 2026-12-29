package com.itexpert120.yomu.core.designsystem

import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * A container laid out narrower than it can be (the library beside a book pane): [fullExtra] is
 * how many px wider its full width is than its current layout, read while measuring. Provided by
 * whoever narrows it; 0 by default. It also remembers the grid cell size a [yomuSteadyAdaptiveCells]
 * grid had at full width, so a narrower layout keeps exactly that size.
 */
@Stable
class YomuWidthMove(val fullExtra: () -> Int) {
    internal var fullCellPx = 0

    /** The room a narrowed grid's columns leave at its end, as its own size keeps them from filling it. */
    internal var leftoverPx = 0

    /**
     * While what covers the container's end is moving, how far in px the uncovered end stands inside
     * the laid-out one; 0 at rest. Read while drawing.
     */
    var endShift: () -> Float = { 0f }

    /** How many px narrower than its full width the container rests once it is narrowed. */
    var roomPx = 0f
}

/**
 * Keeps an element that sits at its container's end edge (a title row's actions) at the
 * container's visible end while that end moves ([YomuWidthMove.endShift]): it slides with the edge
 * 1:1, in the draw phase, so the pane never covers it, and is back in its laid-out place at
 * rest. The shift is set with the element's placement, so it is right from the frame the container
 * is laid out at another width, and none is left over from the layout before.
 */
fun Modifier.yomuFollowVisibleEnd(): Modifier = composed {
    val move = LocalYomuWidthMove.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) { translationX = move.endShift() * if (rtl) 1f else -1f }
        }
    }
}

/**
 * A page that runs on under the floating pane beside it, laid out at the full width: what scrolls in
 * it is seen in the pane's margins and round its corners instead of ending in a straight cut. It
 * keeps [yomuPaneRoom] clear at its end for whatever has to stay in view.
 */
fun Modifier.yomuUnderPane(): Modifier = composed {
    val move = LocalYomuWidthMove.current
    layout { measurable, constraints ->
        val extra = if (constraints.hasBoundedWidth) move.fullExtra() else 0
        val placeable = measurable.measure(
            if (extra > 0) constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra) else constraints,
        )
        layout(placeable.width - extra, placeable.height) { placeable.placeRelative(0, 0) }
    }
}

/** How much of a [yomuUnderPane] page's end the pane covers at rest; 0 without one. */
@Composable
fun yomuPaneRoom(): Dp {
    val move = LocalYomuWidthMove.current
    return with(LocalDensity.current) { move.fullExtra().toDp() }
}

/** A full-width row of a [yomuSteadyAdaptiveCells] grid that reaches the grid's end, not its last column's. */
internal fun Modifier.yomuToGridEnd(): Modifier = composed {
    val move = LocalYomuWidthMove.current
    layout { measurable, constraints ->
        val extra = if (constraints.hasBoundedWidth) move.leftoverPx else 0
        val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = if (extra > 0) constraints.maxWidth + extra else constraints.maxWidth))
        layout(placeable.width - extra, placeable.height) { placeable.placeRelative(0, 0) }
    }
}

val LocalYomuWidthMove = staticCompositionLocalOf { YomuWidthMove { 0 } }

/**
 * Adaptive grid columns of at least [minSize] whose cells never change size when their container
 * is narrowed ([LocalYomuWidthMove]): at full width a cell is [GridCells.Adaptive]'s size (whole
 * pixels, the row's few leftover pixels at its end), and a narrower layout keeps exactly the cell
 * size the grid had at full width and just fits fewer of them. So opening a book pane beside the
 * library only changes how many covers fit in a row — keyed covers glide to their new places by
 * translation — never their size, and closing it gives back the very same layout.
 */
@Composable
fun yomuSteadyAdaptiveCells(minSize: Dp): GridCells {
    val move = LocalYomuWidthMove.current
    return remember(minSize, move) { SteadyAdaptiveCells(minSize, move) }
}

/**
 * The cell sizes for [available] px, [spacing] apart: [fullCellPx] (the full-width cell size, 0 if
 * unknown) when narrowed by [fullExtra] px, else the adaptive size for [minSizePx].
 */
internal fun steadyCellSizes(available: Int, fullExtra: Int, minSizePx: Int, spacing: Int, fullCellPx: Int = 0): List<Int> {
    val full = available + fullExtra.coerceAtLeast(0)
    val cell = if (fullExtra > 0 && fullCellPx > 0) {
        fullCellPx
    } else {
        val fullCount = ((full + spacing) / (minSizePx + spacing)).coerceAtLeast(1)
        ((full - spacing * (fullCount - 1)) / fullCount).coerceAtLeast(1)
    }
    val count = ((available + spacing) / (cell + spacing)).coerceAtLeast(1)
    return List(count) { cell.coerceAtMost(available.coerceAtLeast(1)) }
}

private class SteadyAdaptiveCells(private val minSize: Dp, private val move: YomuWidthMove) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val extra = move.fullExtra()
        val sizes = steadyCellSizes(availableSize, extra, minSize.roundToPx(), spacing, move.fullCellPx)
        if (extra <= 0) move.fullCellPx = sizes.first()
        move.leftoverPx = (availableSize - sizes.sum() - spacing * (sizes.size - 1)).coerceAtLeast(0)
        return sizes
    }
}
