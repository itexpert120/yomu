package com.itexpert120.yomu.feature.contents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentsTitlesTest {
    @Test
    fun chapterNumbersComeApartFromTheirNames() {
        assertEquals(ContentsTitle("1", "Crimson"), chapterTitle("Chapter 1: Crimson"))
        assertEquals(ContentsTitle("60", "Second Blasphemy Slate"), chapterTitle("Chapter 60 - Second Blasphemy Slate"))
        assertEquals(ContentsTitle("3", "Love"), chapterTitle("3. Love"))
        assertEquals(ContentsTitle("IV", "The Whale"), chapterTitle("CHAPTER IV. The Whale"))
    }

    @Test
    fun titlesWithoutBothPartsStayWhole() {
        listOf("Foreword", "Chapter 12", "1984", "Chapter One", "Chapters of a Life", "21 Days Later", "Chapter Mild Weather").forEach {
            assertEquals(ContentsTitle(null, it), chapterTitle(it))
        }
    }

    @Test
    fun volumesAreNamedByTheirName() {
        assertEquals(ContentsTitle("Volume 1", "Clown"), volumeTitle("Volume 1: Clown"))
        assertEquals(ContentsTitle("Part Two", "The River"), volumeTitle("Part Two – The River"))
        assertEquals(ContentsTitle(null, "Volume 1"), volumeTitle("Volume 1"))
        assertEquals(ContentsTitle(null, "The Book of Hours"), volumeTitle("The Book of Hours"))
    }

    @Test
    fun numbersGetAColumnOnlyWhenMostChaptersHaveOne() {
        assertTrue(numbersInColumn(listOf("Foreword", "Chapter 1: A", "Chapter 2: B")))
        assertFalse(numbersInColumn(listOf("Foreword", "The River", "3. Interlude")))
    }

    @Test
    fun aVolumeSaysHowMuchOfItIsRead() {
        assertEquals("218 chapters", volumeTally(218, 0))
        assertEquals("14 of 218 read", volumeTally(218, 14))
        assertEquals("all 218 read", volumeTally(218, 218))
        assertNull(volumeTally(0, 0))
    }
}
