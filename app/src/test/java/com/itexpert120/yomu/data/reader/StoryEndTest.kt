package com.itexpert120.yomu.data.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StoryEndTest {
    /** A book of one file per title, all the same size. */
    private fun end(vararg titles: String?) = place(titles.mapIndexed { i, title -> StorySection(i, title = title) })

    private fun place(sections: List<StorySection>, sizes: List<Int> = List(sections.maxOf { it.resourceIndex } + 1) { 10 }) = backMatterStart(sections, sizes)

    private fun file(index: Int) = StoryPlace(index, 0.0)

    @Test
    fun `the story ends where the trailing back matter begins`() {
        assertEquals(file(3), end("Cover", "Chapter 1", "Epilogue", "Afterword", "Index"))
        assertEquals(file(2), end("Part One", "49. The Beginning After the End", "Thank you for reading Apotheosis", "Also by TurtleMe", "Acknowledgments", "About the Author"))
        assertEquals(file(2), end("PART TWO", "EPILOGUE", "ABOUT THE AUTHOR", "International Acclaim for Paulo Coelho’s The Alchemist", "ALSO BY PAULO COELHO", "CREDITS", "Copyright", "About the publisher"))
        assertEquals(file(2), end("CHAPTER XI. Who Stole the Tarts?", "CHAPTER XII. Alice’s Evidence", "THE FULL PROJECT GUTENBERG™ LICENSE"))
        assertEquals(file(1), end("Extra Chapter: The Mother", "About the Author: Rifujin na Magonote", "Newsletter"))
        assertEquals(file(1), end("BOOK THIRTEENTH.", "FOOTNOTES:", "Transcriber's Notes:"))
        assertEquals(file(1), end("終章", "訳者あとがき", "奥付"))
    }

    @Test
    fun `an epilogue is part of the story, whatever comes before it or the book calls it`() {
        assertEquals(file(4), end("Chapter 1", "Notes", "Acknowledgements", "Epilogue", "Index"))
        val sections = listOf(StorySection(0, title = "Chapter 1"), StorySection(1, title = "The Sign", types = setOf("backmatter", "epilogue")), StorySection(2, title = "Afterword"))
        assertEquals(file(2), place(sections))
        assertNull(end("Chapter 1", "Acknowledgements", "Epilogue"))
    }

    @Test
    fun `nothing is said when it isn't clear`() {
        assertNull(end("Chapter 1", "Chapter 2"))
        // An unknown title after the notes: the last known back matter isn't the end of the book.
        assertNull(end("Chapter 1", "Notes", "The Lighthouse"))
        assertNull(end("Chapter 1", null))
        assertNull(end("Notes"))
        assertNull(backMatterStart(emptyList(), emptyList()))
    }

    @Test
    fun `chapters that only sound like back matter are story`() {
        listOf("Notes from Underground", "The Index", "Chapter 9: Notes", "Conclusion", "Postscript", "The End", "References to God", "Acknowledged", "Extra Chapter", "Note to Self")
            .forEach { assertNull(it, end("Chapter 1", it)) }
    }

    @Test
    fun `the book's own types come before titles`() {
        val sections = listOf(
            StorySection(0, title = "Chapter 1", types = setOf("bodymatter", "chapter")),
            StorySection(1, title = "A Few Words", types = setOf("backmatter", "appendix")),
            StorySection(2, title = "Yen Newsletter"),
        )
        assertEquals(file(1), place(sections))
        // A type that says nothing either way leaves it to the title.
        assertEquals(file(1), place(listOf(StorySection(0, title = "One"), StorySection(1, title = "Acknowledgments", types = setOf("bodymatter", "chapter")))))
    }

    @Test
    fun `a preview's own chapters go with it`() {
        assertEquals(file(3), end("Chapter 1", "Chapter 2", "Epilogue", "Preview: The Next Harbour", "Chapter 1", "Chapter 2"))
        assertEquals(file(3), end("Chapter 1", "Chapter 2", "Chapter 3", "An Excerpt from Golden Son", "Prologue"))
        val nested = listOf(StorySection(0, title = "Chapter 9"), StorySection(1, title = "Sneak Peek"), StorySection(2, title = "The Harbour", insideBackMatter = true))
        assertEquals(file(1), place(nested))
        // A chapter that happens to be called an excerpt, with the story going on after it.
        assertNull(end("Chapter 1", "Chapter 2", "Excerpt from the Diary", "Chapter 4"))
        // At the front of a book it isn't about another one.
        assertNull(end("Excerpt", "Chapter 1", "Chapter 2"))
    }

    @Test
    fun `back matter can begin inside a file, and files only links reach don't count`() {
        val sections = listOf(StorySection(0, title = "Chapter 1"), StorySection(1, title = "Chapter 2"), StorySection(1, start = 0.8, title = "Acknowledgements"), StorySection(2, title = "Pop-up", linear = false))
        assertEquals(StoryPlace(1, 0.8), place(sections))
    }
}
