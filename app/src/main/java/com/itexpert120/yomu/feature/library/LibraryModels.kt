package com.itexpert120.yomu.feature.library

import androidx.compose.ui.graphics.Color
import com.itexpert120.yomu.core.model.Book
import com.itexpert120.yomu.core.model.LibraryViewMode
import com.itexpert120.yomu.core.model.ShelfStatus
import com.itexpert120.yomu.core.model.SortMode
import com.itexpert120.yomu.core.model.shelfStatus
import com.itexpert120.yomu.data.collections.CatalogEntry
import com.itexpert120.yomu.data.collections.LibraryTab
import com.itexpert120.yomu.data.collections.LibraryTabKeys
import com.itexpert120.yomu.data.collections.Organize
import com.itexpert120.yomu.data.collections.StatusChoice
import java.text.CollationKey
import java.text.Collator

/**
 * Presentation projection of a core [Book] for the library feature. Holds Compose colors and
 * pre-derived display strings so composables stay free of mapping logic.
 */
data class LibraryBook(
    val id: String,
    val title: String,
    val shortTitle: String,
    val author: String,
    val authorLastName: String,
    val progress: Float,
    val coverImagePath: String?,
    val coverColors: List<Color>,
    val lastOpenedAt: Long,
    // The one shelf the book sits on (manual On hold / Dropped win over progress).
    val shelf: ShelfStatus = ShelfStatus.of(progress, null),
    // The cover's own colour, for the card a book in progress sits on.
    val tone: Color = coverColors.firstOrNull() ?: Color(0xFF5A625E),
    // Its length ([BookPages]), once it has been measured.
    val pageCount: Int? = null,
)

fun Book.toLibraryBook(tone: Int? = null, pageCount: Int? = null): LibraryBook = LibraryBook(
    id = id.value,
    title = title,
    shortTitle = titleWithoutSubtitle(title),
    author = author,
    authorLastName = author.lastNameKey(),
    progress = progress,
    coverImagePath = coverImagePath,
    coverColors = coverPalette.map { Color(it) },
    lastOpenedAt = lastOpenedAt,
    shelf = shelfStatus,
    pageCount = pageCount,
).let { if (tone == null) it else it.copy(tone = Color(tone)) }

private fun String.lastNameKey(): String = authorSurname(this).uppercase()

/**
 * The first author's surname, for the generated cover and the Author sort: "Ichiei Ishibumi and
 * Miyama-Zero" → "Ishibumi", "Natsume, Sōseki" (surname first) → "Natsume", "Charles Curry, Erle
 * Clippinger" → "Curry", "W3C® (MIT, ERCIM, Keio)" → "W3C®". Blank for an unknown author.
 */
internal fun authorSurname(author: String): String {
    val name = author.replace(Regex("""\s*[(\[][^)\]]*[)\]]"""), "").trim()
    if (name.isEmpty() || name.equals(UNKNOWN_AUTHOR, ignoreCase = true)) return ""
    val first = name.split(Regex("""\s+(?:and|&)\s+|;|\s+et\s+|、""")).first().trim()
    val beforeComma = first.substringBefore(',').trim()
    // "Natsume, Sōseki": one word before the comma is a surname written first.
    if (',' in first && ' ' !in beforeComma) return beforeComma
    return beforeComma.substringAfterLast(' ').trim(',', '.', ' ')
}

/** What an import stores when the book names no author (`ImportBooksUseCase`). */
internal const val UNKNOWN_AUTHOR = "Unknown author"

/** The books of one collection or series, sorted. */
data class LibraryPage(val key: String, val books: List<LibraryBook>)

/** Which page of the library is open: the library itself, or one collection. */
data class LibraryPlace(
    // The open collection's key ([LibraryTabKeys]), or null.
    val shelf: String? = null,
)

data class LibraryUiState(
    val isLoading: Boolean = true,
    // True size of the library (for the empty state).
    val totalCount: Int = 0,
    // Home: the book being read, the others in progress, and what hasn't been opened yet.
    val current: LibraryBook? = null,
    // "7 h left" by book id, for books with enough reading behind them to tell.
    val timeLeft: Map<String, String> = emptyMap(),
    val reading: List<LibraryBook> = emptyList(),
    val toRead: List<LibraryBook> = emptyList(),
    // Where each book in progress is, by book id ("Chapter VII"), when its contents are already indexed.
    val chapters: Map<String, String> = emptyMap(),
    val place: LibraryPlace = LibraryPlace(),
    // What shows (the books in no collection first), and the books in each.
    val tabs: List<LibraryTab> = emptyList(),
    val pages: List<LibraryPage> = emptyList(),
    val sortMode: SortMode = SortMode.Recent,
    val viewMode: LibraryViewMode = LibraryViewMode.ComfortableGrid,
    val searchActive: Boolean = false,
    val searchQuery: String = "",
    val results: List<LibraryBook> = emptyList(),
    // Newest first; shown while the search field is empty.
    val recentSearches: List<String> = emptyList(),
    val isImporting: Boolean = false,
    // Files in the running import (0 when unknown).
    val importingCount: Int = 0,
    val importNotice: String? = null,
    val canRetryImport: Boolean = false,
    val selectionMode: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    // Titles of every selected book, on screen or not (the remove dialog names them).
    val selectedTitles: List<String> = emptyList(),
    // Every collection in order, shown or not, plus the hidden ones: the Edit collections sheet.
    val allTabs: List<LibraryTab> = emptyList(),
    val hiddenTabs: Set<String> = emptySet(),
    // The Organize sheet: how many books it is open for (0 = closed) and how they are filed.
    val organizing: Int = 0,
    val organize: Organize = Organize(StatusChoice.Auto, emptyList()),
) {
    /** Few enough books that a page of them looks bare: an import tile keeps them company. */
    val small: Boolean get() = !isLoading && totalCount in 1..5

    /** The books of the page on screen. */
    val books: List<LibraryBook>
        get() = place.shelf?.let(::page) ?: (page(LibraryTabKeys.DEFAULT) + shelves.flatMap { page(it.key) }).distinctBy { it.id }

    /** The rows under the library's own books: the reader's collections in their order, then the series. */
    val shelves: List<LibraryTab> get() = tabs.filter { it.isCollection || it.isSeries }

    fun page(key: String): List<LibraryBook> = pages.firstOrNull { it.key == key }?.books.orEmpty()

    fun tab(key: String): LibraryTab? = tabs.firstOrNull { it.key == key }

    /** Whether every book on screen is selected (Select all then offers Deselect all). */
    val allSelected: Boolean get() = books.isNotEmpty() && books.all { it.id in selectedIds }
}

/**
 * "7 h left" in a book that is [progress] (0..1) in after [seconds] of reading, at the pace so far.
 * Null until there is enough of both to go by.
 */
internal fun timeLeftLabel(progress: Float, seconds: Long): String? {
    if (progress < 0.02f || progress >= 0.995f || seconds < 15 * 60) return null
    val minutes = (seconds * (1 - progress) / progress / 60).toLong()
    return when {
        minutes < 1 -> null
        minutes < 60 -> "$minutes min left"
        else -> "${(minutes + 30) / 60} h left"
    }
}

// region Pure query logic

fun List<CatalogEntry>.matching(query: String): List<CatalogEntry> {
    if (query.isBlank()) return this
    return filter {
        it.book.title.contains(query, ignoreCase = true) || it.book.author.contains(query, ignoreCase = true)
    }
}

/**
 * The selection once the Organize sheet closes: books that organizing took off the screen (into a
 * another collection, out of a status one) are dropped, so nothing unseen stays selected.
 */
internal fun selectionAfterOrganize(selected: Set<String>, shownBefore: Set<String>, shownNow: Set<String>): Set<String> = selected - (shownBefore - shownNow)

fun List<CatalogEntry>.sortedBy(mode: SortMode): List<CatalogEntry> = when (mode) {
    // Opened or added, so a fresh import is at the top rather than under every book ever opened.
    SortMode.Recent -> sortedByDescending { maxOf(it.book.lastOpenedAt, it.book.addedAt) }

    SortMode.Title -> sortedByCollated { it.book.title }

    SortMode.Author -> sortedByCollated { it.book.author.lastNameKey() }

    SortMode.Series -> sortedBySeries()

    SortMode.Unread -> sortedBy { it.book.progress }
}

/** By series, then number, a book without one after its numbered ones; books in no series last, by title. */
private fun List<CatalogEntry>.sortedBySeries(): List<CatalogEntry> {
    val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
    class Row(val entry: CatalogEntry) {
        val series = entry.book.series?.let { collator.getCollationKey(it.name) }
        val number = entry.book.series?.number
        val title = collator.getCollationKey(entry.book.title)
    }
    return map(::Row)
        .sortedWith(compareBy<Row, CollationKey?>(nullsLast()) { it.series }.thenBy(nullsLast()) { it.number }.thenBy { it.title })
        .map { it.entry }
}

/**
 * Locale-aware, case-insensitive text sort. Each book's collation key is built once, so the
 * comparator never re-derives strings.
 */
private inline fun List<CatalogEntry>.sortedByCollated(text: (CatalogEntry) -> String): List<CatalogEntry> {
    val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
    return map { collator.getCollationKey(text(it)) to it }
        .sortedBy { it.first }
        .map { it.second }
}

// endregion

/** A title as it goes under a cover: "Moby Dick; Or, The Whale" → "Moby Dick". */
internal fun titleWithoutSubtitle(title: String): String {
    val cut = title.indices.firstOrNull { it >= 3 && (title[it] == ';' || (title[it] == ':' && title.getOrNull(it + 1) == ' ')) }
    return if (cut == null) title else title.substring(0, cut).trim()
}
