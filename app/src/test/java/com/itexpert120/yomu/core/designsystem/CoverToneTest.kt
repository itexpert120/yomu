package com.itexpert120.yomu.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverToneTest {
    private val covers = listOf(
        0xFFFFFFFF, 0xFF000000, 0xFFFFE94A, 0xFFE4B7C0, 0xFF0B2A6B, 0xFFE33B1F, 0xFF00FF66, 0xFF7B1FA2, 0xFF8A8A8A, 0xFFF3E7CF,
    ).map { Color(it) }

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test
    fun `words read on every cover's colour`() {
        for (base in listOf(StackColors.Light, StackColors.Dark, StackColors.Black)) {
            for (seed in covers) {
                val on = base.onCover(seed)
                listOf(on.sheet, on.raised).forEach { surface ->
                    listOf(on.ink, on.body, on.muted, on.faint, on.danger).forEach { text ->
                        assertTrue("$seed ${contrast(text, surface)}", contrast(text, surface) >= 4.5f)
                    }
                }
                assertTrue(contrast(on.onAccent, on.accent) >= 7f)
            }
        }
    }

    @Test
    fun `the main colour wins over the larger grey`() {
        val white = 0xFFFFFFFF.toInt()
        val red = 0xFFC02010.toInt()
        val seed = Color(CoverTone.seed(IntArray(1000) { if (it < 700) white else red }))
        assertTrue(seed.red > seed.green * 2 && seed.red > seed.blue * 2)
    }

    @Test
    fun `a small stamp of colour on white stays neutral`() {
        val seed = Color(CoverTone.seed(IntArray(1000) { if (it < 970) 0xFFFFFFFF.toInt() else 0xFFC02010.toInt() }))
        val spread = maxOf(seed.red, seed.green, seed.blue) - minOf(seed.red, seed.green, seed.blue)
        assertEquals(0f, spread, 0.06f)
    }
}
