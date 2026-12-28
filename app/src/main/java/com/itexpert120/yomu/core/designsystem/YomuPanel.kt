package com.itexpert120.yomu.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/*
 * The panel that floats by the end edge of a wide window: a book beside the library, and what is a
 * bottom sheet on a phone. Rounded all round, off every edge, over a page that stays in use.
 */

val YomuFloatingPanelWidth: Dp = 392.dp

/** The room between the panel and the window's edges. */
val YomuFloatingPanelMargin: Dp = 20.dp

private val PanelCorner = 32.dp
private val PanelShape = RoundedCornerShape(PanelCorner)
private val PanelShadow = Shadow(radius = 40.dp, spread = (-12).dp, offset = DpOffset(0.dp, 12.dp), color = Color.Black.copy(alpha = 0.28f))

/** Keeps the panel its margin from the top, end and bottom, and out of the system bars. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Modifier.yomuFloatingPanelInsets(): Modifier {
    val top = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    return padding(
        top = maxOf(top, YomuFloatingPanelMargin),
        end = YomuFloatingPanelMargin,
        bottom = maxOf(bottom, YomuFloatingPanelMargin),
    )
}

/** The panel's surface in [colors]. */
fun Modifier.yomuFloatingPanel(colors: StackColors): Modifier = this
    .yomuStretchShadow(PanelCorner, PanelShadow)
    .clip(PanelShape)
    .background(colors.elevated)
    .border(1.dp, colors.rule, PanelShape)
