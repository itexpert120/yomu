package com.itexpert120.yomu.feature.library

import com.itexpert120.yomu.core.model.Book
import com.itexpert120.yomu.core.model.BookId
import com.itexpert120.yomu.core.model.SortMode
import com.itexpert120.yomu.data.collections.CatalogEntry
import com.itexpert120.yomu.data.collections.LibraryTabKeys
import org.junit.Assert.assertEquals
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
    fun searchCoversEveryBookUnlessATabNarrowsIt() {
        val books = listOf(entry("moby", 0, 0), entry("mobile", 0, 0, "c1"), entry("emma", 0, 0))
        assertEquals(listOf("moby", "mobile"), books.searchResults("mob", null).ids())
        assertEquals(listOf("mobile"), books.searchResults("mob", LibraryTabKeys.collection("c1")).ids())
    }

    @Test
    fun organizingABookOffTheScreenDeselectsIt() {
        // "a" moved into a collection from Default; "b" stayed; "c" was picked on another tab.
        assertEquals(
            setOf("b", "c"),
            selectionAfterOrganize(selected = setOf("a", "b", "c"), shownBefore = setOf("a", "b"), shownNow = setOf("b")),
        )
    }
}
