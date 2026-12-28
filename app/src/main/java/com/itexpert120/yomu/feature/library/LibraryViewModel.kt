package com.itexpert120.yomu.feature.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.itexpert120.yomu.core.model.Book
import com.itexpert120.yomu.core.model.BookId
import com.itexpert120.yomu.core.model.LibraryPreferences
import com.itexpert120.yomu.core.model.LibraryViewMode
import com.itexpert120.yomu.core.model.ManualStatus
import com.itexpert120.yomu.core.model.ShelfStatus
import com.itexpert120.yomu.core.model.SortMode
import com.itexpert120.yomu.core.model.shelfStatus
import com.itexpert120.yomu.core.reader.ReaderTocItem
import com.itexpert120.yomu.data.books.BookRepository
import com.itexpert120.yomu.data.books.CoverTones
import com.itexpert120.yomu.data.books.PublicationIndex
import com.itexpert120.yomu.data.collections.Catalog
import com.itexpert120.yomu.data.collections.LibraryCatalog
import com.itexpert120.yomu.data.collections.LibraryTabKeys
import com.itexpert120.yomu.data.collections.isHideableTab
import com.itexpert120.yomu.data.reader.ReaderPreloader
import com.itexpert120.yomu.data.settings.LibraryPrefsRepository
import com.itexpert120.yomu.data.stats.StatsRepository
import com.itexpert120.yomu.domain.imports.ImportBooksUseCase
import com.itexpert120.yomu.domain.imports.ImportSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.IdentityHashMap
import javax.inject.Inject

/**
 * The books being read (started and not finished, or set to Reading by hand), most recently opened
 * first. A book only opened at its first page isn't in progress yet. The first is Home's book.
 */
internal fun List<Book>.inProgress(): List<Book> = filter { book ->
    book.shelfStatus == ShelfStatus.Reading &&
        (book.manualStatus == ManualStatus.Reading || book.progress < 0.995f)
}.sortedByDescending { it.lastOpenedAt }

/** Where a book in progress is, to name its chapter. */
private data class ReadingPlace(val id: BookId, val chapterId: String?, val href: String?) {
    /** The contents entry the book is in (by chapter id, else by the resource it is reading). */
    fun chapterIn(toc: List<ReaderTocItem>): String? {
        val byId = chapterId?.let { id -> toc.firstOrNull { it.id == id } }
        val resource = href?.substringBefore('#')
        val item = byId ?: resource?.let { r -> toc.firstOrNull { it.resourceHref.substringBefore('#') == r } }
        return item?.title?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/** Transient search state — intentionally not persisted across launches. */
private data class SearchState(
    val active: Boolean = false,
    val query: String = "",
)

/** Transient import progress/result, surfaced as an inline notice. */
private data class ImportState(
    val isImporting: Boolean = false,
    // How many files the running import was given, for its progress notice.
    val count: Int = 0,
    val notice: String? = null,
    val retryUris: List<Uri> = emptyList(),
)

/** Transient multi-select state. */
private data class SelectionState(val active: Boolean = false, val ids: Set<String> = emptySet())

/** Transient screen inputs. */
private data class LibraryInputs(
    val search: SearchState,
    val import: ImportState,
    val selection: SelectionState,
    val place: LibraryPlace,
    // The books the Organize sheet is open for, or null while it is closed.
    val organizing: Set<String>?,
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: BookRepository,
    private val catalog: LibraryCatalog,
    private val libraryPrefs: LibraryPrefsRepository,
    private val importBooks: ImportBooksUseCase,
    private val readerPreloader: ReaderPreloader,
    private val recentSearches: RecentLibrarySearches,
    private val publicationIndex: PublicationIndex,
    private val coverTones: CoverTones,
    stats: StatsRepository,
) : ViewModel() {

    private val search = MutableStateFlow(SearchState())
    private val importState = MutableStateFlow(ImportState())
    private val selection = MutableStateFlow(SelectionState())
    private var importNoticeDismissJob: Job? = null

    private val place = MutableStateFlow(LibraryPlace())
    private val organizing = MutableStateFlow<Set<String>?>(null)

    private val inputs = combine(search, importState, selection, place, organizing, ::LibraryInputs)

    // Projections of the current Book instances, reused while the library data is unchanged so a
    // keystroke or selection change hands the grid the same LibraryBook instances (cheap skipping).
    // Only touched from the serial state pipeline below.
    private var projections = IdentityHashMap<Book, LibraryBook>()

    // The chapter each book in progress is in ("Chapter 7" on Home), from
    // its already-indexed contents (never parses an EPUB).
    @OptIn(ExperimentalCoroutinesApi::class)
    private val chapters = catalog.observe()
        .map { catalog ->
            catalog.entries.map { it.book }
                .filter { it.shelfStatus == ShelfStatus.Reading && (it.currentChapterId != null || it.currentHref != null) }
                .map { ReadingPlace(it.id, it.currentChapterId, it.currentHref) }
        }
        .distinctUntilChanged()
        .mapLatest { positions ->
            positions.mapNotNull { position ->
                val toc = publicationIndex.publicationCache(position.id)?.toc ?: return@mapNotNull null
                position.chapterIn(toc)?.let { position.id.value to it }
            }.toMap()
        }
        .onStart { emit(emptyMap()) }

    /** Seconds read per book, for the time left in the one on Home. */
    private val readingSeconds = stats.bookReadingTimes
        .map { times -> times.mapNotNull { t -> t.bookId?.let { it to t.seconds } }.toMap() }
        .onStart { emit(emptyMap()) }
        .distinctUntilChanged()

    // How long each started book is, in pages; from what is already indexed, like [chapters].
    @OptIn(ExperimentalCoroutinesApi::class)
    private val pageCounts = catalog.observe()
        .map { catalog -> catalog.entries.map { it.book }.filter { it.progress > 0f && it.progress < 0.995f }.map { it.id } }
        .distinctUntilChanged()
        .mapLatest { ids -> ids.mapNotNull { id -> publicationIndex.pageCount(id)?.let { id.value to it } }.toMap() }
        .onStart { emit(emptyMap()) }
        .distinctUntilChanged()

    private val reading = combine(chapters, readingSeconds, pageCounts, ::Triple)

    val state: StateFlow<LibraryUiState> =
        combine(catalog.observe(), libraryPrefs.preferences, inputs, recentSearches.searches, reading) { d, prefs, i, recent, (chapters, seconds, pages) ->
            val built = buildState(d, prefs, i, recent, pages)
            built.copy(
                chapters = chapters,
                timeLeft = (listOfNotNull(built.current) + built.reading).mapNotNull { book ->
                    timeLeftLabel(book.progress, seconds[book.id] ?: 0L)?.let { book.id to it }
                }.toMap(),
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    init {
        // Every cover's colour is read once, ahead of the first time its book is opened.
        viewModelScope.launch(Dispatchers.Default) {
            delay(PRELOAD_DELAY_MS)
            catalog.observe().map { it.entries.mapNotNull { entry -> entry.book.coverImagePath } }.distinctUntilChanged().collect(coverTones::warm)
        }
    }

    private var preloadJob: Job? = null

    /**
     * The library is on screen with [resumeId] as its Resume book: once it has settled, warm the
     * reader engine and open that book so Resume skips parsing.
     */
    fun onLibraryShown(resumeId: String?) {
        preloadJob?.cancel()
        preloadJob = viewModelScope.launch {
            delay(PRELOAD_DELAY_MS)
            readerPreloader.warmUp()
            resumeId?.let { readerPreloader.preload(BookId(it)) }
        }
    }

    /** Opens the collection [key] (or, from Home, the books being read or waiting). */
    fun onOpenShelf(key: String) {
        place.value = LibraryPlace(shelf = key.takeIf { it != LibraryTabKeys.DEFAULT })
        if (selection.value.active) onExitSelection()
    }

    /** Back to the library itself. */
    fun onLibraryBack() {
        place.value = LibraryPlace()
    }

    // region Collections and status

    /** A new collection; while the Organize sheet is open its books go straight in. */
    fun onCreateCollection(name: String) {
        val ids = organizedBookIds()
        launchSafely { catalog.createCollection(name, add = ids) }
    }

    fun onRenameCollection(id: String, name: String) = launchSafely { catalog.renameCollection(id, name) }

    fun onDeleteCollection(id: String) {
        if (place.value.shelf == LibraryTabKeys.collection(id)) onLibraryBack()
        launchSafely { catalog.deleteCollection(id) }
    }

    fun onSetTabHidden(key: String, hidden: Boolean) {
        if (!isHideableTab(key)) return
        launchSafely { libraryPrefs.setTabHidden(key, hidden) }
    }

    /** Remembers the tab order the Shelves sheet's drag settled on. */
    fun onReorderTabs(order: List<String>) {
        launchSafely { libraryPrefs.setTabOrder(order) }
    }

    fun onSetOrganizedInCollection(collectionId: String, member: Boolean) {
        val ids = organizedBookIds()
        launchSafely { catalog.setMembership(collectionId, ids, member) }
    }

    fun onSetOrganizedStatus(status: ManualStatus?) {
        val ids = organizedBookIds()
        launchSafely { catalog.setManualStatus(ids, status) }
    }

    // The selected books on screen when the Organize sheet opened.
    private var shownAtOrganize: Set<String> = emptySet()

    /** Opens the Organize sheet for one book, or for the selection. */
    fun onOrganize(bookId: String? = null) {
        organizing.value = bookId?.let(::setOf) ?: selection.value.ids.takeIf { it.isNotEmpty() }
        shownAtOrganize = visibleBookIds() intersect selection.value.ids
    }

    fun onOrganizeClosed() {
        organizing.value = null
        val shownNow = visibleBookIds()
        selection.update { current ->
            val ids = selectionAfterOrganize(current.ids, shownAtOrganize, shownNow)
            SelectionState(active = current.active && ids.isNotEmpty(), ids = ids)
        }
    }

    private fun organizedBookIds() = organizing.value.orEmpty().map { BookId(it) }

    private fun launchSafely(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showImportNotice(ImportState(notice = "Couldn't update your collections. Please retry."))
            }
        }
    }

    // endregion

    /** Starts selecting, with nothing picked yet. */
    fun onEnterSelection() {
        selection.value = SelectionState(active = true)
    }

    fun onToggleSelect(bookId: String) = selection.update { current ->
        val ids = if (bookId in current.ids) current.ids - bookId else current.ids + bookId
        SelectionState(active = ids.isNotEmpty(), ids = ids)
    }

    fun onExitSelection() {
        selection.value = SelectionState()
    }

    fun onSelectAll() {
        // Adds to what's there: books picked on another tab stay picked.
        selection.update { SelectionState(active = true, ids = it.ids + visibleBookIds()) }
    }

    fun onDeselectAll() {
        selection.value = SelectionState()
    }

    /** Removes one book, or the selection. */
    fun onRemove(bookId: String? = null) {
        val ids = targets(bookId)
        viewModelScope.launch {
            repository.remove(ids)
            if (bookId == null) selection.value = SelectionState()
        }
    }

    /** Marks one book, or the selection, as finished or as not read. */
    fun onMarkFinished(finished: Boolean, bookId: String? = null) {
        val ids = targets(bookId)
        viewModelScope.launch {
            try {
                if (finished) repository.markRead(ids) else repository.markUnread(ids)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showImportNotice(ImportState(notice = "Couldn't update that. Try again."))
            }
        }
    }

    private fun targets(bookId: String?): List<BookId> = (bookId?.let(::listOf) ?: selection.value.ids.toList()).map { BookId(it) }

    private fun visibleBookIds(): Set<String> = buildSet {
        state.value.books.forEach { add(it.id) }
    }

    fun onImport(uris: List<Uri>) {
        if (uris.isEmpty()) return
        performImport(uris)
    }

    fun onRetryImport() {
        importState.value.retryUris.takeIf { it.isNotEmpty() }?.let(::performImport)
    }

    private fun performImport(uris: List<Uri>) {
        viewModelScope.launch {
            importNoticeDismissJob?.cancel()
            importState.value = ImportState(isImporting = true, count = uris.size)
            try {
                val summary = importBooks.import(uris)
                showImportNotice(
                    ImportState(
                        notice = summary.toNotice(),
                        retryUris = if (summary.failed > 0) uris else emptyList(),
                    ),
                )
            } catch (_: Throwable) {
                showImportNotice(
                    ImportState(
                        notice = "Import failed. Check the EPUB and try again.",
                        retryUris = uris,
                    ),
                )
            }
        }
    }

    private fun showImportNotice(notice: ImportState) {
        importState.value = notice
        importNoticeDismissJob?.cancel()
        importNoticeDismissJob = viewModelScope.launch {
            delay(IMPORT_NOTICE_DURATION_MS)
            if (importState.value == notice) importState.value = ImportState()
        }
    }

    fun onOpenSearch() = search.update { it.copy(active = true) }

    fun onCloseSearch() {
        search.value = SearchState()
    }

    fun onSearchQueryChange(query: String) = search.update { it.copy(query = query) }

    /** The query was submitted or led to a book: keep it among the recent searches. */
    fun onRememberSearch(query: String) {
        viewModelScope.launch { recentSearches.remember(query) }
    }

    fun onForgetSearch(query: String) {
        viewModelScope.launch { recentSearches.forget(query) }
    }

    fun onSortModeChange(mode: SortMode) = persist { libraryPrefs.setSortMode(mode) }
    fun onViewModeChange(mode: LibraryViewMode) = persist { libraryPrefs.setViewMode(mode) }

    private fun persist(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun project(books: List<Book>, pageCounts: Map<String, Int>): IdentityHashMap<Book, LibraryBook> {
        val previous = projections
        val next = IdentityHashMap<Book, LibraryBook>(books.size)
        books.forEach { book ->
            val pages = pageCounts[book.id.value]
            next[book] = previous[book]?.takeIf { it.pageCount == pages }
                ?: book.toLibraryBook(tone = if (book.shelfStatus == ShelfStatus.Reading) coverTones.of(book.coverImagePath) else null, pageCount = pages)
        }
        projections = next
        return next
    }

    private fun buildState(
        catalog: Catalog,
        prefs: LibraryPreferences,
        inputs: LibraryInputs,
        recent: List<String>,
        pageCounts: Map<String, Int>,
    ): LibraryUiState {
        val entries = catalog.entries
        val projected = project(entries.map { it.book }, pageCounts)
        val search = inputs.search
        val selection = inputs.selection
        val inProgress = entries.map { it.book }.inProgress().map { projected.getValue(it) }
        val shelf = inputs.place.shelf
        val tabs = catalog.tabs(prefs.tabOrder, prefs.hiddenTabs, shelf ?: LibraryTabKeys.DEFAULT)
        // A collection or series that is gone (deleted here or on a synced device, or hidden) closes.
        val place = if (shelf != null && tabs.selected != shelf) inputs.place.copy(shelf = null) else inputs.place
        val sorted = entries.sortedBy(prefs.sortMode)
        // A series reads in its own order, whatever the library's.
        val bySeries by lazy { entries.sortedBy(SortMode.Series) }
        val pages = tabs.visible.map { tab ->
            LibraryPage(tab.key, (if (tab.isSeries) bySeries else sorted).mapNotNull { entry -> projected.getValue(entry.book).takeIf { entry.belongsTo(tab.key) } })
        }
        val query = search.query.trim()
        return LibraryUiState(
            isLoading = false,
            totalCount = entries.size,
            current = inProgress.firstOrNull(),
            reading = inProgress.drop(1),
            toRead = entries.sortedBy(SortMode.Recent)
                .filter { it.book.shelfStatus == ShelfStatus.ToRead }
                .take(HOME_ROW_BOOKS)
                .map { projected.getValue(it.book) },
            place = place,
            tabs = tabs.visible,
            pages = pages,
            sortMode = prefs.sortMode,
            viewMode = prefs.viewMode,
            searchActive = search.active,
            searchQuery = search.query,
            results = if (search.active && query.isNotEmpty()) sorted.matching(query).map { projected.getValue(it.book) } else emptyList(),
            isImporting = inputs.import.isImporting,
            importingCount = inputs.import.count,
            recentSearches = recent,
            importNotice = inputs.import.notice,
            canRetryImport = inputs.import.retryUris.isNotEmpty(),
            selectionMode = selection.active,
            selectedIds = selection.ids,
            selectedTitles = sorted.filter { it.book.id.value in selection.ids }.map { it.book.title },
            allTabs = tabs.all.filter { it.isCollection },
            hiddenTabs = prefs.hiddenTabs,
            organizing = inputs.organizing?.size ?: 0,
            organize = catalog.organize(inputs.organizing.orEmpty().map { BookId(it) }),
        )
    }
}

private fun ImportSummary.toNotice(): String = buildList {
    if (imported > 0) add("${books(imported)} added")
    if (duplicates > 0) add("$duplicates already in your library")
    if (failed > 0) add("$failed couldn't be opened")
}.joinToString(", ").ifEmpty { "Nothing imported" }

private fun books(count: Int) = if (count == 1) "1 book" else "$count books"

/** How many unopened books Home's "To read" row holds. */
private const val HOME_ROW_BOOKS = 20

private const val IMPORT_NOTICE_DURATION_MS = 3_500L

// Long enough for the first library frames (and the splash hand-off) to finish first.
private const val PRELOAD_DELAY_MS = 800L
