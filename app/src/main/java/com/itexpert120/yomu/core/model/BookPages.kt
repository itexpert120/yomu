package com.itexpert120.yomu.core.model

import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * A book's length in pages, for the books (most of them) that carry no printed page numbers: a page
 * is [WORDS_PER_PAGE] words, measured from the size of the book's text, so the count never changes
 * with the screen or the text size. Every place in the app that names a page uses this one measure.
 */
object BookPages {
    const val WORDS_PER_PAGE = 250

    // About six characters a word with its space, plus the markup around them in a chapter file.
    const val BYTES_PER_WORD = 9.0

    const val KB_PER_PAGE = WORDS_PER_PAGE * BYTES_PER_WORD / 1024.0

    // A stored progress is a Float: page 8 of 20 must not come back as 7.9999.
    private const val ROUNDING = 1e-4

    /** The pages in [totalKb] KB of chapter files; null when the size isn't known. */
    fun count(totalKb: Double?): Int? = totalKb?.takeIf { it > 0.0 }?.let { (it / KB_PER_PAGE).roundToInt().coerceAtLeast(1) }

    /** How many pages [kb] KB of chapter files make, fractions kept. */
    fun ofSize(kb: Double): Double = kb / KB_PER_PAGE

    /** The page [progress] (0..1) of the way through a book of [count] pages. */
    fun at(progress: Double, count: Int): Int = (progress * count + ROUNDING).toInt().plus(1).coerceIn(1, count)

    /** "8,510": a page number as the reader's language groups it. */
    fun number(page: Int): String = NumberFormat.getIntegerInstance().format(page)

    /** "149 of 480", or "31%" while the length isn't known. */
    fun place(progress: Double, count: Int?): String = if (count != null) "${number(at(progress, count))} of ${number(count)}" else "${(progress * 100).toInt().coerceIn(1, 99)}%"
}
