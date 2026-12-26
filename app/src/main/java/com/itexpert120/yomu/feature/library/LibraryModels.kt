package com.itexpert120.yomu.feature.library

import androidx.compose.ui.graphics.Color
import com.itexpert120.yomu.core.model.Book
import com.itexpert120.yomu.core.model.LibraryPreferences
import com.itexpert120.yomu.core.model.LibraryViewMode
import com.itexpert120.yomu.core.model.ShelfStatus
import com.itexpert120.yomu.core.model.SortMode
import com.itexpert120.yomu.core.model.shelfStatus
import com.itexpert120.yomu.data.collections.CatalogEntry
import com.itexpert120.yomu.data.collections.LibraryTab
import com.itexpert120.yomu.data.collections.LibraryTabKeys
import com.itexpert120.yomu.data.collections.Organize
import com.itexpert120.yomu.data.collections.StatusChoice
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
    val series: String?,
    // The one shelf the book sits on (manual On hold / Dropped win over progress).
    val shelf: ShelfStatus = ShelfStatus.of(progress, null),
)

fun Book.toLibraryBook(): LibraryBook = LibraryBook(
    id = id.value,
    title = title,
    shortTitle = title,
    author = author,
    authorLastName = author.lastNameKey(),
    progress = progress,
    coverImagePath = coverImagePath,
    coverColors = coverPalette.map { Color(it) },
    lastOpenedAt = lastOpenedAt,
    series = series,
    shelf = shelfStatus,
)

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

/** The books shown under one tab, already searched and sorted. */
data class LibraryPage(val key: String, val books: List<LibraryBook>) {
    val bookCount: Int get() = books.size
}

data class LibraryUiState(
    val isLoading: Boolean = true,
    // True size of the library (for the header count + empty state).
    val totalCount: Int = 0,
    val continueReading: LibraryBook? = null,
    // Books in progress for the pile: opened, not finished, most recent first (at most three).
    val pile: List<LibraryBook> = emptyList(),
    // Where each book in progress is, by book id ("Chapter VII"), when its contents are already indexed.
    val chapters: Map<String, String> = emptyMap(),
    // The books on screen: the open tab's, or the search results while search is open.
    val books: List<LibraryBook> = emptyList(),
    val sortMode: SortMode = SortMode.Recent,
    val viewMode: LibraryViewMode = LibraryViewMode.ComfortableGrid,
    val portraitGridColumns: Int = LibraryPreferences.AUTO_COLUMNS,
    val landscapeGridColumns: Int = LibraryPreferences.AUTO_COLUMNS,
    val searchActive: Boolean = false,
    val searchQuery: String = "",
    // The tab narrowing the search, or null while it covers every book.
    val searchShelf: LibraryTab? = null,
    // The collections each search result is in, by book id ("Classics, Bedtime").
    val collectionLabels: Map<String, String> = emptyMap(),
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
    val tabs: List<LibraryTab> = emptyList(),
    val selectedTab: String = LibraryTabKeys.DEFAULT,
    val pages: List<LibraryPage> = emptyList(),
    // Every tab in order, shown or not, plus the hidden ones: the Library tabs sheet.
    val allTabs: List<LibraryTab> = emptyList(),
    val hiddenTabs: Set<String> = emptySet(),
    // The Organize sheet's view of the current selection.
    val organize: Organize = Organize(StatusChoice.Auto, emptyList()),
) {
    /** Whether every book on screen is selected (Select all then offers Deselect all). */
    val allSelected: Boolean get() = books.isNotEmpty() && books.all { it.id in selectedIds }
}

// region Pure query logic

fun List<CatalogEntry>.matching(query: String): List<CatalogEntry> {
    if (query.isBlank()) return this
    return filter {
        it.book.title.contains(query, ignoreCase = true) || it.book.author.contains(query, ignoreCase = true)
    }
}

/** Search results: every book matching [query], narrowed to the tab [shelfKey] when one is given. */
fun List<CatalogEntry>.searchResults(query: String, shelfKey: String?): List<CatalogEntry> = matching(query).filter { shelfKey == null || it.belongsTo(shelfKey) }

/**
 * The selection once the Organize sheet closes: books that organizing took off the screen (into a
 * collection from Default, out of a status tab) are dropped, so nothing unseen stays selected.
 */
internal fun selectionAfterOrganize(selected: Set<String>, shownBefore: Set<String>, shownNow: Set<String>): Set<String> = selected - (shownBefore - shownNow)

fun List<CatalogEntry>.sortedBy(mode: SortMode): List<CatalogEntry> = when (mode) {
    // Opened or added, so a fresh import is at the top rather than under every book ever opened.
    SortMode.Recent -> sortedByDescending { maxOf(it.book.lastOpenedAt, it.book.addedAt) }

    SortMode.Title -> sortedByCollated { it.book.title }

    SortMode.Author -> sortedByCollated { it.book.author.lastNameKey() }

    SortMode.Unread -> sortedBy { it.book.progress }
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
