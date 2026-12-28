package com.itexpert120.yomu.feature.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The ways on through a book, each the same upright page with what it does: Material Symbols has none for these. */
internal object PageTurnIcons {
    private const val PAGE = "M7 3.5H17A1.5 1.5 0 0 1 18.5 5V19A1.5 1.5 0 0 1 17 20.5H7A1.5 1.5 0 0 1 5.5 19V5A1.5 1.5 0 0 1 7 3.5Z"

    /** The page's lower corner turning over. */
    val Curl = icon("PageCurl", "M18.5 13V5A1.5 1.5 0 0 0 17 3.5H7A1.5 1.5 0 0 0 5.5 5V19A1.5 1.5 0 0 0 7 20.5H11", "M18.5 13C17.6 17.2 15.2 19.6 11 20.5C12.4 18.6 12.8 16.6 12.3 14.2C14.4 14.7 16.6 14.3 18.5 13Z")

    /** One page leaving to the side as the next follows it. */
    val Slide = icon("PageSlide", "M4 3.5H12.5A1.5 1.5 0 0 1 14 5V19A1.5 1.5 0 0 1 12.5 20.5H4", "M20.5 3.5H19A1.5 1.5 0 0 0 17.5 5V19A1.5 1.5 0 0 0 19 20.5H20.5", "M10.5 12H4M6.5 9.5L4 12L6.5 14.5")

    /** At once. */
    val Instant = icon("PageInstant", PAGE, "M12.8 7.8L9.3 12.6H14.7L11.2 16.4")

    /** Up and down. */
    val Scroll = icon("PageScroll", PAGE, "M12 7.5V16.5M9.7 9.8L12 7.5L14.3 9.8M9.7 14.2L12 16.5L14.3 14.2")

    private fun icon(name: String, vararg paths: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        paths.forEach { path ->
            addPath(addPathNodes(path), stroke = SolidColor(Color.Black), strokeLineWidth = 1.5f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
    }.build()
}
