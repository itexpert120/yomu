package com.itexpert120.yomu.data.reader.foliate

import android.animation.ValueAnimator
import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.core.view.doOnAttach
import androidx.core.view.doOnLayout
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.FragmentManager
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewStartUpConfig
import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.core.model.ReaderLayout
import com.itexpert120.yomu.core.model.ReaderPageTurn
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.model.ReaderTextAlign
import com.itexpert120.yomu.core.reader.PageTurn
import com.itexpert120.yomu.core.reader.ReaderEngine
import com.itexpert120.yomu.core.reader.ReaderHighlight
import com.itexpert120.yomu.core.reader.ReaderImage
import com.itexpert120.yomu.core.reader.ReaderLocator
import com.itexpert120.yomu.core.reader.ReaderNeighbour
import com.itexpert120.yomu.core.reader.ReaderOpenRequest
import com.itexpert120.yomu.core.reader.ReaderOpenResult
import com.itexpert120.yomu.core.reader.ReaderOpenTrace
import com.itexpert120.yomu.core.reader.ReaderPageTarget
import com.itexpert120.yomu.core.reader.ReaderPublicationCache
import com.itexpert120.yomu.core.reader.ReaderRenderState
import com.itexpert120.yomu.core.reader.ReaderSearchResult
import com.itexpert120.yomu.core.reader.ReaderSelection
import com.itexpert120.yomu.core.reader.ReaderSession
import com.itexpert120.yomu.core.reader.ReaderSpread
import com.itexpert120.yomu.core.reader.ReaderTocItem
import com.itexpert120.yomu.core.reader.isContentsFile
import com.itexpert120.yomu.data.diagnostics.CrashLog
import com.itexpert120.yomu.data.fonts.FontRepository
import com.itexpert120.yomu.data.reader.ReadingPosition
import com.itexpert120.yomu.data.reader.StoryPlace
import com.itexpert120.yomu.data.reader.backMatterStart
import com.itexpert120.yomu.data.reader.readium.ReadiumEpubParser
import com.itexpert120.yomu.reader.epub.EpubBook
import com.itexpert120.yomu.reader.web.FoliateReader
import com.itexpert120.yomu.reader.web.PageCurlSupport
import com.itexpert120.yomu.reader.web.SearchText
import com.itexpert120.yomu.reader.web.SelectionAction
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.ceil

/**
 * Reads EPUBs with foliate-js in a WebView ([FoliateReader]), turning pages natively.
 *
 * Positions are stored as Readium's locator JSON (href + progression, plus foliate's CFI under
 * `locations.cfi`): earlier versions of the app read books with Readium, their positions, bookmarks
 * and highlights are still in libraries, and devices that sync may still run one. The contents and
 * their ids come from Readium's parser (kept from import, or [ReadiumEpubParser.publicationCache] on
 * a miss), so chapter read marks stay keyed the same.
 *
 * Scroll mode continues into the adjacent chapter when the reader pulls on past either end.
 */
@Singleton
class FoliateReaderEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val parser: ReadiumEpubParser,
    private val crashLog: CrashLog,
    private val fonts: FontRepository,
) : ReaderEngine {

    private val main = Handler(Looper.getMainLooper())
    private val prepareScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // One reader page loaded ahead of a tap (main thread only), and one book read ahead.
    private var warmReader: FoliateReader? = null
    private var webViewStarted = false
    private var warming = false
    private val prepareLock = Any()
    private var prepared: Pair<String, Deferred<Prepared?>>? = null

    private class Prepared(val book: FoliateBook, val cache: ReaderPublicationCache)

    init {
        // Earlier versions kept which engine to read with here.
        prepareScope.launch { context.deleteSharedPreferences("reader_engine") }
        // Leaving the app (or memory pressure) gives the warm page and the prepared book back.
        context.registerComponentCallbacks(
            object : ComponentCallbacks2 {
                override fun onTrimMemory(level: Int) {
                    if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) releasePrepared()
                }

                override fun onConfigurationChanged(newConfig: Configuration) = Unit

                @Deprecated("Deprecated in Java")
                override fun onLowMemory() = releasePrepared()
            },
        )
    }

    override suspend fun open(request: ReaderOpenRequest): ReaderOpenResult? {
        ReaderOpenTrace.mark("reader.foliate-open")
        val ready = takePrepared(request.filePath)?.let { runCatching { it.await() }.getOrNull() }
        if (ready != null) ReaderOpenTrace.mark("reader.publication-prepared")
        val loaded = ready
            ?: withContext(Dispatchers.IO) { load(request.filePath, request.publicationCache) }
            ?: return null
        val book = loaded.book
        val cache = loaded.cache
        ReaderOpenTrace.mark("reader.session-assembled")
        val session = FoliateReaderSession(
            book = book,
            tableOfContents = cache.toc,
            initialLocatorJson = request.initialLocatorJson,
            initialSettings = request.initialSettings,
            crashLog = crashLog,
            isLookupPhrase = request.isLookupPhrase,
            newReader = ::takeWarmReader,
            installedFonts = fonts.installedNow,
        )
        return ReaderOpenResult(session, cache)
    }

    private suspend fun load(filePath: String, publicationCache: ReaderPublicationCache?): Prepared? {
        val file = File(filePath).takeIf { it.isFile } ?: return null
        val cache = publicationCache?.takeIf { it.toc.isNotEmpty() }
            ?: parser.publicationCache(filePath)
            ?: ReaderPublicationCache()
        val book = runCatching { FoliateBook.read(file, cache) }
            .onFailure { Log.w(TAG, "Couldn't read ${file.name}", it) }
            .getOrNull() ?: return null
        // Books indexed before their pages were counted as published.
        return Prepared(book, if (book.fixedLayout && !cache.fixedPages) cache.asFixedPages() else cache)
    }

    override fun prepare(filePath: String, publicationCache: ReaderPublicationCache?) {
        synchronized(prepareLock) {
            if (prepared?.first == filePath) return
            prepared?.second?.cancel()
            prepared = filePath to prepareScope.async { load(filePath, publicationCache) }
        }
        main.post { preparedFile = File(filePath).also(::loadIntoWarmReader) }
    }

    // The book the next tap is likely to open; the warm page loads it too. Main thread.
    private var preparedFile: File? = null

    private fun loadIntoWarmReader(file: File) {
        val warm = warmReader ?: return
        when (warm.bookFile) {
            null -> warm.preload(file)

            file -> Unit

            // It holds another book: replace it with an empty page for the new one.
            else -> {
                warm.close()
                warmReader = newWarmReader()
            }
        }
    }

    private fun takePrepared(filePath: String): Deferred<Prepared?>? = synchronized(prepareLock) {
        prepared?.takeIf { it.first == filePath }?.second?.also { prepared = null }
    }

    override fun releasePrepared() {
        synchronized(prepareLock) {
            prepared?.second?.cancel()
            prepared = null
        }
        main.post {
            warmReader?.close()
            warmReader = null
        }
    }

    /**
     * Starts Chromium off the main thread, then — when the main thread is idle — builds a reader
     * page and loads its scripts, so the next book opens into a page that is already waiting.
     */
    @androidx.annotation.OptIn(WebViewCompat.ExperimentalAsyncStartUp::class)
    override fun warmUp() {
        if (warmReader != null || warming) return
        warming = true
        val buildWhenIdle = {
            main.post {
                Looper.myQueue().addIdleHandler {
                    warming = false
                    if (warmReader == null) warmReader = newWarmReader()
                    preparedFile?.let(::loadIntoWarmReader)
                    false
                }
            }
        }
        if (webViewStarted) {
            buildWhenIdle()
            return
        }
        runCatching {
            val config = WebViewStartUpConfig.Builder(Dispatchers.Default.asExecutor())
                .setShouldRunUiThreadStartUpTasks(true)
                .build()
            WebViewCompat.startUpWebView(
                context,
                config,
                WebViewCompat.WebViewStartUpCallback {
                    webViewStarted = true
                    buildWhenIdle()
                },
            )
        }.onFailure {
            webViewStarted = true
            buildWhenIdle()
        }
    }

    private fun newWarmReader(): FoliateReader? = runCatching {
        ReaderOpenTrace.mark("reader.foliate-warm-page")
        FoliateReader(context).also { reader ->
            preparedFile?.takeIf { it.isFile }?.let(reader::preload)
            reader.onRendererGone = {
                if (warmReader === reader) {
                    warmReader = null
                    reader.close()
                }
            }
        }
    }.onFailure { Log.w(TAG, "Couldn't build a warm reader page", it) }.getOrNull()

    /** The warm page for [file] if there is one (handing it over), else a fresh reader. Main thread. */
    private fun takeWarmReader(activity: Activity, file: File): FoliateReader {
        val warm = warmReader
        warmReader = null
        if (warm != null && warm.bookFile != null && warm.bookFile != file) {
            warm.close()
        } else if (warm != null) {
            ReaderOpenTrace.mark("reader.foliate-warm-page-taken")
            warm.attachTo(activity)
            return warm
        }
        return FoliateReader(activity)
    }

    override suspend fun tableOfContents(filePath: String): List<ReaderTocItem>? = parser.tableOfContents(filePath)

    private companion object {
        const val TAG = "FoliateEngine"
    }
}

/** What the session needs to know about a book, read straight from the EPUB's package. */
internal class FoliateBook(
    val file: File,
    val title: String?,
    /** Spine items' paths inside the EPUB, in foliate's section order. */
    val paths: List<String>,
    val mediaTypes: List<String>,
    /** The same items as locator hrefs, written exactly as Readium writes them. */
    val readingOrder: List<String>,
    val weights: List<Int>,
    /** Where the story is over, when the book says; and the last file reading on reaches. */
    val storyEnd: StoryPlace?,
    val lastLinear: Int,
    val fixedLayout: Boolean = false,
    val rightToLeft: Boolean = false,
) {
    private val indexByPath: Map<String, Int> = HashMap<String, Int>().apply {
        paths.forEachIndexed { index, path -> putIfAbsent(path, index) }
    }

    /** The section a locator href points into, or -1. */
    fun indexOfHref(href: String?): Int = indexOf(indexByPath, href)

    companion object {
        private fun indexOf(indexByPath: Map<String, Int>, href: String?): Int {
            val path = href?.substringBefore('#')?.substringBefore('?')?.removePrefix("/") ?: return -1
            return indexByPath[path] ?: indexByPath[Uri.decode(path)] ?: -1
        }

        fun read(file: File, cache: ReaderPublicationCache): FoliateBook = EpubBook.open(file).use { epub ->
            val spine = epub.spine
            // Prefer the exact href strings Readium's parser produced (TOC targets and its resource keys)
            // so positions compare equal with stored ones; encode the rest the same way.
            val known = HashMap<String, String>()
            cache.toc.forEach { known.putIfAbsent(Uri.decode(it.resourceHref.removePrefix("/")), it.resourceHref) }
            cache.resourceWeights.keys.forEach { known.putIfAbsent(Uri.decode(it.removePrefix("/")), it) }
            val weights = ZipFile(file).use { zip ->
                if (epub.fixedLayout) return@use List(spine.size) { 1 }
                spine.map { item ->
                    // As the index weighs it, so a page has the same number in Contents and in the margin.
                    val size = zip.getEntry(item.path)?.size?.takeUnless { isContentsFile(item.path) } ?: 0L
                    ceil(size.coerceAtLeast(1L) / 1024.0).toInt().coerceAtLeast(1)
                }
            }
            val indexByPath = HashMap<String, Int>()
            spine.forEach { indexByPath.putIfAbsent(it.path, it.index) }
            FoliateBook(
                file = file,
                title = epub.title,
                paths = spine.map { it.path },
                mediaTypes = spine.map { it.mediaType },
                readingOrder = spine.map { known[it.path] ?: Uri.encode(it.path, "/") },
                weights = weights,
                storyEnd = runCatching { epub.backMatterStart(cache.toc, weights) { indexOf(indexByPath, it) } }.getOrNull(),
                lastLinear = spine.indexOfLast { it.linear }.takeIf { it >= 0 } ?: spine.lastIndex,
                fixedLayout = epub.fixedLayout,
                rightToLeft = epub.rightToLeft,
            )
        }
    }
}

private class FoliateReaderSession(
    private val book: FoliateBook,
    override val tableOfContents: List<ReaderTocItem>,
    initialLocatorJson: String?,
    initialSettings: ReaderSettings,
    private val crashLog: CrashLog,
    private val isLookupPhrase: (String) -> Boolean,
    private val newReader: (Activity, File) -> FoliateReader,
    private val installedFonts: StateFlow<List<CustomFontRef>>,
) : ReaderSession {

    override val title: String = book.title ?: "Reading"
    override val rightToLeft: Boolean = book.rightToLeft

    private val main = Handler(Looper.getMainLooper())

    private val _currentLocator = MutableStateFlow<ReaderLocator?>(null)
    override val currentLocator: StateFlow<ReaderLocator?> = _currentLocator.asStateFlow()

    private val _renderState = MutableStateFlow<ReaderRenderState>(ReaderRenderState.Opening)
    override val renderState: StateFlow<ReaderRenderState> = _renderState.asStateFlow()

    private val _centerTaps = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val centerTaps: SharedFlow<Unit> = _centerTaps.asSharedFlow()
    private val _pageTurnStarts = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val pageTurnStarts: SharedFlow<Unit> = _pageTurnStarts.asSharedFlow()
    private var controlsShown = false

    override fun setControlsShown(shown: Boolean) {
        controlsShown = shown
        reader?.controlsShown = shown
    }

    private val _selections = MutableSharedFlow<ReaderSelection>(extraBufferCapacity = 1)
    override val selections: SharedFlow<ReaderSelection> = _selections.asSharedFlow()

    private val _highlightTaps = MutableSharedFlow<String>(extraBufferCapacity = 1)
    override val highlightTaps: SharedFlow<String> = _highlightTaps.asSharedFlow()

    private val _footnotes = MutableSharedFlow<String>(extraBufferCapacity = 1)
    override val footnotes: SharedFlow<String> = _footnotes.asSharedFlow()

    private val _pageList = MutableStateFlow<List<ReaderPageTarget>>(emptyList())
    override val pageList: StateFlow<List<ReaderPageTarget>> = _pageList.asStateFlow()

    private val _linkJumps = MutableSharedFlow<ReaderLocator>(extraBufferCapacity = 1)
    override val linkJumps: SharedFlow<ReaderLocator> = _linkJumps.asSharedFlow()

    private val _images = MutableSharedFlow<ReaderImage>(extraBufferCapacity = 1)
    override val images: SharedFlow<ReaderImage> = _images.asSharedFlow()

    // The latest highlight set, drawn once the page shows (and again on a rebuilt page).
    private var highlights: List<ReaderHighlight> = emptyList()

    private var settings = initialSettings
    private var reader: FoliateReader? = null
    private var readerActivity: Activity? = null
    private var hostContainer: FragmentContainerView? = null
    private var hostFragmentManager: FragmentManager? = null
    private var closed = false

    // Where to (re)open the page: the start position, then wherever the reader last was.
    private var target: JSONObject = initialLocatorJson?.let(::targetFor) ?: JSONObject().put("index", 0).put("fraction", 0)

    private val position = ReadingPosition(
        sections = tableOfContents.mapNotNull { item ->
            val json = item.locatorJson ?: return@mapNotNull null
            val locator = runCatching { JSONObject(json) }.getOrNull() ?: return@mapNotNull null
            val index = book.indexOfHref(locator.optString("href"))
            if (index < 0) return@mapNotNull null
            val progression = locator.optJSONObject("locations")?.optDouble("progression")?.takeUnless { it.isNaN() }
            ReadingPosition.Section(
                id = item.id,
                title = item.title,
                resourceIndex = index,
                startProgression = item.startProgression ?: progression ?: 0.0,
                target = json,
            )
        },
        readingOrder = book.readingOrder,
        resourceWeights = book.weights,
        layout = initialSettings.layout,
        initialHref = target.optInt("index", -1).let { book.readingOrder.getOrNull(it) },
        initialProgression = target.optDouble("fraction").takeUnless { it.isNaN() },
        storyEnd = book.storyEnd,
        lastResource = book.lastLinear,
        fixedPages = book.fixedLayout,
    )

    override val readAloud = FoliateReadAloud(
        reader = { reader },
        hrefs = book.readingOrder,
        controlsShown = { controlsShown },
        onPlace = ::onSpokenPlace,
    )

    // Read aloud went on while the page couldn't be seen, and so couldn't move.
    private var movedUnseen = false

    /** Read aloud got to [place] unseen: that is where reading is, though the page follows only once it shows. */
    private fun onSpokenPlace(place: JSONObject) {
        val index = place.optInt("index", -1)
        val href = book.readingOrder.getOrNull(index) ?: return
        val cfi = place.optString("cfi").takeIf { it.isNotEmpty() } ?: return
        val fraction = place.optDouble("fraction", 0.0)
        val from = target.optInt("index", -1)
        if (index == from + 1) position.expectSequentialCrossing(href)
        val snapshot = position.onLocator(href = href, progression = fraction, totalProgression = null, title = null)
        val locator = JSONObject()
            .put("href", href)
            .put("type", book.mediaTypes[index])
            .apply { snapshot.chapterTitle?.let { put("title", it) } }
            .put("locations", JSONObject().put("progression", fraction).put("cfi", cfi))
        movedUnseen = true
        target = JSONObject().put("index", index).put("cfi", cfi)
        _currentLocator.value = snapshot.toReaderLocator(locator.toString())
    }

    // region Hosting

    override fun host(container: FragmentContainerView, fragmentManager: FragmentManager) {
        hostContainer = container
        hostFragmentManager = fragmentManager
        container.doOnAttach {
            if (closed || hostContainer !== container) return@doOnAttach
            val activity = container.context.findActivity() ?: return@doOnAttach
            val current = reader?.takeIf { readerActivity === activity } ?: createReader(activity)
            FoliateHostFragment.pendingView = current.view
            val transaction = fragmentManager.beginTransaction().setReorderingAllowed(true)
            fragmentManager.findFragmentByTag(HOST_TAG)?.let(transaction::remove)
            transaction.add(container.id, FoliateHostFragment::class.java, null, HOST_TAG).commitAllowingStateLoss()
        }
    }

    override fun unhost() {
        val fragmentManager = hostFragmentManager ?: return
        fragmentManager.findFragmentByTag(HOST_TAG)?.let {
            fragmentManager.beginTransaction().remove(it).commitAllowingStateLoss()
        }
        hostContainer = null
        hostFragmentManager = null
    }

    private fun createReader(activity: Activity): FoliateReader {
        reader?.close()
        _renderState.value = ReaderRenderState.Opening
        ReaderOpenTrace.mark("reader.foliate-webview")
        val created = newReader(activity, book.file)
        // The book itself loads now; only showing it waits for the page's size.
        created.preload(book.file)
        created.onEvent = ::onPageEvent
        created.controlsShown = controlsShown
        created.onRendererGone = ::onRendererGone
        created.isLookupPhrase = isLookupPhrase
        created.onSelection = ::onSelection
        created.userFonts = userFonts(settings)
        // The reader screen already reserves room for its bars around this view. Padding it again for
        // the system bars would resize the page as they hide just after it opens, and the book would
        // re-lay out under the reader (a visible jump from the restored page).
        // Lay the book out at the page's real size: start once the view has been laid out.
        created.view.doOnLayout {
            if (reader === created) {
                created.open(book.file, JSONObject().put("start", target).put("settings", settingsJson(settings)).toString())
            }
        }
        reader = created
        readerActivity = activity
        // With the open, so the first page shows its highlights (the page draws each chapter's as
        // its overlay is made).
        drawHighlights()
        return created
    }

    private fun onRendererGone() = rebuild("Reader: WebView renderer was killed; rebuilt the page view")

    /** Replaces the page with a fresh one at [target] (the old one is dead or not answering). */
    private fun rebuild(reason: String) {
        if (closed) return
        crashLog.note(reason)
        // A search running in the old page ends with the hits it had.
        activeSearch?.events?.close()
        reader?.close()
        reader = null
        val container = hostContainer
        val fragmentManager = hostFragmentManager
        if (container != null && fragmentManager != null) host(container, fragmentManager)
    }

    // endregion

    // region Page events

    private fun onPageEvent(name: String, json: String) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "page $name $json")
        when (name) {
            "first-page" -> {
                ReaderOpenTrace.mark("reader.first-page")
                _renderState.value = ReaderRenderState.Ready(_currentLocator.value?.href)
                drawSearchHits()
            }

            "highlight-tap" -> JSONObject(json).optString("id").takeIf { it.isNotEmpty() }?.let(_highlightTaps::tryEmit)

            "relocate" -> onRelocate(JSONObject(json))

            "center-tap" -> _centerTaps.tryEmit(Unit)

            "curl-start" -> _pageTurnStarts.tryEmit(Unit)

            "footnote" -> JSONObject(json).optString("html").takeIf { it.isNotBlank() }?.let(_footnotes::tryEmit)

            // Emitted before the page moves, so the current position is the one left.
            "link-jump" -> _currentLocator.value?.let(_linkJumps::tryEmit)

            "page-list" -> _pageList.value = pageTargets(JSONObject(json).optJSONArray("pages"))

            "image" -> onImage(JSONObject(json))

            "search-hits", "search-done" -> onSearchEvent(name, JSONObject(json))

            "read-aloud" -> readAloud.onSection(JSONObject(json))

            "continue" -> JSONObject(json).let { continueReading(it.optInt("index", -1), it.optBoolean("forward")) }

            "script", "book", "view-open", "section-loaded" -> ReaderOpenTrace.mark("reader.foliate-$name")

            "error" -> Log.w(TAG, "page: $json")
        }
    }

    private fun onRelocate(event: JSONObject) {
        val index = event.optInt("index", -1)
        val href = book.readingOrder.getOrNull(index) ?: return
        val fraction = event.optDouble("fraction", 0.0).takeUnless { it.isNaN() } ?: 0.0
        val total = event.optDouble("total").takeUnless { it.isNaN() }
        val cfi = event.optString("cfi").takeIf { it.isNotEmpty() && it != "null" }
        // The contents entry's label; for a section the contents don't list, its own heading.
        val title = (event.optString("title").takeIf { it.isNotEmpty() && it != "null" })
            ?: event.optString("heading").takeIf { it.isNotBlank() && it != "null" }
        val pageLabel = event.optString("pageLabel").takeIf { it.isNotEmpty() && it != "null" }
        if (event.optBoolean("scrolled")) {
            position.onScrollMeasured(href, event.optDouble("measured", fraction).takeUnless { it.isNaN() } ?: fraction)
        } else {
            position.onPage(href, event.optInt("page"), event.optInt("pages"))
        }
        position.lastShownResource = event.optInt("lastIndex", index)
        // A continue that ends up somewhere else completes nothing.
        continuing?.let { (from, to) ->
            if (index != from) {
                if (index != to) position.cancelCrossing()
                continuing = null
            }
        }
        val snapshot = position.onLocator(href = href, progression = fraction, totalProgression = total, title = title)
        val locations = JSONObject().put("progression", fraction)
        total?.let { locations.put("totalProgression", it) }
        cfi?.let { locations.put("cfi", it) }
        val locator = JSONObject()
            .put("href", href)
            .put("type", book.mediaTypes[index])
            .apply { (snapshot.chapterTitle ?: title)?.let { put("title", it) } }
            .put("locations", locations)
        target = JSONObject().put("index", index).apply { if (cfi != null) put("cfi", cfi) else put("fraction", fraction) }
        val readerLocator = snapshot.toReaderLocator(locator.toString()).copy(
            pageLabel = pageLabel,
            spread = spreadOf(event, snapshot.bookProgress),
        )
        if (readerLocator != _currentLocator.value) _currentLocator.value = readerLocator
    }

    private fun spreadOf(event: JSONObject, progress: Double): ReaderSpread? {
        val columns = event.optInt("columns", 1)
        val neighbour = event.optJSONObject("neighbour")?.takeIf { columns == 2 }?.let {
            val first = it.optBoolean("first")
            ReaderNeighbour(position.titleOf(it.optInt("index", -1), atEnd = first), first)
        }
        val firstPage = position.firstPageProgress(columns) ?: progress.takeIf { neighbour != null } ?: return null
        return ReaderSpread(firstPage, facing = neighbour != null || event.optBoolean("facing", true), neighbour = neighbour)
    }

    /** The page list's entries as locators: their section's href, plus the fragment they point at. */
    private fun pageTargets(pages: JSONArray?): List<ReaderPageTarget> {
        pages ?: return emptyList()
        return (0 until pages.length()).mapNotNull { i ->
            val page = pages.optJSONObject(i) ?: return@mapNotNull null
            val label = page.optString("label").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val href = page.optString("href")
            val index = book.indexOfHref(href).takeIf { it >= 0 } ?: return@mapNotNull null
            val fragment = href.substringAfter('#', "").takeIf { it.isNotEmpty() }
            val locations = JSONObject()
            if (fragment != null) locations.put("fragments", JSONArray().put(fragment)) else locations.put("progression", 0.0)
            val locator = JSONObject()
                .put("href", book.readingOrder[index])
                .put("type", book.mediaTypes[index])
                .put("title", label)
                .put("locations", locations)
            ReaderPageTarget(label, locator.toString())
        }
    }

    private fun onImage(event: JSONObject) {
        val bytes = runCatching { Base64.decode(event.optString("data"), Base64.DEFAULT) }.getOrNull() ?: return
        if (bytes.isEmpty()) return
        val description = event.optString("description").takeIf { it.isNotBlank() && it != "null" }
        _images.tryEmit(ReaderImage(bytes, event.optString("type").ifBlank { "image/png" }, description))
    }

    // endregion

    // region Navigation

    // A scroll-mode continue (from section, to section) until the page reports a new section.
    private var continuing: Pair<Int, Int>? = null

    /**
     * Scroll mode: the reader pulled past a chapter's end (or start) to read on into section
     * [index]; the page is already moving there (it animates the change itself). Going forward is
     * reading continuously, so it completes the chapter left behind; going back opens the previous
     * section at its end.
     */
    private fun continueReading(index: Int, forward: Boolean) {
        val href = book.readingOrder.getOrNull(index) ?: return
        if (forward) {
            position.expectSequentialCrossing(href)
            continuing = target.optInt("index", -1) to index
        }
        target = JSONObject().put("index", index).put("fraction", if (forward) 0 else 1)
    }

    override fun turnPage(turn: PageTurn): Boolean {
        if (_renderState.value !is ReaderRenderState.Ready) return false
        return reader?.turnPage(
            when (turn) {
                PageTurn.Next -> "next"
                PageTurn.Previous -> "prev"
                PageTurn.Left -> "left"
                PageTurn.Right -> "right"
            },
        ) ?: false
    }

    override fun nextChapter() = goToSection(+1)

    override fun previousChapter() = goToSection(-1)

    private fun goToSection(delta: Int) {
        val locatorJson = position.sectionTarget(delta)
        if (locatorJson != null) return goToLocator(locatorJson)
        // No logical section that way: fall back to the adjacent spine item.
        val index = target.optInt("index", -1) + delta
        if (index in book.paths.indices) go(JSONObject().put("index", index).put("fraction", 0))
    }

    override fun goToLocator(locatorJson: String) {
        targetFor(locatorJson)?.let(::go)
    }

    override fun goToChapterProgression(progression: Double) {
        chapterPlace(progression)?.let(::go)
    }

    override fun previewChapterProgression(progression: Double?) {
        if (progression != null) {
            val place = chapterPlace(progression) ?: return
            previewing = true
            reader?.scrub(place.toString())
        } else if (previewing) {
            go(target)
        }
    }

    /** In the page's own progress terms (pages / scroll range), which only it can turn into a place. */
    private fun chapterPlace(progression: Double): JSONObject? {
        val (href, resourceProgress) = position.chapterTarget(progression) ?: return null
        val index = position.resourceIndexOf(href).takeIf { it in book.paths.indices } ?: return null
        return JSONObject().put("index", index).put("progress", resourceProgress)
    }

    // The page shows a place under the slider; [target] is still where reading is.
    private var previewing = false

    private fun go(next: JSONObject) {
        previewing = false
        target = next
        reader?.goTo(next.toString())
    }

    /** A foliate target for a stored locator: its CFI when it has one, else href + fragment/progression. */
    private fun targetFor(locatorJson: String): JSONObject? {
        val locator = runCatching { JSONObject(locatorJson) }.getOrNull() ?: return null
        val index = book.indexOfHref(locator.optString("href"))
        if (index < 0) return null
        val locations = locator.optJSONObject("locations")
        val cfi = locations?.optString("cfi")?.takeIf { it.isNotEmpty() }
        val fragment = locations?.optJSONArray("fragments")?.optString(0)?.takeIf { it.isNotEmpty() }
        val progression = locations?.optDouble("progression")?.takeUnless { it.isNaN() }
        val text = quotedText(locator)
        return JSONObject().put("index", index).apply {
            when {
                cfi != null -> put("cfi", cfi)

                // A position without a CFI (from a version that read with Readium, or an
                // imported Calibre highlight) is found by its text.
                text != null -> put("text", text).put("fraction", progression ?: 0.0)

                fragment != null -> put("href", "${book.paths[index]}#$fragment")

                else -> put("fraction", progression ?: 0.0)
            }
        }
    }

    /** A locator's `text` (before / highlight / after) when it quotes some, else null. */
    private fun quotedText(locator: JSONObject): JSONObject? {
        val text = locator.optJSONObject("text") ?: return null
        val highlight = text.optString("highlight").takeIf { it.isNotBlank() } ?: return null
        return JSONObject()
            .put("before", text.optString("before"))
            .put("highlight", highlight)
            .put("after", text.optString("after"))
    }

    // endregion

    // region Settings

    override fun applySettings(settings: ReaderSettings) {
        if (settings == this.settings) return
        this.settings = settings
        position.layout = settings.layout
        reader?.let {
            it.userFonts = userFonts(settings)
            it.applySettings(settingsJson(settings).toString())
        }
    }

    private fun userFonts(settings: ReaderSettings): Map<String, File> = FoliateFont.of(settings).userFiles +
        FoliateFont.scripts(installedFonts.value).map { (_, file) -> File(file.regularPath) }.associateBy { it.name }

    /** A font for the book's script that arrives while it is open is drawn at once. */
    private val fontWatch = CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
        installedFonts.map(FoliateFont::scripts).distinctUntilChanged().drop(1).collect {
            reader?.let {
                it.userFonts = userFonts(settings)
                it.applySettings(settingsJson(settings).toString())
            }
        }
    }

    private fun settingsJson(settings: ReaderSettings): JSONObject {
        val palette = settings.colorPalette
        val reading = FoliateFont.of(settings)
        val font = JSONObject()
            .put("family", reading.family)
            // It may be made for the book's own script: it goes before the page's fonts for one.
            .put("installed", settings.customFont != null)
            .put(
                "scripts",
                JSONArray().apply {
                    FoliateFont.scripts(installedFonts.value).forEach { (script, file) ->
                        put(
                            JSONObject().put("family", script.displayName).put("languages", JSONArray(script.languages))
                                .put("src", FoliateFont.USER_FONTS_PATH + File(file.regularPath).name),
                        )
                    }
                },
            )
            .put(
                "faces",
                JSONArray().apply {
                    reading.faces.forEach { face ->
                        put(JSONObject().put("src", face.src).put("style", face.style).put("weight", face.weight))
                    }
                },
            )
        return JSONObject()
            .put("flow", if (settings.layout == ReaderLayout.Scroll) "scrolled" else "paginated")
            .put(
                "colors",
                JSONObject()
                    .put("page", css(palette.backgroundArgb))
                    .put("ink", css(palette.textArgb))
                    .put("link", css(palette.linkArgb))
                    .put("dark", !settings.isLightBackground),
            )
            .put("font", font)
            .put("fontScale", settings.renderedFontScale.toDouble())
            // Beside the font, not in it: a page colour that changes these needs no font loaded.
            .put("textWeight", settings.textWeight)
            .put("fontLineHeight", settings.fontLineHeight.toDouble())
            .apply {
                settings.lineHeight?.let { put("lineHeight", it.toDouble()) }
                settings.paragraphSpacing?.let { put("paragraphSpacing", it.toDouble()) }
            }
            // Readium's page-margin factor (1 = its default gutter) as foliate's gap.
            .put("gap", "${"%.2f".format(java.util.Locale.US, 5.0 * (settings.pageMargins ?: 1f))}%")
            // Also scales the column's maximum width, which is what sets the margins on wide screens.
            .put("margins", (settings.pageMargins ?: 1f).toDouble())
            .put(
                "align",
                when (settings.textAlign) {
                    ReaderTextAlign.Default -> "publisher"
                    ReaderTextAlign.Left -> "start"
                    ReaderTextAlign.Justify -> "justify"
                },
            )
            .put("tapTurns", settings.tapNavigation)
            .put("showScrollbar", settings.showScrollbar)
            .put("spread", settings.twoPageSpread)
            // The curl is a shader; without it a page slides.
            .put("pageTurn", if (settings.turn == ReaderPageTurn.Curl && PageCurlSupport.supported) "curl" else "slide")
            .put("adaptPictures", settings.adaptPictures)
            .put("animated", settings.turn != ReaderPageTurn.None && ValueAnimator.areAnimatorsEnabled())
    }

    private fun css(argb: Long): String = "#%06X".format(argb and 0xFFFFFF)

    // endregion

    // region Session hooks

    /**
     * Back from the background: a killed renderer is rebuilt by [onRendererGone]; this also catches
     * a page that no longer answers (rebuilt) or that lost its chapter (sent back to [target]).
     */
    override fun onForegroundResumed() {
        val current = reader ?: return
        if (_renderState.value !is ReaderRenderState.Ready) return
        if (movedUnseen) {
            movedUnseen = false
            current.goTo(target.toString())
        }
        var answered = false
        val unresponsive = Runnable {
            if (answered || reader !== current) return@Runnable
            Log.w(TAG, "Page didn't answer after returning to the foreground")
            // Killing the renderer rebuilds through onRendererGone.
            if (!current.terminateRenderer()) rebuild("Reader: the page stopped responding; rebuilt the page view")
        }
        main.postDelayed(unresponsive, ALIVE_TIMEOUT_MS)
        current.evaluate("globalThis.yomuAlive?.()") { result ->
            answered = true
            main.removeCallbacks(unresponsive)
            if (reader !== current || closed) return@evaluate
            val state = result?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@evaluate
            if (state.optBoolean("shown") && !state.optBoolean("content")) {
                Log.w(TAG, "Page lost its chapter in the background; reopening it")
                current.goTo(target.toString())
            }
        }
    }

    /**
     * The current locator plus the text at the top of the screen (`text.before/highlight/after`,
     * as it stands in the book). The CFI already survives other screens and fonts here; the text
     * lets a synced device on an older version, reading with Readium, land on the same paragraph.
     */
    override suspend fun portableLocator(): String? = withContext(Dispatchers.Main.immediate) {
        val current = _currentLocator.value ?: return@withContext null
        val reader = reader ?: return@withContext current.locatorJson
        val result = withTimeoutOrNull(PORTABLE_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                reader.evaluate("globalThis.yomuPortable?.() ?? null") { continuation.resume(it) }
            }
        }
        val portable = result?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@withContext current.locatorJson
        val locator = runCatching { JSONObject(current.locatorJson) }.getOrNull() ?: return@withContext current.locatorJson
        if (book.indexOfHref(locator.optString("href")) != portable.optInt("index", -1)) return@withContext current.locatorJson
        val highlight = portable.optString("highlight")
        if (highlight.isEmpty()) return@withContext current.locatorJson
        locator.optJSONObject("locations")?.put("cfi", portable.optString("cfi"))
        locator.put(
            "text",
            JSONObject()
                .put("before", portable.optString("before"))
                .put("highlight", highlight)
                .put("after", portable.optString("after")),
        )
        locator.toString().also { if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "portable $it") }
    }

    // endregion

    // region Selection and highlights

    private fun onSelection(action: SelectionAction, selection: JSONObject) {
        val index = selection.optInt("index", -1)
        val href = book.readingOrder.getOrNull(index) ?: return
        val text = selection.optString("text").trim()
        if (text.isEmpty()) return
        val locations = JSONObject().put("cfi", selection.optString("cfi"))
        _currentLocator.value?.takeIf { it.href == href }?.chapterProgression?.let { locations.put("progression", it) }
        val locator = JSONObject()
            .put("href", href)
            .put("type", book.mediaTypes[index])
            .put("locations", locations)
            .put(
                "text",
                JSONObject()
                    .put("before", selection.optString("before"))
                    .put("highlight", text)
                    .put("after", selection.optString("after")),
            )
        val readerAction = when (action) {
            SelectionAction.Copy -> ReaderSelection.Action.Copy
            SelectionAction.Highlight -> ReaderSelection.Action.Highlight
            SelectionAction.LookUp -> ReaderSelection.Action.LookUp
            SelectionAction.SearchWeb -> ReaderSelection.Action.SearchWeb
            SelectionAction.ReadAloud -> ReaderSelection.Action.ReadAloud
            SelectionAction.ReadFromHere -> ReaderSelection.Action.ReadFromHere
            SelectionAction.Share -> ReaderSelection.Action.Share
            SelectionAction.SearchInBook -> ReaderSelection.Action.SearchInBook
            SelectionAction.CopyWithCitation -> ReaderSelection.Action.CopyWithCitation
        }
        val language = selection.optString("language").takeIf { it.isNotBlank() && it != "null" }
        _selections.tryEmit(ReaderSelection(readerAction, text, locator.toString(), language))
    }

    override fun applyHighlights(highlights: List<ReaderHighlight>) {
        this.highlights = highlights
        drawHighlights()
    }

    // Highlights carry a CFI; those made by a version that read with Readium carry only their text,
    // which the page finds when their chapter loads.
    private fun drawHighlights() {
        val reader = reader ?: return
        val list = JSONArray()
        for (highlight in highlights) {
            val locator = runCatching { JSONObject(highlight.locatorJson) }.getOrNull() ?: continue
            val entry = JSONObject()
                .put("id", highlight.id)
                .put("color", "#%06X".format(highlight.colorArgb and 0xFFFFFF))
                .put("style", highlight.style.key)
                .put("note", !highlight.note.isNullOrBlank())
            val cfi = locator.optJSONObject("locations")?.optString("cfi")?.takeIf { it.isNotEmpty() }
            val text = quotedText(locator)
            val index = book.indexOfHref(locator.optString("href"))
            when {
                cfi != null -> list.put(entry.put("cfi", cfi))
                text != null && index >= 0 -> list.put(entry.put("index", index).put("text", text))
            }
        }
        reader.setHighlights(list.toString())
    }

    // endregion

    // region Search

    private class ActiveSearch(val id: Int, val events: Channel<JSONObject>)

    private var searchIds = 0
    private var activeSearch: ActiveSearch? = null

    // The latest underlined hits, redrawn on a rebuilt page.
    private var searchHits: List<String> = emptyList()

    /**
     * The chapter files are scanned for the query first ([SearchText], a few chapters in parallel)
     * and the page opens only the chapters that can match: opening a document per chapter is what
     * made foliate's own search slow. Chapters go in growing blocks, so a common word stops after
     * the first few chapters and a rare one costs one pass over the book's text.
     */
    override suspend fun search(query: String): List<ReaderSearchResult> {
        val needle = SearchText.fold(query).trim()
        if (needle.isEmpty()) return emptyList()
        val started = SystemClock.elapsedRealtime()
        var scanMs = 0L
        var candidates = 0
        val results = ArrayList<ReaderSearchResult>()
        withContext(Dispatchers.IO) {
            ChapterScan(book.file, book.paths, needle).use { scan ->
                var next = 0
                var block = FIRST_SCAN_BLOCK
                while (next < book.paths.size && results.size < MAX_SEARCH_RESULTS) {
                    val end = minOf(next + block, book.paths.size)
                    val scanStarted = SystemClock.elapsedRealtime()
                    val sections = scan.matching(next until end)
                    scanMs += SystemClock.elapsedRealtime() - scanStarted
                    candidates += sections.size
                    next = end
                    block = minOf(block * 2, MAX_SCAN_BLOCK)
                    if (sections.isEmpty()) continue
                    val hits = withContext(Dispatchers.Main.immediate) {
                        searchPage(query, sections, MAX_SEARCH_RESULTS - results.size)
                    }
                    results += hits
                }
            }
        }
        if (Log.isLoggable(TAG, Log.DEBUG)) {
            Log.d(
                TAG,
                "search \"$query\": ${results.size} hits in ${SystemClock.elapsedRealtime() - started} ms " +
                    "(scan $scanMs ms, $candidates candidate chapters)",
            )
        }
        return results
    }

    /** Reads chapter files on [SCAN_WORKERS] threads, one zip handle each. */
    private class ChapterScan(file: File, private val paths: List<String>, private val needle: String) : java.io.Closeable {
        private val zips = List(SCAN_WORKERS) { ZipFile(file) }

        /** The chapters in [range] that may hold the needle, in order. */
        suspend fun matching(range: IntRange): List<Int> = coroutineScope {
            zips.mapIndexed { worker, zip ->
                async(Dispatchers.IO) {
                    val scratch = StringBuilder()
                    range.filter { (it - range.first) % SCAN_WORKERS == worker }.filter {
                        ensureActive()
                        SearchText.chapterMayContain(zip, paths[it], needle, scratch)
                    }
                }
            }.awaitAll().flatten().sorted()
        }

        override fun close() = zips.forEach { runCatching { it.close() } }
    }

    private suspend fun searchPage(query: String, sections: List<Int>, limit: Int): List<ReaderSearchResult> {
        val reader = reader ?: return emptyList()
        activeSearch?.events?.close()
        val search = ActiveSearch(++searchIds, Channel(Channel.UNLIMITED))
        activeSearch = search
        val results = ArrayList<ReaderSearchResult>()
        var done = false
        try {
            reader.search(
                JSONObject()
                    .put("id", search.id)
                    .put("query", query)
                    .put("sections", JSONArray(sections))
                    .put("limit", limit)
                    .toString(),
            )
            for (event in search.events) {
                val hits = event.optJSONArray("hits")
                if (hits == null) {
                    done = true
                    break
                }
                for (i in 0 until hits.length()) searchResult(hits.getJSONObject(i))?.let(results::add)
                if (results.size >= limit) break
            }
        } finally {
            if (activeSearch === search) activeSearch = null
            if (!done) this.reader?.cancelSearch()
        }
        return results.take(limit)
    }

    private fun onSearchEvent(name: String, event: JSONObject) {
        val search = activeSearch?.takeIf { it.id == event.optInt("id") } ?: return
        search.events.trySend(if (name == "search-done") JSONObject() else event)
    }

    private fun searchResult(hit: JSONObject): ReaderSearchResult? {
        val index = hit.optInt("index", -1)
        val href = book.readingOrder.getOrNull(index) ?: return null
        val cfi = hit.optString("cfi").takeIf { it.isNotEmpty() } ?: return null
        val title = hit.optString("title").takeIf { it.isNotEmpty() && it != "null" }
        val before = hit.optString("before")
        val match = hit.optString("match")
        val after = hit.optString("after")
        val locator = JSONObject()
            .put("href", href)
            .put("type", book.mediaTypes[index])
            .apply { title?.let { put("title", it) } }
            .put("locations", JSONObject().put("progression", hit.optDouble("progression", 0.0)).put("cfi", cfi))
            .put("text", JSONObject().put("before", before).put("highlight", match).put("after", after))
        return ReaderSearchResult(locatorJson = locator.toString(), before = before, match = match, after = after, chapterTitle = title)
    }

    override fun applySearchDecorations(results: List<ReaderSearchResult>) {
        searchHits = results.mapNotNull { result ->
            runCatching { JSONObject(result.locatorJson).optJSONObject("locations")?.optString("cfi") }.getOrNull()?.takeIf { it.isNotEmpty() }
        }
        drawSearchHits()
    }

    override fun clearSearch() {
        activeSearch?.events?.close()
        reader?.cancelSearch()
        searchHits = emptyList()
        drawSearchHits()
    }

    private fun drawSearchHits() {
        if (_renderState.value !is ReaderRenderState.Ready) return
        reader?.setSearchHits(JSONArray(searchHits).toString())
    }

    // endregion

    override fun close() {
        activeSearch?.events?.close()
        closed = true
        fontWatch.cancel()
        unhost()
        reader?.close()
        reader = null
        readerActivity = null
    }

    private fun Context.findActivity(): Activity? {
        var context = this
        while (context is ContextWrapper) {
            if (context is Activity) return context
            context = context.baseContext
        }
        return null
    }

    private companion object {
        const val TAG = "FoliateSession"
        const val HOST_TAG = "foliate-reader"

        const val MAX_SEARCH_RESULTS = 150
        const val FIRST_SCAN_BLOCK = 32
        const val MAX_SCAN_BLOCK = 256
        const val SCAN_WORKERS = 4

        // How long a page may take to answer before it's taken for hung (it normally takes ms).
        const val ALIVE_TIMEOUT_MS = 4_000L
        const val PORTABLE_TIMEOUT_MS = 1_000L
    }
}
