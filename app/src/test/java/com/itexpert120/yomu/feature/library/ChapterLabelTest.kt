package com.itexpert120.yomu.feature.library

import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterLabelTest {
    @Test
    fun numberedTitlesKeepTheirNumber() {
        assertEquals("Chapter 124", chapterLabel("Chapter 124: Wrapping Up Work"))
        assertEquals("Chapter IV", chapterLabel("Chapter IV. The Rabbit Sends in a Little Bill"))
        assertEquals("Part 2", chapterLabel("Part 2 — The Return"))
        assertEquals("CHAPTER I", chapterLabel("CHAPTER I - Down the Rabbit-Hole"))
    }

    @Test
    fun otherTitlesStayWhole() {
        assertEquals("Crimson", chapterLabel("Crimson"))
        assertEquals("Chapter 17", chapterLabel("Chapter 17"))
        assertEquals("Foreword", chapterLabel("  Foreword "))
        assertEquals("The Book of Sand", chapterLabel("The Book of Sand"))
    }
}
