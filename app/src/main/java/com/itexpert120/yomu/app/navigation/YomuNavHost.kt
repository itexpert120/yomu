package com.itexpert120.yomu.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import com.itexpert120.yomu.app.AppViewModel
import com.itexpert120.yomu.app.ExternalOpenViewModel
import com.itexpert120.yomu.app.shortcuts.AppShortcut
import com.itexpert120.yomu.core.designsystem.LocalFloatingTabsClearance
import com.itexpert120.yomu.core.designsystem.LocalYomuBookOpening
import com.itexpert120.yomu.core.designsystem.LocalYomuWidthMove
import com.itexpert120.yomu.core.designsystem.YomuBookOpening
import com.itexpert120.yomu.core.designsystem.YomuFloatingPanelMargin
import com.itexpert120.yomu.core.designsystem.YomuMotion
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuWidthMove
import com.itexpert120.yomu.core.designsystem.backShade
import com.itexpert120.yomu.core.designsystem.returnByBack
import com.itexpert120.yomu.core.reader.ReaderOpenTrace
import com.itexpert120.yomu.core.reader.ReaderRenderState
import com.itexpert120.yomu.feature.about.AboutRoute
import com.itexpert120.yomu.feature.bookdetails.BookDetailsRoute
import com.itexpert120.yomu.feature.bookdetails.bookPaneWidth
import com.itexpert120.yomu.feature.dictionaries.DictionariesRoute
import com.itexpert120.yomu.feature.library.HomeRoute
import com.itexpert120.yomu.feature.library.LibraryEntryAction
import com.itexpert120.yomu.feature.library.LibraryRoute
import com.itexpert120.yomu.feature.library.LibrarySheetsRoute
import com.itexpert120.yomu.feature.library.LibraryViewModel
import com.itexpert120.yomu.feature.reader.FontLibraryRoute
import com.itexpert120.yomu.feature.reader.ReaderDefaultsRoute
import com.itexpert120.yomu.feature.reader.ReaderRoute
import com.itexpert120.yomu.feature.reader.ReaderViewModel
import com.itexpert120.yomu.feature.reader.pageColors
import com.itexpert120.yomu.feature.settings.SettingsRoute
import com.itexpert120.yomu.feature.stats.StatsRoute
import com.itexpert120.yomu.feature.sync.SyncRoute
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun YomuNavHost(
    appViewModel: AppViewModel,
    externalOpenViewModel: ExternalOpenViewModel,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    // The covers on screen, one of which moves to the page when its book is opened.
    val bookOpening = remember { YomuBookOpening() }

    // A Resume/chapter tap can arrive twice while Navigation is moving the current entry out. The
    // lifecycle check makes the first navigation win without queuing duplicate reader destinations.
    fun navigateToReader(destination: Reader, reason: String) {
        val entry = navController.currentBackStackEntry
        if (entry?.lifecycle?.currentState != Lifecycle.State.RESUMED) return
        ReaderOpenTrace.mark("reader.tap.$reason")
        bookOpening.prepare(destination.bookId)
        navController.navigate(destination)
    }

    // An EPUB opened from outside the app (file manager / share) is imported off-screen, then we
    // jump straight into the reader for the resolved book (an existing entry on a duplicate).
    val pendingBooks by externalOpenViewModel.pendingBooks.collectAsStateWithLifecycle()
    val navigationEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(pendingBooks, navigationEntry) {
        val bookId = pendingBooks.firstOrNull() ?: return@LaunchedEffect
        val entry = navigationEntry ?: return@LaunchedEffect
        entry.lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        if (navController.currentBackStackEntry === entry) {
            // Already reading it (say, the launcher's Continue while its reader is open): stay.
            val reading = entry.destination.hasRoute<Reader>() && entry.toRoute<Reader>().bookId == bookId
            // A reader anywhere below (say, under the font library it opened) counts too.
            val inReader = runCatching { navController.getBackStackEntry<Reader>() }.isSuccess
            if (inReader && !reading) {
                // Another book's reader: close it first, and open this book once the screen under it
                // has settled (this effect runs again then, the request still pending). One reader at
                // a time: opened over or in place of another, the new page could hang unshown.
                navController.popBackStack<Reader>(inclusive = true)
                return@LaunchedEffect
            }
            if (!reading) navigateToReader(Reader(bookId), "external")
            externalOpenViewModel.acknowledgeOpen(bookId)
        }
    }

    // A launcher quick action (Search library, Import books, Statistics) acts on the top-level
    // screens: what is open over them closes first, then the shell takes it (homeShortcut).
    val shortcut by externalOpenViewModel.shortcut.collectAsStateWithLifecycle()
    var homeShortcut by remember { mutableStateOf<AppShortcut?>(null) }
    LaunchedEffect(shortcut, navigationEntry) {
        val request = shortcut ?: return@LaunchedEffect
        val entry = navigationEntry ?: return@LaunchedEffect
        entry.lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED }
        if (navController.currentBackStackEntry !== entry) return@LaunchedEffect
        if (!entry.destination.hasRoute<Home>()) {
            // Runs again once Home is on top.
            navController.popBackStack<Home>(inclusive = false)
            return@LaunchedEffect
        }
        homeShortcut = request
        externalOpenViewModel.consumeShortcut()
    }

    val transitions = rememberYomuScreenTransitions()
    val motionEnabled = transitions.motionEnabled
    val layoutDirection = transitions.layoutDirection

    val backMotion = remember { BackMotion() }
    TrackBackMotion(backMotion, navController)

    // How far a book pane beside the library is open; the library narrows with it.
    val bookPane = remember { BookPaneSpace() }

    // A reader opening from the library keeps the library drawn under it until it has arrived.
    val readerEntrance = remember { ReaderEntranceSpace() }
    val captureScope = rememberCoroutineScope()

    // A book opens as a page, or as a pane beside the library. With a book pane already open,
    // another book swaps into it in place instead of stacking a second one.
    fun openDetails(bookId: String) {
        val top = navController.currentBackStackEntry ?: return
        if (top.destination.hasRoute<BookDetails>()) {
            if (top.toRoute<BookDetails>().bookId == bookId) return
            navController.navigate(BookDetails(bookId)) { popUpTo<BookDetails> { inclusive = true } }
        } else {
            navController.navigate(BookDetails(bookId))
        }
    }

    // Every in-app back (a back button, a book pane's close, the library beside a book
    // pane): it pops now, or — while the page is still opening — as soon as it has settled, so a
    // back is never dropped. Repeats are ignored.
    val pendingPops = remember { mutableSetOf<String>() }
    fun popWhenSettled(entry: NavBackStackEntry) {
        if (navController.currentBackStackEntry !== entry) return
        if (entry.lifecycle.currentState == Lifecycle.State.RESUMED) {
            navController.popBackStack()
            return
        }
        if (!pendingPops.add(entry.id)) return
        captureScope.launch {
            try {
                val state = entry.lifecycle.currentStateFlow.first { it == Lifecycle.State.RESUMED || it == Lifecycle.State.DESTROYED }
                if (state == Lifecycle.State.RESUMED && navController.currentBackStackEntry === entry) navController.popBackStack()
            } finally {
                pendingPops.remove(entry.id)
            }
        }
    }

    // A window with room for both shows a book as a pane beside the library; elsewhere it is a page.
    val bookIsPane = bookPaneInWindow()

    // Opening the reader from Home or from a book plays the book opening (ReaderEntranceFrame)
    // instead of the push.
    fun opensFromCover(from: NavDestination?, to: NavDestination): Boolean = opensFromCover(
        toReader = to.hasRoute<Reader>(),
        fromLibrary = from?.hasRoute<Home>() == true,
        fromBook = from?.hasRoute<BookDetails>() == true,
    )

    // The library (Home: the top-level shell with its tabs, bar or rail) is composed once, under the
    // NavHost, for the life of the app: Home is an empty page that only lets it show through. So the
    // library is never torn down while a book is open, and comes back exactly as it was — no
    // recreation work, no unsettled first frame — and a book pane can sit beside it, live.
    CompositionLocalProvider(LocalYomuBookOpening provides bookOpening) {
        Box(modifier) {
            NavHost(
                navController = navController,
                startDestination = Home,
                modifier = Modifier.fillMaxSize().zIndex(1f),
                enterTransition = {
                    // A book pane slides in beside the library (BookPaneFrame moves it); everything else pushes.
                    when {
                        // Another book swapped into an open pane: the content crossfades in place.
                        targetState.destination.hasRoute<BookDetails>() && initialState.destination.hasRoute<BookDetails>() -> {
                            backMotion.paneEnter = false
                            if (motionEnabled && initialState.id != targetState.id) fadeIn(YomuMotion.scheme.defaultEffectsSpec()) else EnterTransition.None
                        }

                        bookIsPane && targetState.destination.hasRoute<BookDetails>() -> {
                            backMotion.paneEnter = initialState.id != targetState.id
                            EnterTransition.None
                        }

                        // ReaderEntranceFrame draws the book opening; with animations off it is a crossfade.
                        initialState.id != targetState.id && opensFromCover(initialState.destination, targetState.destination) ->
                            if (motionEnabled) EnterTransition.None else fadeIn(tween(ResumeCrossfadeMillis))

                        else -> transitions.pushEnter(this)
                    }
                },
                exitTransition = {
                    backMotion.forward(changesEntry = initialState.id != targetState.id)
                    when {
                        targetState.destination.hasRoute<BookDetails>() && initialState.destination.hasRoute<BookDetails>() ->
                            if (motionEnabled && initialState.id != targetState.id) fadeOut(YomuMotion.scheme.fastEffectsSpec()) else ExitTransition.None

                        // The library holds still beside an opening book; only the pane moves.
                        bookIsPane && targetState.destination.hasRoute<BookDetails>() && initialState.id != targetState.id && motionEnabled ->
                            ExitTransition.KeepUntilTransitionsFinished

                        // The page underneath stays until the opening book has covered it.
                        initialState.id != targetState.id && opensFromCover(initialState.destination, targetState.destination) ->
                            ExitTransition.KeepUntilTransitionsFinished

                        else -> transitions.pushExit(this)
                    }
                },
                // Every back is one motion (BackPreviewFrame; a book pane's in BookPaneFrame): the leaving
                // page is kept until it has played.
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { backPopExit(backMotion, motionEnabled, layoutDirection) },
                predictivePopEnterTransition = { EnterTransition.None },
                predictivePopExitTransition = { swipeEdge -> backPredictivePopExit(backMotion, swipeEdge, motionEnabled) },
            ) {
                // The library shows through (LibraryLayer, below).
                composable<Home> { Box(Modifier.fillMaxSize()) }
                composable<BookDetails> { entry ->
                    BackPreviewFrame(backMotion, slides = !bookIsPane) {
                        BookPaneFrame(motion = backMotion, pane = bookPane) { libraryBeside, showing ->
                            val args = entry.toRoute<BookDetails>()
                            BookDetailsRoute(
                                onBack = { popWhenSettled(entry) },
                                onRead = { navigateToReader(Reader(args.bookId), "details-resume") },
                                onOpenChapter = { locator ->
                                    navigateToReader(Reader(args.bookId, locator), "chapter")
                                },
                                libraryBeside = libraryBeside,
                                showing = showing,
                            )
                        }
                    }
                }
                composable<ReaderDefaults> { entry ->
                    BackPreviewFrame(backMotion) {
                        ReaderDefaultsRoute(
                            onBack = { popWhenSettled(entry) },
                            onOpenFontLibrary = { navController.navigate(FontLibrary) },
                        )
                    }
                }
                composable<FontLibrary> { entry ->
                    BackPreviewFrame(backMotion) {
                        FontLibraryRoute(onBack = { popWhenSettled(entry) })
                    }
                }
                composable<Dictionaries> { entry ->
                    BackPreviewFrame(backMotion) {
                        DictionariesRoute(onBack = { popWhenSettled(entry) })
                    }
                }
                composable<About> { entry ->
                    BackPreviewFrame(backMotion) {
                        AboutRoute(onBack = { popWhenSettled(entry) })
                    }
                }
                composable<Settings> { entry ->
                    BackPreviewFrame(backMotion) {
                        SettingsRoute(
                            appViewModel = appViewModel,
                            onBack = { popWhenSettled(entry) },
                            onOpenFontLibrary = { navController.navigate(FontLibrary) },
                            onOpenDictionaries = { navController.navigate(Dictionaries) },
                            onOpenAbout = { navController.navigate(About) },
                            onOpenReaderDefaults = { navController.navigate(ReaderDefaults) },
                            onOpenSync = { navController.navigate(Sync) },
                        )
                    }
                }
                composable<Sync> { entry ->
                    BackPreviewFrame(backMotion) {
                        SyncRoute(onBack = { popWhenSettled(entry) })
                    }
                }
                composable<Reader> { entry ->
                    // Where this reader was opened from, and the cover it opens from, taken at its first frame.
                    val opens = remember { opensFromCover(navController.previousBackStackEntry?.destination, entry.destination) }
                    val flight = remember { bookOpening.take(entry.toRoute<Reader>().bookId).takeIf { opens } }
                    // The same ViewModel ReaderRoute uses (this entry owns it): its first page is laid out.
                    val reader: ReaderViewModel = hiltViewModel()
                    val pageReady = remember(reader) {
                        reader.state.map { it.experience.failed || (it.experience.renderState is ReaderRenderState.Ready && !it.experience.loading) }
                    }
                    val pageColor by remember(reader) {
                        reader.state.map { state -> state.experience.takeIf { it.settingsLoaded }?.settings?.pageColors()?.desk }.distinctUntilChanged()
                    }.collectAsStateWithLifecycle(null)
                    BackPreviewFrame(backMotion) {
                        ReaderEntranceFrame(
                            opens = opens,
                            flight = flight,
                            opening = bookOpening,
                            pageReady = pageReady,
                            pageColor = pageColor,
                            space = readerEntrance,
                        ) {
                            ReaderRoute(
                                onBack = { popWhenSettled(entry) },
                                onOpenFontLibrary = { navController.navigate(FontLibrary) },
                                onOpenDictionaries = { navController.navigate(Dictionaries) },
                            )
                        }
                    }
                }
            }
            // Composed after the NavHost (its graph is set by then, and the library's back handlers keep
            // their place after the NavHost's), drawn beneath it.
            LibraryLayer(navController, bookPane, readerEntrance, backMotion) {
                TopLevelNavigationShell(
                    appViewModel = appViewModel,
                    onOpenReader = ::navigateToReader,
                    onOpenDetails = ::openDetails,
                    onOpenFontLibrary = { navController.navigate(FontLibrary) },
                    onOpenAbout = { navController.navigate(About) },
                    onOpenReaderDefaults = { navController.navigate(ReaderDefaults) },
                    onOpenSync = { navController.navigate(Sync) },
                    onOpenSettings = { navController.navigate(Settings) },
                    // A tab switch beside an open book pane closes the pane as the tab changes.
                    onLeaveLibrary = {
                        navController.currentBackStackEntry?.takeIf { it.destination.hasRoute<BookDetails>() }?.let(::popWhenSettled)
                    },
                    shortcut = homeShortcut,
                    onShortcutShown = { homeShortcut = null },
                )
            }
        }
    }
}

/**
 * The library, kept composed under the root NavHost for the life of the app, in the Home entry's
 * owners (its ViewModels, lifecycle and saved state are Home's, as when it was Home's page).
 *
 * - It is drawn while Home or a book is on screen (and during moves to and from them); under any
 *   other page it is only kept, not drawn, and is hidden from accessibility.
 * - Its back handling (search, selection, the tab host) is live only while Home is on top.
 * - Beside a book pane its column narrows by the pane's open share, laid out each frame of the
 *   pane's move, so the grid reflows with it (its items animate to their new places).
 */
@Composable
private fun LibraryLayer(
    navController: NavHostController,
    pane: BookPaneSpace,
    readerEntrance: ReaderEntranceSpace,
    backMotion: BackMotion,
    content: @Composable () -> Unit,
) {
    val current by navController.currentBackStackEntryAsState()
    val visible by navController.visibleEntries.collectAsStateWithLifecycle()
    val home = remember(current) { runCatching { navController.getBackStackEntry<Home>() }.getOrNull() } ?: return
    val top = current?.destination
    val homeOnTop = top?.hasRoute<Home>() == true
    // A back from a page straight over Home uncovers it from the gesture's first frame (Navigation
    // only lists Home among the visible entries once the pop has happened).
    // Once let go Home is on top itself, and still has to come to rest.
    val backToHome = backMotion.backInProgress && (homeOnTop || navController.previousBackStackEntry?.destination?.hasRoute<Home>() == true)
    val shown = backToHome ||
        readerEntrance.libraryUnder ||
        visible.any { it.destination.hasRoute<Home>() || (pane.openness != null && it.destination.hasRoute<BookDetails>()) }
    val besidePane = top?.hasRoute<BookDetails>() == true && pane.openness != null
    val back = rememberNavigationEventDispatcherOwner(enabled = homeOnTop)
    val density = LocalDensity.current
    // The library's lifecycle is its own, not the Home entry's (which Navigation stops whenever a
    // book is on top): it follows the host's while the library is on screen, also beside a book
    // pane, so it keeps collecting, its tabs keep switching and what it shows stays current, and drops to CREATED while another page covers it.
    val host = LocalLifecycleOwner.current
    val hostState by host.lifecycle.currentStateFlow.collectAsState()
    val lifecycle = remember { LibraryLifecycleOwner() }
    val target = (if (shown) hostState else minOf(hostState, Lifecycle.State.CREATED)).coerceAtLeast(Lifecycle.State.CREATED)
    SideEffect { lifecycle.moveTo(target) }
    DisposableEffect(lifecycle) { onDispose { lifecycle.moveTo(Lifecycle.State.DESTROYED) } }
    CompositionLocalProvider(
        LocalViewModelStoreOwner provides home,
        LocalLifecycleOwner provides lifecycle,
        LocalSavedStateRegistryOwner provides home,
        LocalNavigationEventDispatcherOwner provides back,
    ) {
        // The page's colour shows around the floating pane.
        val desk = YomuTheme.stack.desk
        val dark = YomuTheme.stack.isDark
        val towardStart = LocalLayoutDirection.current == LayoutDirection.Rtl

        // A page over the library going back to it: the library comes to rest under it. Beside a
        // pane it holds still.
        fun swap(): BackSwap? = if (backToHome && pane.openness == null) backMotion.swap() else null
        BackStatusIcons(backMotion, returning = backToHome && pane.openness == null) { desk }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (shown) drawRect(desk)
                    drawContent()
                    swap()?.let { drawRect(Color.Black.copy(alpha = backShade(it.pull, it.gone, dark))) }
                }
                .graphicsLayer { swap()?.let { returnByBack(it.pull, it.gone) } },
        ) {
            // Beside a pane the library ends where the pane begins. Its visible edge is a clip that follows the pane's edge every frame (a back
            // gesture scrubbing it 1:1); nothing in it changes size, and with its gutter and cell size
            // held (LibraryScreen, yomuSteadyAdaptiveCells) a relayout only changes how many covers
            // fit in a row — the covers in view keep their places.
            val roomPx = with(density) { (bookPaneWidth(maxWidth) + YomuFloatingPanelMargin).toPx() }
            val fullPx = constraints.maxWidth
            val laidOut = remember { IntArray(1) }
            val moving by remember(pane) { derivedStateOf { pane.openness != null && pane.moving() } }
            val widthMove = remember(fullPx) { YomuWidthMove { (fullPx - laidOut[0]).coerceAtLeast(0) } }

            // Always from the library's full width (px), never from the node's own (already
            // narrowed) size, or the pane's room would be taken off twice.
            fun edge(): Int = libraryVisibleEdge(fullPx, roomPx, pane.openness?.invoke() ?: 0f)
            // While the pane moves, how far the visible end stands inside the (full) layout: what an
            // end-aligned element shifts by to ride the moving edge (yomuFollowVisibleEnd).
            widthMove.roomPx = roomPx
            widthMove.endShift = { if (moving) (laidOut[0] - edge()).coerceAtLeast(0).toFloat() else 0f }
            Box(
                Modifier
                    .fillMaxSize()
                    .layout { measurable, constraints ->
                        val full = constraints.maxWidth
                        // While the pane moves the library is laid out at its full width (the wider of
                        // the move's two ends): opening, it keeps that layout under the incoming pane
                        // until it settles narrow; closing — from when a back is let go, never while
                        // the finger only pulls the pane — it is wide at once, the extra columns arriving under the pane, so the clip
                        // edge uncovers sheet and covers as the pane leaves, never desk. The pane is
                        // never read while it moves, so the move itself never re-lays out the library.
                        val width = if (moving) full else edge().coerceAtMost(full)
                        if (width != laidOut[0]) widthMove.generation++
                        laidOut[0] = width
                        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
                        layout(full, placeable.height) { placeable.placeRelative(0, 0) }
                    }
                    // At rest the library is laid out to exactly the room beside the pane: no clip.
                    // Moving, it is laid out at full width and seen up to the pane's edge. The clip is
                    // the layer's, so a frame of the move only sets it; nothing in the library is drawn again.
                    .graphicsLayer {
                        clip = moving
                        shape = if (moving) VisibleStart(edge().toFloat()) else RectangleShape
                    }
                    .drawWithContent { if (shown) drawContent() }
                    .then(if (shown && (homeOnTop || besidePane)) Modifier else Modifier.clearAndSetSemantics { }),
            ) {
                CompositionLocalProvider(LocalYomuWidthMove provides widthMove) { content() }
            }
        }
    }
}

/** The first [width] px of a layer, from its start edge. */
private data class VisibleStart(private val width: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rectangle(
        if (layoutDirection == LayoutDirection.Rtl) Rect(size.width - width, 0f, size.width, size.height) else Rect(0f, 0f, width, size.height),
    )
}

/** The library layer's lifecycle (see [LibraryLayer]). */
private class LibraryLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    fun moveTo(state: Lifecycle.State) {
        if (registry.currentState != Lifecycle.State.DESTROYED) registry.currentState = state
    }
}

@Composable
private fun TopLevelNavigationShell(
    appViewModel: AppViewModel,
    onOpenReader: (Reader, String) -> Unit,
    onOpenDetails: (String) -> Unit,
    onOpenFontLibrary: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenReaderDefaults: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onLeaveLibrary: () -> Unit,
    shortcut: AppShortcut? = null,
    onShortcutShown: () -> Unit = {},
) {
    var selected by rememberSaveable { mutableStateOf(YomuTopLevelDestination.Home) }
    // Home and the library are two views of the same books: one ViewModel, in this entry.
    val library: LibraryViewModel = hiltViewModel()
    val libraryState by library.state.collectAsStateWithLifecycle()
    fun select(destination: YomuTopLevelDestination) {
        if (destination == selected) {
            if (destination == YomuTopLevelDestination.Library) library.onLibraryBack()
            return
        }
        selected = destination
        onLeaveLibrary()
    }

    // A launcher quick action: Statistics is its tab; search opens over any tab; import is the library's.
    LaunchedEffect(shortcut) {
        when (shortcut) {
            AppShortcut.Statistics -> {
                select(YomuTopLevelDestination.Statistics)
                onShortcutShown()
            }

            AppShortcut.SearchLibrary -> {
                library.onExitSelection()
                library.onOpenSearch()
                onShortcutShown()
            }

            AppShortcut.ImportBooks ->
                if (selected != YomuTopLevelDestination.Library) select(YomuTopLevelDestination.Library)

            is AppShortcut.Continue, null -> Unit
        }
    }
    val libraryAction = when (shortcut) {
        AppShortcut.ImportBooks -> LibraryEntryAction.Import
        else -> null
    }

    var librarySelecting by remember { mutableStateOf(false) }

    // Home's headings open a collection in the library.
    fun openShelf(key: String) {
        library.onOpenShelf(key)
        if (selected != YomuTopLevelDestination.Library) select(YomuTopLevelDestination.Library)
    }
    val motion = remember { TabMotion(selected.ordinal) }
    YomuTopLevelNavigation(
        selected = selected,
        onSelected = ::select,
        onOpenSettings = onOpenSettings,
        onSearch = library::onOpenSearch,
        motion = motion,
        barVisible = !librarySelecting,
    ) { hostModifier ->
        TopLevelTabs(
            selected = selected,
            onSelectedChange = { selected = it },
            modifier = hostModifier,
            motion = motion.takeIf { LocalFloatingTabsClearance.current != null },
        ) { tab ->
            when (tab) {
                YomuTopLevelDestination.Home -> HomeRoute(
                    viewModel = library,
                    onOpenReader = { bookId -> onOpenReader(Reader(bookId), "resume") },
                    onOpenDetails = onOpenDetails,
                    onOpenShelf = ::openShelf,
                    onHaveSyncWords = onOpenSync,
                    onOpenSettings = onOpenSettings,
                )

                YomuTopLevelDestination.Library -> LibraryRoute(
                    viewModel = library,
                    onOpenDetails = onOpenDetails,
                    onSelectionModeChange = { librarySelecting = it },
                    onHaveSyncWords = onOpenSync,
                    entryAction = libraryAction,
                    onEntryActionHandled = onShortcutShown,
                )

                YomuTopLevelDestination.Statistics -> StatsRoute(
                    onOpenLibrary = { select(YomuTopLevelDestination.Library) },
                    onOpenBook = onOpenDetails,
                )
            }
        }
    }
    LibrarySheetsRoute(library, onOpenDetails)
}

/** With animations off the book opening is a short crossfade into the reader. */
private const val ResumeCrossfadeMillis = 150
