package com.itexpert120.yomu.core.reader

/**
 * One spoken unit of the book: usually a sentence, as the page splits it.
 *
 * @property id stable within its chapter for as long as the chapter is loaded; the reader engine
 *   uses it to find the segment's text in the page again ([ReadAloudSource.highlight]).
 * @property text exactly the string the TTS engine is given and the string every character range
 *   is measured against (UTF-16 code units, which are Kotlin/Java and JavaScript string indices
 *   alike). Never blank. Kept under [MAX_LENGTH] by the page, which splits run-on sentences at a
 *   clause or word boundary.
 * @property language BCP-47 tag (`xml:lang`/`lang` of the block, else the book's), or null for the
 *   chapter's language.
 * @property locator the chapter and how far into it the segment starts.
 */
data class ReadAloudSegment(
    val id: String,
    val text: String,
    val language: String?,
    val locator: ReaderLocator,
) {
    companion object {
        const val MAX_LENGTH = 1_000
    }
}

/**
 * One section (reading-order resource) of segments, in reading order.
 *
 * @property key identifies the section to the source (its href, or index); opaque to the player.
 * @property startIndex the first segment at or after the position the chapter was asked from
 *   (0 when a whole chapter was asked for).
 */
data class ReadAloudChapter(
    val key: String,
    val title: String?,
    val language: String?,
    val segments: List<ReadAloudSegment>,
    val startIndex: Int = 0,
)

/**
 * Feeds whole-book read-aloud: the reader engine's side of the contract, implemented over the open
 * reading page. All calls come from the main thread; any of them may throw to report that the page
 * is gone, which ends read-aloud with an error.
 *
 * The page side is "Read aloud" in `yomu-reader.js`: it splits a section into sentences without
 * showing it, and turns the page after the words as they are spoken, unless the reader has turned
 * away to look at something else.
 */
interface ReadAloudSource {
    /** The chapter containing [start] (the current position when null), or null if there is none. */
    suspend fun segmentsFrom(start: ReaderLocator?): ReadAloudChapter?

    /** The whole chapter after [chapter] in reading order, or null at the end of the book. */
    suspend fun nextChapter(chapter: ReadAloudChapter): ReadAloudChapter?

    /** The whole chapter before [chapter] in reading order, or null at the start of the book. */
    suspend fun previousChapter(chapter: ReadAloudChapter): ReadAloudChapter?

    /**
     * Marks [segment] as being read and keeps it on screen, navigating to it when needed.
     * [range] is the word being spoken (UTF-16 indices into [ReadAloudSegment.text]; pass
     * `range.first` and `range.last + 1` as the page's `start`/`end`), when the TTS engine reports
     * words.
     */
    suspend fun highlight(segment: ReadAloudSegment, range: IntRange?)

    suspend fun clearHighlight()

    /** Brings the page back to what is being read, from wherever the reader has gone since. */
    fun followAgain() = Unit
}
