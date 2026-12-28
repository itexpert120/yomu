package com.itexpert120.yomu.core.designsystem

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout

/**
 * The body of a sheet that scrolls its own content. [fill] takes all the height the sheet has at the
 * moment, whatever the content (Browse, search: lists that must not jump as they fill); otherwise it
 * is as tall as its content, up to that.
 */
fun Modifier.yomuSheetHeight(fill: Boolean): Modifier = layout { measurable, constraints ->
    val height = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
    val placeable = measurable.measure(if (fill) constraints.copy(minHeight = height, maxHeight = height) else constraints.copy(minHeight = 0))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}
