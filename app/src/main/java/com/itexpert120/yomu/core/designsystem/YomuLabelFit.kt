package com.itexpert120.yomu.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How a row of one-line labels fits a width: the [gap] between them, and the [scale] their text is
 * set at, the same for all of them so the row stays even. Still wider than the room at the least of
 * both, the row has to scroll ([fits] is false).
 */
data class LabelFit(val gap: Float, val scale: Float, val fits: Boolean)

/** Closes the gaps first, down to [minGap], and only then makes the text smaller, down to [minScale]. */
fun fitLabels(widths: List<Float>, available: Float, gap: Float, minGap: Float, minScale: Float): LabelFit {
    val text = widths.sum()
    val gaps = (widths.size - 1).coerceAtLeast(0)
    if (text <= 0f || text + gap * gaps <= available) return LabelFit(gap, 1f, true)
    if (text + minGap * gaps <= available) return LabelFit((available - text) / gaps, 1f, true)
    val scale = (available - minGap * gaps) / text
    return LabelFit(minGap, scale.coerceIn(minScale, 1f), scale >= minScale)
}

/** [fitLabels] for [labels] set in [style], measured at the reader's own text size. */
@Composable
internal fun rememberLabelFit(labels: List<String>, style: TextStyle, available: Dp, gap: Dp, minGap: Dp, minScale: Float = LabelMinScale): LabelFit {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    return remember(measurer, density, labels, style, available, gap, minGap, minScale) {
        with(density) {
            val widths = labels.map { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width + 1f }
            fitLabels(widths, available.toPx(), gap.toPx(), minGap.toPx(), minScale)
        }
    }
}

/** [style] at the fit's size. Through pixels: Android scales small text sizes more than large ones. */
internal fun TextStyle.fitted(fit: LabelFit, density: Density): TextStyle = if (fit.scale >= 1f) this else copy(fontSize = with(density) { (fontSize.toPx() * fit.scale).toSp() })

/** [style]'s labels, one to a cell of [cell] width: one size for all, from the widest of them. */
@Composable
internal fun rememberCellStyle(labels: List<String>, style: TextStyle, cell: Dp): TextStyle {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    return remember(measurer, density, labels, style, cell) {
        val widest = labels.maxOf { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width + 1f }
        style.fitted(fitLabels(listOf(widest), with(density) { cell.toPx() }, 0f, 0f, LabelMinScale), density)
    }
}

/** Large text gives back at most this much: at 130% a label is still a little over its normal size. */
internal const val LabelMinScale = 0.78f

/** The least room between two labels that still reads as two. */
internal val LabelMinGap = 12.dp
