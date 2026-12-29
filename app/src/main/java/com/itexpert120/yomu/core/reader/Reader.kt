package com.itexpert120.yomu.core.reader

import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import com.itexpert120.yomu.core.model.BookPages
import com.itexpert120.yomu.core.model.ReaderSettings
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable

/** Immutable publication metadata that can be reused when opening a book. */
@Serializable
data class ReaderPublicationCache(
    val toc: List<ReaderTocItem> = emptyList(),
    val resourceWeights: Map<String, Int> = emptyMap(),
) {
    /** Every file is one page, a picture usually; stored as weights of 0, which a file of text never has. */
    val fixedPages: Boolean get() = resourceWeights.isNotEmpty() && resourceWeights.values.all { it == 0 }

    /** The book's length in pages, from the size of its chapter files; null until they are measured. */
    val pageCount: Int? get() = if (fixedPages) resourceWeights.size else BookPages.count(resourceWeights.values.sum().toDouble())

    /** This index for a book whose files are pages. */
    fun asFixedPages() = copy(resourceWeights = resourceWeights.mapValues { 0 })

    /** The page each [toc] entry starts on, as a printed contents page has it; null where it isn't known. */
    fun startPages(): List<Int?> {
        val pages = pageCount ?: return toc.map { null }
        val unit = if (fixedPages) 1 else 0
        val total = resourceWeights.values.sumOf { it + unit }.toDouble()
        val starts = HashMap<String, Pair<Double, Int>>(resourceWeights.size * 2)
        var before = 0.0
        resourceWeights.forEach { (href, weight) ->
            starts.putIfAbsent(plainPath(href), before to weight + unit)
            before += weight + unit
        }
        return toc.map { item ->
            val (start, weight) = starts[plainPath(item.resourceHref)]?.takeIf { item.locatorJson != null } ?: return@map null
            BookPages.at((start + weight * (item.startProgression ?: 0.0)) / total, pages)
        }
    }

    // Hrefs come escaped or not, depending on who wrote them.
    private fun plainPath(href: String): String {
        val path = href.substringBefore('#').substringBefore('?').removePrefix("/")
        return runCatching { java.net.URLDecoder.decode(path.replace("+", "%2B"), "UTF-8") }.getOrDefault(path)
    }
}

/** Request used to open a publication without exposing engine types across the reader boundary. */
data class ReaderOpenRequest(
    val filePath: String,
    val initialLocatorJson: String?,
    val initialSettings: ReaderSettings,
    val publicationCache: ReaderPublicationCache? = null,
    // Selections this returns true for are phrases, for which the selection menu hides "Look up".
    val isLookupPhrase: (String) -> Boolean = { false },
)

/** Result of opening a publication, including cache data generated for a cache miss or repair. */
data class ReaderOpenResult(
    val session: ReaderSession,
    val publicationCache: ReaderPublicationCache,
)

/** Atomic presentation state for the navigator. */
sealed interface ReaderRenderState {
    data object Opening : ReaderRenderState

    data class Ready(val href: String?) : ReaderRenderState
}

/**
 * An action picked from the text-selection menu, with the selected text and its position.
 * [language] is the selection's language as a primary subtag ("en", "fr"): the nearest `lang` /
 * `xml:lang` around it, else the book's; null when neither says.
 */
data class ReaderSelection(
    val action: Action,
    val text: String,
    val locatorJson: String,
    val language: String? = null,
) {
    enum class Action { Copy, Highlight, LookUp, SearchWeb, ReadAloud, Share, SearchInBook, CopyWithCitation, ReadFromHere }
}

/** Yomu-owned reading position (wraps the engine's native locator JSON). */
data class ReaderLocator(
    val locatorJson: String,
    val totalProgression: Double?,
    val chapterTitle: String?,
    // Resource href of the current position; matches [ReaderTocItem.id] so the TOC can track reads.
    val href: String?,
    // Progression within the current resource/chapter (0..1), for chapter-boundary detection.
    val chapterProgression: Double? = null,
    // Whether a previous/next resource (chapter) exists in reading order.
    val hasPreviousChapter: Boolean = false,
    val hasNextChapter: Boolean = false,
    // Chapter-weighted whole-book progress (chapterIndex + chapterProgression) / chapterCount, for a
    // smoothly-advancing "% through book" display. Unlike the engine's totalProgression it never sits
    // near 0 through a whole early chapter of a many-chapter book.
    val bookProgress: Double? = null,
    // Visual pages remaining in paged mode; null in scroll mode.
    val chapterPagesLeft: Int? = null,
    // Stable logical TOC section containing [href]. A section may span several reading-order
    // resources, unlike [href], which always identifies the currently rendered resource.
    val chapterId: String? = null,
    // Other TOC sections that start at the same position as [chapterId] and so share its progress:
    // several fragment links into one resource whose anchor positions are unknown (for example a
    // volume's "Image Gallery / Characters / Artworks / Locations" back matter in a single file).
    val sharedChapterIds: List<String> = emptyList(),
    // A preceding logical section whose end was just crossed through continuous reading.
    val completedChapterId: String? = null,
    // Sections sharing [completedChapterId]'s start; they complete along with it.
    val completedSharedChapterIds: List<String> = emptyList(),
    // True only when the actual final page/end of the publication has been reached.
    val completed: Boolean = false,
    // Whether this is past the end of the story, in the notes, index or preview after it. Null when
    // the book doesn't make clear where its story ends.
    val pastStory: Boolean? = null,
    // The printed page on screen, from the book's page list: "112", or "112–113" across a spread.
    // Null when the book has no page list (or the engine can't place one).
    val pageLabel: String? = null,
    // Two pages side by side; null for one.
    val spread: ReaderSpread? = null,
    // How much text is left in the chapter and in the book, and how much lies before this point,
    // in KB of the book's text files (markup included): the unit reading-time estimates use.
    val chapterSizeLeft: Double? = null,
    val bookSizeLeft: Double? = null,
    val bookSizeRead: Double? = null,
)

/**
 * An open book's two pages: [firstPageProgress] is how far through the book the one read first ends
 * ([ReaderLocator.bookProgress] is the other's end), and [facing] whether the other has any text (a
 * chapter may end on the first). [neighbour] is the other chapter's page, where one ends and the next
 * begins on facing pages.
 */
data class ReaderSpread(val firstPageProgress: Double, val facing: Boolean, val neighbour: ReaderNeighbour? = null)

/** The page of another chapter beside this one's: its chapter's [title], and whether it is read [first]. */
data class ReaderNeighbour(val title: String?, val first: Boolean)

/** An entry of the book's page list (its printed page numbers): the [label] and where it starts. */
data class ReaderPageTarget(val label: String, val locatorJson: String)

/** An image the reader picked from the page (to view, save or share): its bytes and type. */
class ReaderImage(
    val bytes: ByteArray,
    val mimeType: String,
    // The image's alt text or title, when it has one.
    val description: String?,
)

private val NoPages: StateFlow<List<ReaderPageTarget>> = MutableStateFlow(emptyList<ReaderPageTarget>()).asStateFlow()
private val NoLocators: SharedFlow<ReaderLocator> = MutableSharedFlow<ReaderLocator>().asSharedFlow()
private val NoImages: SharedFlow<ReaderImage> = MutableSharedFlow<ReaderImage>().asSharedFlow()
private val NoUnits: SharedFlow<Unit> = MutableSharedFlow<Unit>().asSharedFlow()

/**
 * A flattened TOC entry. [id] identifies a logical section, including its fragment when present;
 * [resourceHref] identifies the containing resource and can be shared by several sections.
 * Read-state uses [id]. [depth] is the nesting level in the source TOC (0 = top level) so the
 * UI can indent without holding the tree. [locatorJson] is the position to open the reader at, or
 * null when the entry has no resolvable target.
 */
@Serializable
data class ReaderTocItem(
    val id: String,
    val title: String,
    val locatorJson: String?,
    val depth: Int,
    // Raw resource href for matching old caches and locators. [id] additionally includes a fragment
    // when needed so two TOC sections in one XHTML resource remain independently addressable.
    val resourceHref: String = id,
    // Where an entry that targets an anchor inside its resource (`ch.xhtml#part3`) starts, as the
    // share of the resource's text before it (0..1), measured when the contents are indexed. Null
    // for entries at a resource's start, and in contents cached before this was measured.
    val startProgression: Double? = null,
)

/**
 * A single in-book search hit. [match] is the matched substring; [before]/[after] are the
 * surrounding text for display context. [locatorJson] is the position to jump to. No engine types
 * leak out.
 */
data class ReaderSearchResult(
    val locatorJson: String,
    val before: String,
    val match: String,
    val after: String,
    val chapterTitle: String?,
)

/** Opens books for reading. No engine types leak out. */
interface ReaderEngine {
    suspend fun open(request: ReaderOpenRequest): ReaderOpenResult?

    /**
     * Opens a book's publication ahead of a likely [open] (the resume book, a book whose details
     * are showing), so that open skips parsing. One book at a time: a newer prepare replaces an
     * older one, and an [open] of the same file takes the prepared book (or waits for it).
     */
    fun prepare(filePath: String, publicationCache: ReaderPublicationCache?) = Unit

    /** Drops a prepared book, e.g. under memory pressure. */
    fun releasePrepared() = Unit

    /** Starts the rendering engine's one-time start-up early, off the critical path. Main thread. */
    fun warmUp() = Unit

    /** Reads the book's table of contents without starting a reading session. */
    suspend fun tableOfContents(filePath: String): List<ReaderTocItem>?

    companion object {
        /**
         * Lets [activity] be re-created (rotation, process death) while a book is open. Call before
         * `super.onCreate`: the engine's reading view can't be restored from saved state, so the
         * guard lets the framework instantiate it and then discards it before it can resume; the
         * reader hosts a fresh one.
         */
        fun installRestoreGuard(activity: FragmentActivity) {
            EntryPointAccessors.fromApplication(activity.applicationContext, ReaderRestoreGuardEntryPoint::class.java)
                .restoreGuard()
                .install(activity)
        }
    }
}

/** The engine's activity re-creation guard; see [ReaderEngine.installRestoreGuard]. */
fun interface ReaderRestoreGuard {
    fun install(activity: FragmentActivity)
}

// The guard runs before the activity is injected, so it is looked up from the application.
@EntryPoint
@InstallIn(SingletonComponent::class)
interface ReaderRestoreGuardEntryPoint {
    fun restoreGuard(): ReaderRestoreGuard
}

/** The reading view, as Compose hosts it. */
interface ReaderNavigator {
    /**
     * Shows the reading view in [container], through the activity's [fragmentManager]. Doesn't block
     * the first frame: the view is added once the container is attached, and a view restored from
     * a previous configuration is replaced.
     */
    fun host(container: FragmentContainerView, fragmentManager: FragmentManager)

    /** Removes the reading view from its container (the host is going away). */
    fun unhost()
}

/** A page turn asked for: in reading order, or toward a side, which the book's direction decides. */
enum class PageTurn { Next, Previous, Left, Right }

/**
 * A live reading session. The book-scoped reading workflow owns this interface; Compose receives
 * only its [ReaderNavigator] facet.
 */
interface ReaderSession : ReaderNavigator {
    val title: String
    val tableOfContents: List<ReaderTocItem>

    /** The book's pages turn from right to left. */
    val rightToLeft: Boolean get() = false
    val currentLocator: StateFlow<ReaderLocator?>

    /** The book's text for whole-book read-aloud, sentence by sentence; null when the engine can't give it. */
    val readAloud: ReadAloudSource? get() = null

    /** Atomic first-frame state; the UI reveals content only from [ReaderRenderState.Ready]. */
    val renderState: StateFlow<ReaderRenderState>

    /** Emits when the user taps the centre of the page (used to open the controls sheet). */
    val centerTaps: SharedFlow<Unit>

    /**
     * Emits an action the user picked from the text-selection menu, with the selection. The engine
     * finishes the selection action mode itself; what each action does is up to the caller.
     */
    val selections: SharedFlow<ReaderSelection>

    /**
     * Emits a footnote's content (HTML) when the user taps a footnote reference, so the UI can show
     * it in a popup instead of the engine jumping to the note at the bottom of the resource.
     */
    val footnotes: SharedFlow<String>

    /** Emits the id of an on-page highlight the user tapped, so the UI can edit/delete it. */
    val highlightTaps: SharedFlow<String>

    /** The book's page list (printed page numbers), in reading order; empty when it has none. */
    val pageList: StateFlow<List<ReaderPageTarget>> get() = NoPages

    /**
     * Emits where the reader was when they followed a link in the text, which the engine follows
     * itself: the caller's own jumps (contents, search, bookmarks) it knows about already.
     */
    val linkJumps: SharedFlow<ReaderLocator> get() = NoLocators

    /** Emits an image the reader opened from the page (a tap on it, or a long press). */
    val images: SharedFlow<ReaderImage> get() = NoImages

    /**
     * Emits as a page turn the engine draws itself (the page curl) begins: the reader's controls
     * get out of the way, as they would be curled along with the page.
     */
    val pageTurnStarts: SharedFlow<Unit> get() = NoUnits

    /**
     * Whether the reader's controls are over the page. A page turn the engine draws from snapshots
     * would carry them along, so while they show it first asks them away ([pageTurnStarts]).
     */
    fun setControlsShown(shown: Boolean) {}

    /** Applies reading preferences (layout/theme/font/size). Safe to call before/after hosting. */
    fun applySettings(settings: ReaderSettings)

    /**
     * Verifies that the hosted navigator is still rendering [currentLocator] after the app returns
     * to the foreground. A stale position is restored; a blank/unrecoverable navigator is rebuilt.
     */
    fun onForegroundResumed()

    /**
     * Turns the page as the reader chose to have it turned (curl, slide, none); on a scrolling page
     * moves by just under a screen, and on into the next chapter at the end of this one. For
     * hardware keys: the engine's own tap zones and swipes turn pages themselves. False when the
     * page can't take it (not shown yet, or text is selected), so the key keeps its usual meaning.
     */
    fun turnPage(turn: PageTurn): Boolean = false

    // Chapter navigation, driven by the custom chrome.
    fun nextChapter()
    fun previousChapter()

    /** Jumps to a specific locator (e.g. a TOC entry's stored position). */
    fun goToLocator(locatorJson: String)

    /**
     * Jumps to [progression] (0..1) of the way through the chapter being read, as
     * [ReaderLocator.chapterProgression] measures it (the reader's position slider).
     */
    fun goToChapterProgression(progression: Double) = Unit

    /**
     * Shows the page at [progression] of the chapter while a finger is on the slider, without going
     * there: [currentLocator] stays where reading is until [goToChapterProgression]. Null puts the
     * page back, unless a jump has been made since.
     */
    fun previewChapterProgression(progression: Double?) = Unit

    /**
     * The current position in a form that survives a different screen size, font, or layout: the
     * first visible element (selector + surrounding text) with the chapter progression as fallback.
     * Used to resume on other devices. Null when the navigator can't tell yet.
     */
    suspend fun portableLocator(): String? = null

    /**
     * Renders the given highlights on the page (replacing the previous set). Safe to call before the
     * navigator is hosted — the engine re-applies them once it is.
     */
    fun applyHighlights(highlights: List<ReaderHighlight>)

    /**
     * Full-text search across the whole publication. Returns a bounded list of hits (empty when the
     * query is blank or the publication isn't searchable). Suspends while scanning; cancellable.
     */
    suspend fun search(query: String): List<ReaderSearchResult>

    /** Underlines the given search hits on the page (replacing the previous search set). */
    fun applySearchDecorations(results: List<ReaderSearchResult>)

    /** Clears the on-page search underlines. */
    fun clearSearch()

    fun close()
}
