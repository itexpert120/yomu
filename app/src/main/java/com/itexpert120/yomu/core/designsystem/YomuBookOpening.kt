package com.itexpert120.yomu.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.toSize

/** The width of a book's cover as it waits in the middle of the page while the book opens. */
fun yomuOpeningCoverWidth(pageWidth: Dp, pageHeight: Dp): Dp = min(min(pageWidth * 0.6f, pageHeight * 0.55f * YomuBookCoverAspectRatio), 300.dp)

/**
 * A book opens from its own cover: the cover that stands beside the button that opens it
 * ([yomuOpeningCover]) moves to the middle of the page and waits there until the page is laid out.
 * The covers on screen report themselves here; navigation takes the one for the book being opened.
 */
@Stable
class YomuBookOpening {
    internal class Source(val bookId: String) {
        var coordinates: LayoutCoordinates? = null
        var cover: @Composable (Modifier) -> Unit = {}
    }

    /** A cover on its way to the page: where it stood in the window, and how to draw it. */
    class Flight internal constructor(internal val source: Source, val from: Rect) {
        val bookId: String get() = source.bookId
        val cover: @Composable (Modifier) -> Unit = source.cover
    }

    private val sources = mutableListOf<Source>()

    // The cover in flight has left its place, which stays empty until the page covers it.
    private var lifted by mutableStateOf<Flight?>(null)
    private var prepared: Flight? = null

    internal fun add(source: Source) {
        sources += source
    }

    internal fun remove(source: Source) {
        sources -= source
    }

    internal fun isLifted(source: Source): Boolean = lifted?.source === source

    /** The book's cover, from the page last opened that shows it; nothing if it is scrolled out of sight. */
    fun prepare(bookId: String) {
        prepared = sources.lastOrNull { it.bookId == bookId && it.coordinates?.isAttached == true }?.let { source ->
            val coordinates = source.coordinates ?: return@let null
            val from = Rect(coordinates.positionInWindow(), coordinates.size.toSize())
            val seen = coordinates.boundsInWindow()
            val whole = from.width * from.height
            Flight(source, from).takeIf { whole > 0f && seen.width * seen.height >= whole / 2 }
        }
    }

    fun take(bookId: String): Flight? = prepared?.takeIf { it.bookId == bookId }.also { prepared = null }

    fun lift(flight: Flight) {
        lifted = flight
    }

    fun land(flight: Flight) {
        if (lifted === flight) lifted = null
    }
}

val LocalYomuBookOpening = staticCompositionLocalOf<YomuBookOpening?> { null }

/** Marks a cover as the one its book opens from; [cover] draws it again on its way to the page. */
@Composable
fun Modifier.yomuOpeningCover(bookId: String, cover: @Composable (Modifier) -> Unit): Modifier {
    val opening = LocalYomuBookOpening.current ?: return this
    val source = remember(opening, bookId) { YomuBookOpening.Source(bookId) }
    val latest by rememberUpdatedState(cover)
    DisposableEffect(opening, source) {
        source.cover = { latest(it) }
        opening.add(source)
        onDispose { opening.remove(source) }
    }
    return this
        .graphicsLayer { alpha = if (opening.isLifted(source)) 0f else 1f }
        .onGloballyPositioned { source.coordinates = it }
}
