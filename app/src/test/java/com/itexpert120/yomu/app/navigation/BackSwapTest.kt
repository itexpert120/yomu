package com.itexpert120.yomu.app.navigation

import com.itexpert120.yomu.core.designsystem.backArrival
import com.itexpert120.yomu.core.designsystem.backPull
import com.itexpert120.yomu.core.designsystem.backResistance
import com.itexpert120.yomu.core.designsystem.backShade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackSwapTest {
    private fun BackSwap.at(clock: Float, dragging: Boolean = false, tap: Boolean = false, pull: Float = 0f) = update(clock, dragging, tap, pull, 0f)

    @Test
    fun `the pull is quick at first and ends at 300 dp`() {
        assertEquals(0f, backPull(0f), 0f)
        assertEquals(0.75f, backPull(150f), 0.001f)
        assertEquals(1f, backPull(400f), 0f)
    }

    @Test
    fun `a page that won't leave gives 64 dp at most`() {
        assertEquals(0f, backResistance(0f), 0f)
        assertTrue(backResistance(2000f) in 63f..64f)
    }

    @Test
    fun `the shade comes with the first of the pull and lifts as the page goes`() {
        assertEquals(0.3f, backShade(1f, 0f, dark = false), 0.001f)
        assertEquals(0.5f, backShade(0.5f, 0f, dark = true), 0.001f)
        assertEquals(0f, backShade(1f, 0.8f, dark = false), 0.001f)
    }

    @Test
    fun `the page underneath comes forward with the finger, then the rest of the way`() {
        assertEquals(0f, backArrival(0f, 0f), 0f)
        assertEquals(0.4f, backArrival(1f, 0f), 0.001f)
        assertEquals(1f, backArrival(0.5f, 1f), 0f)
    }

    @Test
    fun `a release goes on from the pull and lands as the clock runs out`() {
        val swap = BackSwap()
        swap.at(0.4f, dragging = true, pull = 0.6f)
        assertEquals(0f, swap.gone, 0f)
        var last = 0f
        for (i in 41..100) {
            swap.at(i / 100f)
            assertEquals(0.6f, swap.pull, 0f)
            assertTrue(swap.gone >= last)
            last = swap.gone
        }
        assertEquals(1f, last, 0f)
    }

    @Test
    fun `a cancel gives the pull back`() {
        val swap = BackSwap()
        swap.at(0.4f, dragging = true, pull = 0.6f)
        swap.at(0.2f)
        assertEquals(0.3f, swap.pull, 0.001f)
        assertEquals(0f, swap.gone, 0f)
        swap.at(0f)
        assertEquals(0f, swap.pull, 0f)
    }

    @Test
    fun `a back key plays the release from rest`() {
        val swap = BackSwap()
        swap.at(0.6f, tap = true)
        assertEquals(0f, swap.pull, 0f)
        assertTrue(swap.gone in 0.85f..1f)
    }
}
