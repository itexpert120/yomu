package com.itexpert120.yomu.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelFitTest {
    private fun fit(available: Float, vararg widths: Float) = fitLabels(widths.toList(), available, gap = 22f, minGap = 12f, minScale = 0.78f)

    @Test
    fun `a row with room keeps its gaps and its size`() {
        assertEquals(LabelFit(22f, 1f, true), fit(300f, 72f, 86f, 80f))
    }

    @Test
    fun `the gaps close before the text gets smaller`() {
        val fit = fit(268f, 72f, 86f, 80f)
        assertEquals(1f, fit.scale)
        assertEquals(15f, fit.gap)
    }

    @Test
    fun `then every label shrinks by the same amount and the row fits exactly`() {
        val fit = fit(276f, 94f, 112f, 104f)
        assertEquals(12f, fit.gap)
        assertTrue(fit.scale < 1f && fit.fits)
        assertEquals(276f, 310f * fit.scale + 24f, 0.01f)
    }

    @Test
    fun `text never gets smaller than the least size, the row scrolls instead`() {
        val fit = fit(200f, 94f, 112f, 104f)
        assertEquals(0.78f, fit.scale)
        assertFalse(fit.fits)
    }

    @Test
    fun `one label, or none, has no gaps to close`() {
        assertEquals(0.8f, fit(80f, 100f).scale, 0.001f)
        assertTrue(fit(80f).fits)
    }
}
