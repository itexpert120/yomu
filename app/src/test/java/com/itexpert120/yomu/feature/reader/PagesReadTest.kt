package com.itexpert120.yomu.feature.reader

import com.itexpert120.yomu.core.model.BookPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PagesReadTest {
    private val page = 1 / BookPages.ofSize(1.0)
    private val minute = 60_000L

    @Test
    fun `pages turned at a reader's pace count`() {
        val read = PagesRead().apply { start(10 * page, 0) }
        for (turn in 1..5) read.onPosition((10 + turn) * page, turn * minute)
        assertEquals(5.0, read.finish()!!, 0.001)
    }

    @Test
    fun `a scroll's many small steps add up to the same`() {
        val read = PagesRead().apply { start(0.0, 0) }
        for (step in 1..200) read.onPosition(step * page / 100, step * 600L)
        assertEquals(2.0, read.finish()!!, 0.001)
    }

    @Test
    fun `a jump's distance doesn't count, reading on from there does`() {
        val read = PagesRead().apply { start(0.0, 0) }
        read.jumped()
        read.onPosition(200 * page, minute)
        read.onPosition(201 * page, 2 * minute)
        assertEquals(1.0, read.finish()!!, 0.001)
    }

    @Test
    fun `going back and coming forward again counts once`() {
        val read = PagesRead().apply { start(0.0, 0) }
        listOf(1, 2, 1, 0, 1, 2, 3).forEachIndexed { index, at -> read.onPosition(at * page, (index + 1) * minute) }
        assertEquals(3.0, read.finish()!!, 0.001)
    }

    @Test
    fun `leafing through isn't reading`() {
        val read = PagesRead().apply { start(0.0, 0) }
        for (turn in 1..60) read.onPosition(turn * page, turn * 500L)
        assertEquals(3.0, read.finish()!!, 0.1)
    }

    @Test
    fun `without a known size there is no count`() {
        val read = PagesRead().apply { start(null, 0) }
        read.onPosition(null, minute)
        assertNull(read.finish())
    }

    @Test
    fun `a new session starts from nothing`() {
        val read = PagesRead().apply { start(0.0, 0) }
        read.onPosition(page, minute)
        read.finish()
        read.start(page, 10 * minute)
        assertEquals(0.0, read.finish()!!, 0.0)
    }
}
