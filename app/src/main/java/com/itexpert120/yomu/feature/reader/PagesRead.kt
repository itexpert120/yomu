package com.itexpert120.yomu.feature.reader

import com.itexpert120.yomu.core.model.BookPages

/**
 * The pages read in one session, from the positions as they're reported (KB of the book's text before
 * them). Only reading on counts: not what a jump skips, not a page gone back to and read again, and
 * not pages leafed through faster than anyone reads. Whatever turns the pages (a tap, a scroll),
 * the time since the session began earns the pages it can be credited with, at [PAGES_PER_MINUTE].
 */
internal class PagesRead {
    private var furthest: Double? = null
    private var known = false
    private var pages = 0.0
    private var earned = 0.0
    private var earnedAt = 0L

    fun start(position: Double?, nowMillis: Long) {
        furthest = position
        known = position != null
        pages = 0.0
        earned = 0.0
        earnedAt = nowMillis
    }

    /** The reader is going elsewhere: the next position is where reading goes on from. */
    fun jumped() {
        furthest = null
    }

    fun onPosition(position: Double?, nowMillis: Long) {
        if (position == null) return
        known = true
        earned = (earned + (nowMillis - earnedAt) / 60_000.0 * PAGES_PER_MINUTE).coerceAtMost(MAX_EARNED)
        earnedAt = nowMillis
        val from = furthest
        if (from == null) {
            furthest = position
            return
        }
        if (position <= from) return
        furthest = position
        val credit = BookPages.ofSize(position - from).coerceAtMost(earned)
        pages += credit
        earned -= credit
    }

    /** What the session came to; null when the book's size was never known. */
    fun finish(): Double? = pages.takeIf { known }

    private companion object {
        // 1,500 words a minute: well past any reader, far short of leafing.
        const val PAGES_PER_MINUTE = 6.0

        // A large screen of small type, both pages of it.
        const val MAX_EARNED = 6.0
    }
}
