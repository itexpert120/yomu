package com.itexpert120.yomu.core.designsystem

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The height of a tall sheet's body on a phone. [fill] opens it at that height whatever its
 * content (Browse, search: lists that must not jump as they fill); otherwise it is a cap and the
 * sheet hugs shorter content. The height is [fraction] of the window, always leaving the status
 * bar and a strip of page above the sheet, and above the keyboard when one is up — the insets are
 * read while laying out, so the sheet follows the keyboard without recomposing. Side sheets (the
 * full-height tablet panel) simply fill.
 */
@Composable
fun Modifier.yomuSheetHeight(fraction: Float, fill: Boolean): Modifier {
    if (LocalYomuSheetPresentation.current == YomuSheetPresentation.Side) {
        return if (fill) this.layout { m, c -> fixed(m, c, c.maxHeight) } else this
    }
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val statusBars = WindowInsets.statusBars
    val navigationBars = WindowInsets.navigationBars
    val ime = WindowInsets.ime
    return this.layout { measurable, constraints ->
        val keyboard = ime.getBottom(this)
        // The sheet's own chrome under its body: the gesture bar (hidden by a keyboard) and padding.
        val below = (if (keyboard > 0) 0 else navigationBars.getBottom(this)) + SheetChromeBelow.roundToPx()
        val room = windowHeight - keyboard - statusBars.getTop(this) - PageStripAbove.roundToPx() - below
        // The body runs on down behind the gesture bar (its rows add LocalYomuSheetBottomInset as
        // content padding), so the sheet's top stays where the room calls for.
        val behind = (if (keyboard > 0) 0 else navigationBars.getBottom(this)) + SheetBottomBreath.roundToPx()
        val target = minOf((windowHeight * fraction).roundToInt(), room).coerceAtLeast(MinSheetBody.roundToPx()) + behind
        if (fill) {
            fixed(measurable, constraints, target)
        } else {
            val placeable = measurable.measure(constraints.copy(maxHeight = target.coerceIn(constraints.minHeight, constraints.maxHeight)))
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
    }
}

private fun MeasureScope.fixed(
    measurable: Measurable,
    constraints: Constraints,
    height: Int,
): MeasureResult {
    val h = if (constraints.hasBoundedHeight) height.coerceIn(constraints.minHeight, constraints.maxHeight) else height
    val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
    return layout(placeable.width, h) { placeable.place(0, 0) }
}

/** Page left visible above a tall sheet, under the status bar. */
private val PageStripAbove = 40.dp

/** The phone sheet's padding below its body (YomuBottomSheet's top + bottom padding). */
private val SheetChromeBelow = 32.dp

private val MinSheetBody = 200.dp

/** The breathing room YomuBottomSheet keeps under content, above the gesture bar. */
private val SheetBottomBreath = 16.dp
