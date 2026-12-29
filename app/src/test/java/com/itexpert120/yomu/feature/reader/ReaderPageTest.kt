package com.itexpert120.yomu.feature.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.model.ReaderThemeMode
import com.itexpert120.yomu.core.reader.ReaderLocator
import com.itexpert120.yomu.core.reader.ReaderNeighbour
import com.itexpert120.yomu.core.reader.ReaderSpread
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
    fun marginWordsAreEquallyQuietOnEveryPage() {
        val custom = ReaderSettings(theme = ReaderThemeMode.Custom, customBackground = 0xFF20302A, customText = 0xFFE8F0EA)
        for (settings in ReaderThemeMode.entries.map { ReaderSettings(theme = it) } + custom) {
            val colors = settings.pageColors()
            val alpha = colors.marginRestAlpha()
            val shown = contrast(colors.muted.copy(alpha = alpha).compositeOver(colors.desk), colors.desk)
            assertTrue("${settings.theme} fades", alpha < 0.9f)
            assertEquals("${settings.theme}", 3.0, shown, 0.15)
        }
    }

    @Test
    fun aFingerOnTheBarNamesThePagesOfTheChapter() {
        assertEquals(40, chapterPageAt(0f, 40, 52))
        assertEquals(46, chapterPageAt(0.5f, 40, 52))
        assertEquals(51, chapterPageAt(1f, 40, 52))
        assertEquals(40, chapterPageAt(1f, 40, 40))
    }

    @Test
    fun theMarginShowsThePrintedPageAndSaysMoreOnceTapped() {
        assertEquals("112", marginPageLabel("112", "480", 23, tapped = false))
        assertEquals("112 of 480", marginPageLabel("112", "480", 23, tapped = true))
        assertEquals("112 and 113 of 480", marginPageLabel("112–113", "480", 23, tapped = true))
        assertEquals("23%", marginPageLabel(null, null, 23, tapped = false))
        assertEquals("23%", marginPageLabel(" ", null, 23, tapped = true))
        assertNull(marginPageLabel(null, null, null, tapped = true))
    }

    @Test
    fun contentsSaysWhereYouAre() {
        assertEquals("Page 112 of 480", placeLabel("112", "480", 23))
        assertEquals("Pages 112–113", placeLabel("112–113", null, 23))
        assertEquals("23%", placeLabel(null, null, 23))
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

    @Test
    fun facingPagesNeverShareANumber() {
        assertEquals(26 to 27, facingPageNumbers(26, 27))
        assertEquals(26 to 28, facingPageNumbers(26, 28))
        assertEquals(26 to 27, facingPageNumbers(27, 27))
        assertEquals(1 to 2, facingPageNumbers(1, 1))
    }

    @Test
    fun eachPageOfASpreadHasItsOwnNumber() {
        val locator = ReaderLocator("{}", null, null, "a", spread = ReaderSpread(0.25, facing = true))
        val state = ReadingExperienceState(title = "", locator = locator, page = 28, pageCount = 100)
        assertEquals(listOf("26", "28"), state.spreadPages)
        assertEquals(listOf("112", "113"), state.copy(pageLabel = "112–113").spreadPages)
        // The chapter ends on the first page: the other is blank, and says nothing.
        assertEquals(listOf("28", null), state.copy(locator = locator.copy(spread = ReaderSpread(0.25, facing = false))).spreadPages)
        assertNull(state.copy(locator = locator.copy(spread = null)).spreadPages)
        assertNull(state.copy(page = null, pageCount = null).spreadPages)
    }

    @Test
    fun aChapterBesideAnotherHasItsOwnNameAndNumber() {
        fun at(neighbour: ReaderNeighbour?, facing: Boolean = true) = ReadingExperienceState(
            title = "Book",
            chapterTitle = "Two",
            locator = ReaderLocator("{}", null, null, "a", spread = ReaderSpread(0.27, facing, neighbour)),
            page = 28,
            pageCount = 100,
        )
        val next = at(ReaderNeighbour("Three", first = false))
        assertEquals(listOf("28", "29"), next.spreadPages)
        assertEquals(listOf("Two", "Three"), next.spreadTitles)
        val previous = at(ReaderNeighbour("One", first = true))
        assertEquals(listOf("27", "28"), previous.spreadPages)
        assertEquals(listOf("One", "Two"), previous.spreadTitles)
        assertEquals(listOf("Two", "Two"), at(null).spreadTitles)
        assertEquals(listOf("Two", null), at(null, facing = false).spreadTitles)
    }
}
