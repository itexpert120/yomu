package com.itexpert120.yomu.data.reader

/**
 * Whether the book being read counts as finished, from its positions as they are reported.
 *
 * Where the book says its story ends ([onPosition] `pastStory` isn't null), reading past that point
 * finishes it, and so does reading to its very last page; jumping to either doesn't. It stays
 * finished anywhere in the back matter, and goes back to being read before it. Where the book
 * doesn't say, only its last page counts, however the reader got there.
 *
 * [finished]: already finished as the book opens. [held]: the reader took a finish back, so
 * only they can finish this book again, by hand.
 */
internal class BookFinish(finished: Boolean = false, private var held: Boolean = false) {
    var finished = finished
        private set

    // The last position: null until the first one, which is only where the book opened.
    private var last: Position? = null

    // A jump under way: positions reported until it has landed and settled aren't reading.
    private var jump: Jump? = null

    private data class Position(val place: String, val past: Boolean, val atEnd: Boolean)

    private class Jump(val from: String?, val at: Long, var landedAt: Long? = null)

    /** The reader is going elsewhere (contents, search, a link, the progress bar), at [nowMillis]. */
    fun jumped(nowMillis: Long) {
        jump = Jump(last?.place, nowMillis)
    }

    /** A position from another device, where the book is finished. */
    fun finishedElsewhere() {
        finished = true
    }

    /** Takes the finish back, for good. */
    fun undo() {
        held = true
        finished = false
    }

    /**
     * The reader is at [place] (any text that names the position). [atEnd]: the book's last page.
     * Returns whether the book is finished there.
     */
    fun onPosition(place: String, pastStory: Boolean?, atEnd: Boolean, nowMillis: Long): Boolean {
        val before = last
        last = Position(place, pastStory == true, atEnd)
        val reading = before != null && !landing(place, nowMillis)
        finished = when {
            pastStory == null -> atEnd && !held
            !pastStory -> false
            finished -> true
            held || !reading -> false
            else -> !before!!.past || (atEnd && !before.atEnd)
        }
        return finished
    }

    /** Whether this position belongs to a jump rather than to reading on. */
    private fun landing(place: String, nowMillis: Long): Boolean {
        val jump = jump ?: return false
        val landedAt = jump.landedAt
        return when {
            landedAt != null && nowMillis - landedAt > SETTLE_MILLIS -> false

            // It went nowhere, or never arrived.
            landedAt == null && nowMillis - jump.at > ARRIVAL_MILLIS -> false

            else -> {
                if (landedAt == null && place != jump.from) jump.landedAt = nowMillis
                true
            }
        }.also { if (!it) this.jump = null }
    }

    private companion object {
        // A chapter lays out in steps after a jump into it, each reported; a page can't be read faster.
        const val SETTLE_MILLIS = 800L

        // The longest a jump into a large chapter takes to land.
        const val ARRIVAL_MILLIS = 5_000L
    }
}
