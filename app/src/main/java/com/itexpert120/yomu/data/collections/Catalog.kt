package com.itexpert120.yomu.data.collections

import com.itexpert120.yomu.core.model.Book
import com.itexpert120.yomu.core.model.BookCollection
import com.itexpert120.yomu.core.model.BookId
import com.itexpert120.yomu.core.model.ManualStatus
import com.itexpert120.yomu.core.model.ShelfStatus
import com.itexpert120.yomu.core.model.shelfStatus
import java.text.Collator

/**
 * One book in the library with the ids of the collections it is in, and the key of its series
 * ([LibraryTabKeys.series]) when the library has another book of it ([Catalog] fills that in).
 */
data class CatalogEntry(val book: Book, val collectionIds: Set<String>, val seriesKey: String? = null) {
    /** Whether this book is listed under [key]: the books in no collection or series, a shelf status, or a collection or series it is in. */
    fun belongsTo(key: String): Boolean {
        if (key == LibraryTabKeys.DEFAULT) return collectionIds.isEmpty() && seriesKey == null
        if (LibraryTabKeys.isSeries(key)) return seriesKey == key
        LibraryTabKeys.status(key)?.let { return book.shelfStatus == it }
        return LibraryTabKeys.collectionId(key)?.let { it in collectionIds } ?: false
    }
}

/**
 * The library as one in-memory value: every book with its collections, plus the collections in
 * order. Library, Book Details and Organize all read from it, so tabs, counts and the Organize
 * projection are computed one way.
 */
class Catalog(entries: List<CatalogEntry>, val collections: List<BookCollection>) {
    // A synced membership can arrive before its collection does. Until then that
    // membership is left out.
    val entries: List<CatalogEntry> = collections.mapTo(HashSet()) { it.id }.let { known ->
        // One book isn't a series yet: it stays with the others.
        val series = entries.mapNotNull { it.book.series?.let { s -> LibraryTabKeys.series(s.name) } }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        entries.map { entry ->
            val seriesKey = entry.book.series?.let { LibraryTabKeys.series(it.name) }?.takeIf { it in series }
            if (seriesKey == entry.seriesKey && known.containsAll(entry.collectionIds)) {
                entry
            } else {
                entry.copy(collectionIds = entry.collectionIds intersect known, seriesKey = seriesKey)
            }
        }
    }

    private val byId: Map<String, CatalogEntry> by lazy { this.entries.associateBy { it.book.id.value } }

    fun entry(id: BookId): CatalogEntry? = byId[id.value]

    /**
     * How the books [ids] look in the Organize sheet: one status choice ([StatusChoice.Mixed] when
     * they disagree) and, per collection, whether all, some or none of them are in it. Unknown
     * ids are ignored.
     */
    fun organize(ids: Collection<BookId>): Organize {
        val selected = ids.mapNotNull { entry(it) }
        return Organize(
            status = StatusChoice.of(selected.map { it.book.manualStatus }),
            collections = collections.map { collection ->
                val inIt = selected.count { collection.id in it.collectionIds }
                val membership = when {
                    inIt == 0 -> Membership.None
                    inIt == selected.size -> Membership.All
                    else -> Membership.Some
                }
                OrganizeCollection(collection.id, collection.name, membership, members = inIt, of = selected.size)
            },
        )
    }

    /**
     * The library tabs for a device's [order] and [hidden] tabs, with [selected] falling back to Default
     * when its tab no longer shows (a collection deleted here or on a synced device, or a hidden tab).
     */
    fun tabs(order: List<String>, hidden: Set<String>, selected: String): LibraryTabs {
        val all = allTabs(order)
        val visible = all.filter { tab ->
            val hiddenByUser = isHideableTab(tab.key) && tab.key in hidden
            // On hold / Dropped show only while they hold a book or are open, so emptying one
            // doesn't yank it away mid-use.
            !hiddenByUser && (!isOptionalTab(tab.key) || tab.count > 0 || tab.key == selected)
        }
        val selectedKey = selected.takeIf { key -> visible.any { it.key == key } } ?: LibraryTabKeys.DEFAULT
        return LibraryTabs(all = all, visible = visible, selected = selectedKey)
    }

    /**
     * Every tab, shown or not: Default first, then the status tabs, then the collections, then the
     * series by name, each group in the user's [order]; tabs the order doesn't mention (a new collection) keep their default place.
     */
    private fun allTabs(order: List<String>): List<LibraryTab> {
        fun count(key: String) = entries.count { it.belongsTo(key) }
        val defaults = StatusTabs.map { (key, status) -> LibraryTab(key, status?.label ?: "Default", count(key), status = status) } +
            collections.map { c ->
                val key = LibraryTabKeys.collection(c.id)
                LibraryTab(key, c.name, count(key), isCollection = true)
            } +
            entries.filter { it.seriesKey != null }.groupBy { it.seriesKey }.values
                .map { books -> LibraryTab(books.first().seriesKey!!, books.first().book.series!!.name.trim(), books.size) }
                .sortedWith(compareBy(Collator.getInstance()) { it.label })
        val rank = order.withIndex().associate { (index, key) -> key to index }
        return defaults.withIndex()
            .sortedWith(
                compareBy(
                    { tabGroup(it.value.key) },
                    { rank[it.value.key] ?: (order.size + it.index) },
                    { it.index },
                ),
            )
            .map { it.value }
    }

    companion object {
        val Empty = Catalog(emptyList(), emptyList())
    }
}

/** A library tab: Default, a shelf status ([status]), one of the user's collections or a series. */
data class LibraryTab(
    val key: String,
    val label: String,
    val count: Int,
    val isCollection: Boolean = false,
    val status: ShelfStatus? = null,
) {
    val collectionId: String? get() = LibraryTabKeys.collectionId(key)
    val isSeries: Boolean get() = LibraryTabKeys.isSeries(key)
    val hideable: Boolean get() = isHideableTab(key)
    val showsOnlyWhenFilled: Boolean get() = isOptionalTab(key)
}

/** Every tab in order ([all], for the tab editor) and the ones the strip shows. */
data class LibraryTabs(val all: List<LibraryTab>, val visible: List<LibraryTab>, val selected: String)

/** Stable tab keys; they are stored device-locally (last tab, order, hidden tabs). */
object LibraryTabKeys {
    // Stored as "all", its value when the tab listed every book, so a remembered tab carries over.
    const val DEFAULT = "all"
    const val READING = "reading"
    const val TO_READ = "toRead"
    const val FINISHED = "finished"
    const val ON_HOLD = "onHold"
    const val DROPPED = "dropped"
    private const val COLLECTION_PREFIX = "c:"
    private const val SERIES_PREFIX = "s:"

    fun collection(id: String) = COLLECTION_PREFIX + id

    /** One key however the books write the name: "The Expanse", "the expanse ". */
    fun series(name: String) = SERIES_PREFIX + name.trim().lowercase()

    fun isSeries(key: String) = key.startsWith(SERIES_PREFIX)

    /** The collection id a tab key refers to, or null for Default and status tabs. */
    fun collectionId(key: String): String? = if (key.startsWith(COLLECTION_PREFIX)) key.substring(COLLECTION_PREFIX.length) else null

    /** The shelf status a tab key shows, or null for Default and collection tabs. */
    fun status(key: String): ShelfStatus? = StatusTabs.firstOrNull { it.first == key }?.second
}

/** The built-in tabs (Default, then each shelf status), in their default order. */
private val StatusTabs: List<Pair<String, ShelfStatus?>> = listOf(
    LibraryTabKeys.DEFAULT to null,
    LibraryTabKeys.READING to ShelfStatus.Reading,
    LibraryTabKeys.TO_READ to ShelfStatus.ToRead,
    LibraryTabKeys.FINISHED to ShelfStatus.Finished,
    LibraryTabKeys.ON_HOLD to ShelfStatus.OnHold,
    LibraryTabKeys.DROPPED to ShelfStatus.Dropped,
)

/** What the user may hide: their own collections. */
fun isHideableTab(key: String) = LibraryTabKeys.collectionId(key) != null

/** Default, then the status tabs, then the collections, then the series: the order only moves tabs within their group. */
private fun tabGroup(key: String): Int = when {
    key == LibraryTabKeys.DEFAULT -> 0
    LibraryTabKeys.isSeries(key) -> 3
    LibraryTabKeys.collectionId(key) == null -> 1
    else -> 2
}

/** On hold / Dropped only show while they hold a book. */
private fun isOptionalTab(key: String) = key == LibraryTabKeys.ON_HOLD || key == LibraryTabKeys.DROPPED

/** The Organize sheet's view of some books. */
data class Organize(val status: StatusChoice, val collections: List<OrganizeCollection>)

/** Whether all, some, or none of the organized books are in a collection. */
enum class Membership { None, Some, All }

/** One collection in the Organize sheet; [members] of the [of] organized books are in it. */
data class OrganizeCollection(
    val id: String,
    val name: String,
    val membership: Membership,
    val members: Int = 0,
    val of: Int = 0,
)

/** The status choice for the books being organized; [Mixed] when they disagree (none is checked). */
enum class StatusChoice(val label: String, val status: ManualStatus?) {
    Auto("Auto", null),
    ToRead(ShelfStatus.ToRead.label, ManualStatus.ToRead),
    Reading(ShelfStatus.Reading.label, ManualStatus.Reading),
    Finished(ShelfStatus.Finished.label, ManualStatus.Finished),
    OnHold(ShelfStatus.OnHold.label, ManualStatus.OnHold),
    Dropped(ShelfStatus.Dropped.label, ManualStatus.Dropped),
    Mixed("Mixed", null),
    ;

    companion object {
        val Options = listOf(Auto, ToRead, Reading, Finished, OnHold, Dropped)

        fun of(statuses: Collection<ManualStatus?>): StatusChoice {
            val distinct = statuses.toSet()
            if (distinct.size > 1) return Mixed
            val status = distinct.singleOrNull() ?: return Auto
            return entries.first { it.status == status }
        }
    }
}
