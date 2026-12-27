package com.itexpert120.yomu.feature.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.model.ReaderThemeMode
import com.itexpert120.yomu.data.reader.withRecent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPageTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun everyPageThemeKeepsItsWordsReadable() {
        for (theme in ReaderThemeMode.entries) {
            val colors = ReaderSettings(theme = theme).pageColors()
            for ((name, surface) in listOf("page" to colors.desk, "sheet" to colors.sheet)) {
                assertTrue("$theme ink on $name", contrast(colors.ink, surface) >= 7.0)
                assertTrue("$theme muted on $name", contrast(colors.muted, surface) >= 4.5)
                assertTrue("$theme danger on $name", contrast(colors.danger, surface) >= 4.5)
            }
            assertTrue("$theme muted on raised", contrast(colors.muted, colors.raised) >= 4.5)
            assertTrue("$theme on ink", contrast(colors.onInk, colors.ink) >= 4.5)
        }
    }

    @Test
    fun theMarginShowsThePrintedPageAndSaysMoreOnceTapped() {
        assertEquals("112", marginPageLabel("112", "480", 23, tapped = false))
        assertEquals("112 of 480", marginPageLabel("112", "480", 23, tapped = true))
        assertEquals("112 and 113 of 480", marginPageLabel("112–113", "480", 23, tapped = true))
        assertEquals("23%", marginPageLabel(null, null, 23, tapped = false))
        assertEquals("23% of the book", marginPageLabel(" ", null, 23, tapped = true))
        assertNull(marginPageLabel(null, null, null, tapped = true))
    }

    @Test
    fun contentsSaysWhereYouAre() {
        assertEquals("Page 112 of 480", placeLabel("112", "480", 23))
        assertEquals("Pages 112–113", placeLabel("112–113", null, 23))
        assertEquals("23% of the book", placeLabel(null, null, 23))
        assertNull(placeLabel(null, null, null))
    }

    @Test
    fun theMenuNeedsTheControlsAndLeavesWithThem() {
        val open = reduceChrome(ReaderChromeState(), ReaderAction.OpenMenu)
        assertTrue(open.menuOpen && open.controlsVisible)
        assertFalse(reduceChrome(open, ReaderAction.ToggleChrome).menuOpen)
        assertFalse(reduceChrome(open, ReaderAction.OpenSearch).menuOpen)
    }

    @Test
    fun recentSearchesKeepTheNewestOnce() {
        assertEquals(listOf("Rain", "moon"), withRecent(listOf("moon", "rain"), " Rain "))
        assertEquals(5, withRecent(List(5) { "$it" }, "new").size)
        assertEquals(listOf("moon"), withRecent(listOf("moon"), "  "))
    }
}
