package com.itexpert120.yomu.feature.library

import com.itexpert120.yomu.core.model.Book
import com.itexpert120.yomu.core.model.BookId
import com.itexpert120.yomu.core.model.BookSeries
import com.itexpert120.yomu.core.model.SortMode
import com.itexpert120.yomu.data.collections.CatalogEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryQueryTest {
    private fun entry(id: String, addedAt: Long = 0, openedAt: Long = 0, vararg collections: String) = CatalogEntry(
        Book(id = BookId(id), title = id, author = "A", addedAt = addedAt, lastOpenedAt = openedAt),
        collections.toSet(),
    )

    private fun List<CatalogEntry>.ids() = map { it.book.id.value }

    @Test
    fun recentPutsAFreshImportAboveBooksOpenedBeforeIt() {
        val old = entry("old", addedAt = 1, openedAt = 5)
        val new = entry("new", addedAt = 8)
        val reopened = entry("reopened", addedAt = 2, openedAt = 9)
        assertEquals(listOf("reopened", "new", "old"), listOf(old, new, reopened).sortedBy(SortMode.Recent).ids())
    }

    @Test
    fun seriesSortGoesByNameThenNumberWithTheRestLastByTitle() {
        fun book(id: String, series: String? = null, number: Double? = null) = CatalogEntry(Book(id = BookId(id), title = id, author = "A", series = series?.let { BookSeries(it, number) }), emptySet())
        val books = listOf(
            book("zebra"),
            book("ten", "Harbour", 10.0),
            book("two", "harbour", 2.0),
            book("side story", "Harbour"),
            book("apple"),
            book("one and a half", "Harbour", 1.5),
            book("dune", "Arrakis", 1.0),
        )
        assertEquals(listOf("dune", "one and a half", "two", "ten", "side story", "apple", "zebra"), books.sortedBy(SortMode.Series).ids())
    }

    @Test
    fun searchMatchesTitlesAnywhereInTheLibrary() {
        val books = listOf(entry("moby", 0, 0), entry("mobile", 0, 0, "c1"), entry("emma", 0, 0))
        assertEquals(listOf("moby", "mobile"), books.matching("MOB").ids())
        assertEquals(3, books.matching("").size)
    }

    @Test
    fun timeLeftNeedsEnoughReadingToGoBy() {
        assertEquals("7 h left", timeLeftLabel(progress = 0.34f, seconds = 13_000))
        assertEquals("30 min left", timeLeftLabel(progress = 0.5f, seconds = 1_800))
        assertNull(timeLeftLabel(progress = 0.5f, seconds = 600))
        assertNull(timeLeftLabel(progress = 0.01f, seconds = 3_600))
        assertNull(timeLeftLabel(progress = 1f, seconds = 36_000))
    }

    @Test
    fun organizingABookOffTheScreenDeselectsIt() {
        // "a" moved off the open collection; "b" stayed; "c" was picked in another.
        assertEquals(
            setOf("b", "c"),
            selectionAfterOrganize(selected = setOf("a", "b", "c"), shownBefore = setOf("a", "b"), shownNow = setOf("b")),
        )
    }
}
