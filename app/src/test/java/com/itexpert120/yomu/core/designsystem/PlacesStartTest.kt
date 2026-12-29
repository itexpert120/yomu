package com.itexpert120.yomu.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesStartTest {
    private fun start(visible: Float, full: Float) = placesStart(visible, full, room = 412f, words = 330f, margin = 22f, centredFrom = 760f)

    @Test
    fun `at rest the words are in the middle, or at the margin where it is narrow`() {
        assertEquals(475f, start(1280f, 1280f), 0.01f)
        assertEquals(269f, start(868f, 1280f), 0.01f)
        assertEquals(22f, start(688f, 1100f), 0.01f)
    }

    @Test
    fun `as a pane opens they only ever move toward their place and never past it`() {
        for (full in listOf(1000f, 1100f, 1280f)) {
            val path = (0..412).map { start(full - it, full) }
            assertTrue(path.zipWithNext().all { (a, b) -> b <= a })
            assertTrue(path.all { it in path.last()..path.first() })
            // No jump: a pixel of the pane is never more than a pixel or so of the words.
            assertTrue(path.zipWithNext().all { (a, b) -> a - b < 1.2f })
        }
    }
}
