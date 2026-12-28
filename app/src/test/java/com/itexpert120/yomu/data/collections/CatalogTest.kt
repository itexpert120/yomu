package com.itexpert120.yomu.data.collections

import com.itexpert120.yomu.core.model.Book
import com.itexpert120.yomu.core.model.BookCollection
import com.itexpert120.yomu.core.model.BookId
import com.itexpert120.yomu.core.model.BookSeries
import com.itexpert120.yomu.core.model.LibraryPreferences
import com.itexpert120.yomu.core.model.ManualStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogTest {
    private fun entry(id: String, progress: Float = 0f, status: ManualStatus? = null, vararg collections: String) = CatalogEntry(Book(id = BookId(id), title = id, author = "A", progress = progress, manualStatus = status), collections.toSet())

    private val fantasy = BookCollection("c1", "Fantasy", 0)
    private val club = BookCollection("c2", "Club", 1)

    private val unread = entry("unread")
    private val reading = entry("reading", 0.4f, null, "c1")
    private val finished = entry("finished", 1f)
    private val dropped = entry("dropped", 1f, ManualStatus.Dropped, "c1", "c2")

    private fun catalog(vararg entries: CatalogEntry, collections: List<BookCollection> = listOf(fantasy, club)) = Catalog(entries.toList(), collections)

    private fun LibraryTabs.keys() = visible.map { it.key }

    @Test
    fun tabCountsFollowShelfStatusAndCollections() {
        val tabs = catalog(unread, reading, finished, dropped).tabs(emptyList(), emptySet(), LibraryTabKeys.DEFAULT)
        val counts = tabs.all.associate { it.key to it.count }
        // Only the books in no collection, whatever their status.
        assertEquals(2, counts[LibraryTabKeys.DEFAULT])
        assertEquals(1, counts[LibraryTabKeys.READING])
        assertEquals(1, counts[LibraryTabKeys.TO_READ])
        // The dropped book is at 100% but its manual status wins.
        assertEquals(1, counts[LibraryTabKeys.FINISHED])
        assertEquals(1, counts[LibraryTabKeys.DROPPED])
        assertEquals(0, counts[LibraryTabKeys.ON_HOLD])
        assertEquals(2, counts[LibraryTabKeys.collection("c1")])
        assertEquals(1, counts[LibraryTabKeys.collection("c2")])
        assertTrue(dropped.belongsTo(LibraryTabKeys.collection("c2")))
        assertFalse(dropped.belongsTo(LibraryTabKeys.FINISHED))
    }

    @Test
    fun optionalStatusTabsOnlyShowWhenTheyHoldBooksOrAreOpen() {
        val tabs = catalog(unread, reading, collections = listOf(fantasy)).tabs(emptyList(), emptySet(), LibraryTabKeys.DEFAULT)
        assertEquals(listOf("all", "reading", "toRead", "finished", LibraryTabKeys.collection("c1")), tabs.keys())

        // Emptying the open On hold tab keeps it visible instead of yanking it away.
        val open = catalog(unread).tabs(emptyList(), emptySet(), LibraryTabKeys.ON_HOLD)
        assertTrue(open.visible.any { it.key == LibraryTabKeys.ON_HOLD && it.count == 0 })
        assertEquals(LibraryTabKeys.ON_HOLD, open.selected)
    }

    @Test
    fun aSeriesOfTwoOrMoreHasItsOwnRow() {
        fun inSeries(id: String, series: String, vararg collections: String) = entry(id, collections = collections).let { it.copy(book = it.book.copy(series = BookSeries(series))) }
        val catalog = catalog(unread, inSeries("a", "The Expanse", "c1"), inSeries("b", "the expanse "), inSeries("alone", "Dune"), collections = listOf(fantasy))
        val tabs = catalog.tabs(emptyList(), emptySet(), LibraryTabKeys.DEFAULT)
        val series = tabs.visible.last()
        assertEquals("The Expanse", series.label)
        assertEquals(2, series.count)
        assertEquals(listOf(series), tabs.visible.filter { it.isSeries })
        assertEquals(listOf("unread", "alone"), catalog.entries.filter { it.belongsTo(LibraryTabKeys.DEFAULT) }.map { it.book.id.value })
        // Down to one book, the open row closes.
        assertEquals(LibraryTabKeys.DEFAULT, catalog(inSeries("b", "The Expanse")).tabs(emptyList(), emptySet(), series.key).selected)
    }

    @Test
    fun aDeletedCollectionFallsBackToTheLibrary() {
        val tabs = catalog(reading, collections = listOf(club)).tabs(emptyList(), emptySet(), LibraryTabKeys.collection("c1"))
        assertEquals(LibraryTabKeys.DEFAULT, tabs.selected)
        assertFalse(tabs.all.any { it.key == LibraryTabKeys.collection("c1") })
    }

    @Test
    fun userOrderAppliesWithinEachGroupAndNewOnesFollowIt() {
        val order = listOf(LibraryTabKeys.collection("c2"), LibraryTabKeys.FINISHED, LibraryTabKeys.DEFAULT)
        val tabs = catalog(finished).tabs(order, emptySet(), LibraryTabKeys.DEFAULT)
        assertEquals(
            listOf("all", "finished", "reading", "toRead", LibraryTabKeys.collection("c2"), LibraryTabKeys.collection("c1")),
            tabs.keys(),
        )
    }

    @Test
    fun onlyCollectionsCanBeHidden() {
        val hidden = setOf(LibraryTabKeys.FINISHED, LibraryTabKeys.DEFAULT, LibraryTabKeys.collection("c1"))
        val tabs = catalog(finished, collections = listOf(fantasy)).tabs(emptyList(), hidden, LibraryTabKeys.FINISHED)
        assertEquals(listOf("all", "reading", "toRead", "finished"), tabs.keys())
        assertEquals(LibraryTabKeys.FINISHED, tabs.selected)
        assertFalse(tabs.all.first { it.key == LibraryTabKeys.DEFAULT }.hideable)
        assertFalse(tabs.all.first { it.key == LibraryTabKeys.FINISHED }.hideable)
        assertTrue(tabs.all.first { it.isCollection }.hideable)
    }

    @Test
    fun organizeIsTriStateAcrossTheSelection() {
        val organize = catalog(reading, dropped).organize(listOf(BookId("reading"), BookId("dropped")))
        assertEquals(StatusChoice.Mixed, organize.status)
        assertEquals(
            listOf(
                OrganizeCollection("c1", "Fantasy", Membership.All, members = 2, of = 2),
                OrganizeCollection("c2", "Club", Membership.Some, members = 1, of = 2),
            ),
            organize.collections,
        )
    }

    @Test
    fun organizeOneBookIsOnOrOff() {
        val organize = catalog(reading, dropped).organize(listOf(BookId("dropped")))
        assertEquals(StatusChoice.Dropped, organize.status)
        assertEquals(listOf(Membership.All, Membership.All), organize.collections.map { it.membership })
        val none = catalog(unread).organize(listOf(BookId("unread")))
        assertEquals(StatusChoice.Auto, none.status)
        assertEquals(listOf(Membership.None, Membership.None), none.collections.map { it.membership })
    }

    @Test
    fun entryLooksUpABookAndItsCollections() {
        val catalog = catalog(reading)
        assertEquals(setOf("c1"), catalog.entry(BookId("reading"))?.collectionIds)
        assertNull(catalog.entry(BookId("gone")))
        assertEquals(StatusChoice.Auto, catalog.organize(listOf(BookId("gone"))).status)
    }

    @Test
    fun statusChoiceIsMixedOnlyWhenBooksDisagree() {
        assertEquals(StatusChoice.Auto, StatusChoice.of(listOf(null, null)))
        assertEquals(StatusChoice.OnHold, StatusChoice.of(listOf(ManualStatus.OnHold, ManualStatus.OnHold)))
        assertEquals(StatusChoice.Mixed, StatusChoice.of(listOf(ManualStatus.OnHold, null)))
        assertEquals(StatusChoice.Finished, StatusChoice.of(listOf(ManualStatus.Finished)))
        assertEquals(StatusChoice.Mixed, StatusChoice.of(listOf(ManualStatus.ToRead, ManualStatus.Reading)))
        assertEquals(StatusChoice.Auto, StatusChoice.of(emptyList()))
    }

    @Test
    fun aMembershipOfAnUnknownCollectionIsLeftOut() {
        val early = entry("early", 0f, null, "notSyncedYet")
        val both = entry("both", 0f, null, "c1", "notSyncedYet")
        val catalog = catalog(early, both)
        assertEquals(emptySet<String>(), catalog.entry(BookId("early"))!!.collectionIds)
        assertEquals(setOf("c1"), catalog.entry(BookId("both"))!!.collectionIds)
    }

    @Test
    fun theLibraryKeepsItsStoredKey() {
        assertEquals(LibraryPreferences().lastTab, LibraryTabKeys.DEFAULT)
        assertEquals("all", LibraryTabKeys.DEFAULT)
    }
}
