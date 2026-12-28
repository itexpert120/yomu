package com.itexpert120.yomu.feature.reader

import com.itexpert120.yomu.data.readaloud.ReadAloudVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class BookReadAloudTest {
    private fun voice(name: String, tag: String, online: Boolean = false, installed: Boolean = true) = ReadAloudVoice(name, tag, quality = 400, requiresNetwork = online, installed = installed)

    @Test
    fun `voices are named by place and numbered, the book's own country first`() {
        val choices = voiceChoices(
            listOf(
                voice("us-b", "en-US", online = true),
                voice("us-a", "en-US"),
                voice("au", "en-AU"),
                voice("gb", "en-GB"),
                voice("us-missing", "en-US", installed = false),
            ),
            language = "en-GB",
            display = Locale.US,
        )
        assertEquals(listOf("United Kingdom", "Australia", "United States 1", "United States 2"), choices.map { it.label })
        assertEquals(listOf("gb", "au", "us-a", "us-b"), choices.map { it.name })
        assertTrue(choices.last().online)
    }

    @Test
    fun `speeds drop a needless decimal`() {
        assertEquals("1×", rateLabel(1f))
        assertEquals("1${java.text.DecimalFormatSymbols.getInstance().decimalSeparator}2×", rateLabel(1.2f))
    }

    @Test
    fun `starting puts the menu away and brings the controls`() {
        val started = reduceChrome(ReaderChromeState(controlsVisible = true, menuOpen = true), ReaderAction.ReadAloud(ReadAloudCommand.Start()))
        assertTrue(started.readAloudPlayerVisible)
        assertFalse(started.controlsVisible)
        assertFalse(started.menuOpen)
        val options = reduceChrome(started, ReaderAction.ReadAloud(ReadAloudCommand.OpenOptions))
        assertTrue(options.readAloudSheetVisible)
        assertFalse(options.controlsVisible)
    }

    @Test
    fun aChapterIsMeasuredByItsCharacters() {
        val chapter = SpokenChapter("1", "One", listOf("a".repeat(100), "b".repeat(300), "c".repeat(500)))
        assertEquals(0f, chapter.startOf(0))
        assertEquals(4f / 9f, chapter.startOf(2))
        assertEquals(0, chapter.sentenceAt(0f))
        assertEquals(1, chapter.sentenceAt(0.2f))
        assertEquals(2, chapter.sentenceAt(1f))
        assertEquals(1, chapter.minutes(1f, 1f))
        assertEquals(2, chapter.minutes(1f, 0.5f))
    }

    @Test
    fun thePlayerOpensOverThePageAndLeavesTheSmallControls() {
        val open = reduceChrome(ReaderChromeState(controlsVisible = true), ReaderAction.ReadAloud(ReadAloudCommand.OpenPlayer))
        assertTrue(open.readAloudPlayerVisible)
        assertFalse(open.controlsVisible)
        // Put away, it leaves the small controls over the page.
        val closed = reduceChrome(open, ReaderAction.ReadAloud(ReadAloudCommand.ClosePlayer))
        assertFalse(closed.readAloudPlayerVisible)
        assertTrue(closed.controlsVisible)
    }
}
