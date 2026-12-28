package com.itexpert120.yomu.data.reader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BookFinishTest {
    private var now = 0L

    private fun BookFinish.read(place: String, past: Boolean?, atEnd: Boolean = false): Boolean {
        now += 10_000L
        return onPosition(place, past, atEnd, now)
    }

    private fun BookFinish.jumpTo(place: String, past: Boolean?, atEnd: Boolean = false): Boolean {
        now += 10_000L
        jumped(now)
        now += 300L
        return onPosition(place, past, atEnd, now)
    }

    @Test
    fun `reading past the end of the story finishes the book`() {
        val finish = BookFinish()
        assertFalse(finish.read("epilogue 1", past = false))
        assertFalse(finish.read("epilogue 2", past = false))
        assertTrue(finish.read("afterword", past = true))
        assertTrue(finish.read("index", past = true, atEnd = true))
        // Looking something up in the back matter leaves it finished; going back into the story doesn't.
        assertTrue(finish.jumpTo("notes", past = true))
        assertFalse(finish.read("epilogue 2", past = false))
    }

    @Test
    fun `jumping past it doesn't`() {
        val finish = BookFinish()
        finish.read("chapter 3", past = false)
        assertFalse(finish.jumpTo("index 1", past = true))
        // The chapter settling after the jump reports again.
        now += 200L
        assertFalse(finish.onPosition("index 1 (laid out)", pastStory = true, atEnd = false, nowMillis = now))
        assertFalse(finish.read("index 2", past = true))
        // Nor does landing on the last page, or that page being laid out again.
        assertFalse(finish.jumpTo("index 9", past = true, atEnd = true))
        assertFalse(finish.read("index 9 (bigger text)", past = true, atEnd = true))
        // Reading to the last page does: the book is over, whatever was skipped.
        finish.read("index 8", past = true)
        assertTrue(finish.read("index 9", past = true, atEnd = true))
    }

    @Test
    fun `a stale position after a jump isn't its landing`() {
        val finish = BookFinish()
        finish.read("epilogue 2", past = false)
        finish.jumped(now)
        assertFalse(finish.onPosition("epilogue 2", pastStory = false, atEnd = false, nowMillis = now + 50))
        assertFalse(finish.onPosition("index", pastStory = true, atEnd = false, nowMillis = now + 900))
    }

    @Test
    fun `reading on after a jump counts, and so does a jump that went nowhere`() {
        val finish = BookFinish()
        finish.read("chapter 1", past = false)
        finish.jumpTo("epilogue 1", past = false)
        finish.read("epilogue 2", past = false)
        assertTrue(finish.read("afterword", past = true))

        val stuck = BookFinish()
        stuck.read("epilogue 2", past = false)
        stuck.jumped(now)
        assertTrue(stuck.read("afterword", past = true))
    }

    @Test
    fun `opening past the end keeps what the book was`() {
        assertFalse(BookFinish().read("afterword", past = true))
        assertTrue(BookFinish(finished = true).read("afterword", past = true))
        assertFalse(BookFinish(finished = true).read("chapter 1", past = false))
    }

    @Test
    fun `undo holds, in this session and the next`() {
        val finish = BookFinish()
        finish.read("epilogue", past = false)
        assertTrue(finish.read("afterword", past = true))
        finish.undo()
        assertFalse(finish.read("index", past = true, atEnd = true))
        finish.read("epilogue", past = false)
        assertFalse(finish.read("afterword", past = true))

        val later = BookFinish(held = true)
        later.read("epilogue", past = false)
        assertFalse(later.read("afterword", past = true))
        assertFalse(BookFinish(held = true).read("last", past = null, atEnd = true))
        // Finished by hand since: the hold is gone, and the back matter leaves it finished.
        assertTrue(BookFinish(finished = true).read("afterword", past = true))
    }

    @Test
    fun `without a known story end the last page finishes, as ever`() {
        val finish = BookFinish()
        assertFalse(finish.read("chapter 1", past = null))
        assertTrue(finish.jumpTo("last page", past = null, atEnd = true))
        assertFalse(finish.read("page before", past = null))
    }

    @Test
    fun `a finish taken over from another device stands in the back matter`() {
        val finish = BookFinish()
        finish.read("chapter 1", past = false)
        finish.finishedElsewhere()
        assertTrue(finish.jumpTo("afterword", past = true))
    }
}
