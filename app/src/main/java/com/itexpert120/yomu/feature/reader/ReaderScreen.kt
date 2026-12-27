package com.itexpert120.yomu.feature.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.OnApplyWindowInsetsListener
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import coil3.compose.AsyncImage
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBookCoverAspectRatio
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonEmphasis
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuOpeningCoverWidth
import com.itexpert120.yomu.core.model.ReaderLayout
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.reader.ReaderNavigator
import com.itexpert120.yomu.core.reader.ReaderRenderState
import com.itexpert120.yomu.feature.annotations.AnnotationTransferAction
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

// Intentionally colours the system bars to the reading theme via the (now-deprecated) window
// setters — the only way to keep the bars seamless with the page without a system scrim.
@Suppress("DEPRECATION")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(
    state: ReaderUiState,
    onAction: (ReaderAction) -> Unit,
) {
    // One notice at a time, in priority order. Each stays composed (with a null value) so it can
    // play its exit instead of being cut when another branch takes over.
    val settingsError = state.experience.settingsError
    val annotationError = state.experience.annotationError.takeIf { settingsError == null }
    SaveFailureNotice(settingsError?.let { "Settings not saved" }) { onAction(ReaderAction.RetrySettings) }
    SaveFailureNotice(annotationError?.let { "Highlight not saved" }) { onAction(ReaderAction.RetryAnnotations) }
    val undo = state.experience.undo.takeIf { settingsError == null && annotationError == null }
    AnnotationUndoNotice(
        undo = undo,
        onUndo = { onAction(ReaderAction.UndoDelete(it)) },
        onTimeout = { onAction(ReaderAction.DismissUndo(it)) },
    )
    val transferNotice = state.annotationTransfer.notice.takeIf { settingsError == null && annotationError == null && undo == null }
    AnnotationTransferNotice(
        notice = transferNotice,
        onTimeout = { onAction(ReaderAction.Annotations(AnnotationTransferAction.DismissNotice(it))) },
    )
    val quiet = settingsError == null && annotationError == null && undo == null && transferNotice == null
    val jumpBack = state.experience.jumpBack.takeIf { quiet }
    ReaderJumpBackNotice(
        label = jumpBack,
        onClick = { onAction(ReaderAction.JumpBack) },
        onDismiss = { onAction(ReaderAction.DismissJumpBack) },
    )
    val syncOffer = state.experience.syncOffer.takeIf { quiet && jumpBack == null }
    SyncOfferNotice(
        offer = syncOffer,
        pageCount = state.experience.pageCount,
        onJump = { onAction(ReaderAction.AcceptSyncOffer) },
        onDismiss = { onAction(ReaderAction.DismissSyncOffer) },
    )
    // A notice takes the page number's place in the bottom margin.
    val noticeShown = !quiet || jumpBack != null || syncOffer != null
    val view = LocalView.current
    val reading = state.experience
    val readyMarker = (reading.renderState as? ReaderRenderState.Ready)?.takeUnless { reading.loading }
    val navigator: ReaderNavigator? = reading.navigator
    // Brightness / extra-dim slider values. The drag values change every frame, so they are read only
    // in effects and the draw phase — a drag never recomposes the screen. The committed values bridge
    // the gap between release and the settings write-back so the sheet doesn't snap back meanwhile.
    var brightnessDrag by remember { mutableStateOf<Float?>(null) }
    var dimDrag by remember { mutableStateOf<Float?>(null) }
    var brightnessCommitted by remember { mutableStateOf<Float?>(null) }
    var dimCommitted by remember { mutableStateOf<Float?>(null) }
    val currentSettings by rememberUpdatedState(reading.settings)

    // Keep the display awake while reading, per the user's setting; released when leaving the reader.
    DisposableEffect(reading.settings.keepScreenOn) {
        val previous = view.keepScreenOn
        view.keepScreenOn = reading.settings.keepScreenOn
        onDispose { view.keepScreenOn = previous }
    }

    // The system bars show while the reader menu is up, so one back gesture (or the status bar) leaves
    // the reader instead of the first swipe only revealing hidden bars. Otherwise reading is full-screen.
    val systemBarsShown = state.chrome.controlsVisible
    val currentSystemBarsShown by rememberUpdatedState(systemBarsShown)
    // Navigation holds the window takeover back until the reader's entrance has settled, so the
    // page it opened over never relayouts (bars hiding) while it is still on screen.
    val windowReady = LocalReaderWindowReady.current
    // Hide both system bars for full-screen reading. Android re-shows the bars whenever the window
    // loses and regains focus (returning from background, multi-window, etc.), so this must be
    // re-applied on every ON_RESUME — not just once. A one-shot effect here is why content used to
    // reappear below the status bar after the app came back from the background.
    DisposableEffect(view, windowReady) {
        if (!windowReady) return@DisposableEffect onDispose { }
        val window = view.context.findActivity()?.window
        val restoreWindow = window?.let { captureReaderWindow(it, view) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window?.isStatusBarContrastEnforced = false
            window?.isNavigationBarContrastEnforced = false
        }
        fun hideSystemBars() {
            window ?: return
            if (currentSystemBarsShown) showReaderSystemBars(window, view) else hideReaderSystemBars(window, view)
        }
        val lifecycle = (view.context.findActivity() as? LifecycleOwner)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) hideSystemBars()
        }
        lifecycle?.addObserver(observer)
        // ON_RESUME/focus-regain fire too late: Android shows the bars as a "courtesy" the moment the
        // window regains focus (unlock, return from launcher/recents), and by the time either callback
        // runs the system has already animated them in — re-hiding from there just produces a brief
        // visible flash before hideSystemBars() catches up. Listen for the inset-visibility change
        // itself instead: it fires the instant the system shows the bars, so we can re-hide immediately.
        // Returning the incoming value lets the normal ViewGroup dispatch continue. Calling
        // ViewCompat.onApplyWindowInsets on this same decorated view from inside its listener would
        // recursively invoke the listener.
        val decorView = window?.decorView
        val insetsListener = OnApplyWindowInsetsListener { _, insets ->
            if (insets.isVisible(WindowInsetsCompat.Type.systemBars()) && !currentSystemBarsShown) hideSystemBars()
            insets
        }
        decorView?.let { ViewCompat.setOnApplyWindowInsetsListener(it, insetsListener) }
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) hideSystemBars()
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        hideSystemBars()
        onDispose {
            lifecycle?.removeObserver(observer)
            view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
            decorView?.let { ViewCompat.setOnApplyWindowInsetsListener(it, null) }
            restoreWindow?.invoke()
        }
    }
    LaunchedEffect(systemBarsShown, windowReady) {
        if (!windowReady) return@LaunchedEffect
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        if (systemBarsShown) showReaderSystemBars(window, view) else hideReaderSystemBars(window, view)
    }
    // Colour the system bars to the reading background so the status area matches the page on every
    // Android version (on API 35+ the bar is transparent and the chrome backdrop shows through).
    LaunchedEffect(reading.settings.backgroundArgb, reading.settings.isLightBackground, windowReady) {
        if (!windowReady) return@LaunchedEffect
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        val barColor = Color(reading.settings.backgroundArgb).toArgb()
        window.statusBarColor = barColor
        window.navigationBarColor = barColor
        controller.isAppearanceLightStatusBars = reading.settings.isLightBackground
        controller.isAppearanceLightNavigationBars = reading.settings.isLightBackground
    }
    LaunchedEffect(
        reading.settings.useSystemBrightness,
        reading.settings.brightness,
        brightnessCommitted,
    ) {
        val committed = brightnessCommitted
        if (reading.settings.useSystemBrightness) {
            brightnessCommitted = null
        } else if (committed != null && kotlin.math.abs(committed - reading.settings.brightness) < 0.001f) {
            brightnessCommitted = null
        }
    }

    LaunchedEffect(reading.settings.dimLevel, dimCommitted) {
        val committed = dimCommitted
        if (committed != null && kotlin.math.abs(committed - reading.settings.dimLevel) < 0.001f) {
            dimCommitted = null
        }
    }

    val sheetSettings = remember(reading.settings, brightnessCommitted, dimCommitted) {
        if (brightnessCommitted == null && dimCommitted == null) {
            reading.settings
        } else {
            reading.settings.copy(
                brightness = brightnessCommitted ?: reading.settings.brightness,
                dimLevel = (dimCommitted ?: reading.settings.dimLevel).coerceIn(0f, 1f),
            )
        }
    }

    // Drive the window screen brightness: defer to the system level, or pin it to the reader setting.
    // Collected from snapshot state so a slider drag updates the window without recomposing.
    LaunchedEffect(view) {
        val window = view.context.findActivity()?.window ?: return@LaunchedEffect
        snapshotFlow {
            val settings = currentSettings
            if (settings.useSystemBrightness) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                (brightnessDrag ?: brightnessCommitted ?: settings.brightness).coerceIn(0f, 1f)
            }
        }.collect { brightness ->
            val lp = window.attributes
            lp.screenBrightness = brightness
            window.attributes = lp
        }
    }

    val margins = rememberReaderMargins()
    // The page is always full-bleed (edge to edge, under the status-bar area); the controls float over
    // it, appearing and disappearing on a centre tap without reflowing the text.
    val readerSurfacesAvailable = reading.renderState !is ReaderRenderState.Opening
    val chromeShown = state.chrome.controlsVisible
    // Tabletop (a half-opened horizontal fold): the page and its bars live above the hinge and the
    // controls panel stays up on the half lying flat. 0.dp everywhere else.
    val belowHinge = rememberTabletopBelowHinge()
    val tabletop = belowHinge > 0.dp
    val paged = reading.settings.layout == ReaderLayout.Paged
    val topInset = if (paged) margins.textTop else 0.dp
    val bottomInset by animateDpAsState(
        targetValue = if (paged) margins.textBottom else 0.dp,
        animationSpec = if (yomuAnimationsEnabled()) MaterialTheme.motionScheme.defaultSpatialSpec() else snap(),
        label = "readerBottomInset",
    )

    val chromeColors = remember(reading.settings) { reading.settings.chromeColors() }
    val background = chromeColors.page

    // Page reveal: the new chapter fades in on an effects spring while travelling a short distance
    // in its reading direction on a spatial spring — rising into place going forward, settling down
    // going back — so a chapter change reads as continuous motion rather than a pop.
    val reveal = remember { Animatable(1f) }
    val revealShift = remember { Animatable(0f) }
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val fastEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    LaunchedEffect(reading.renderState) {
        when (val render = reading.renderState) {
            is ReaderRenderState.Transitioning -> {
                reveal.snapTo(0f)
                revealShift.snapTo(if (render.forward) 1f else -1f)
            }

            !is ReaderRenderState.Ready -> {
                reveal.snapTo(0f)
                revealShift.snapTo(0f)
            }

            else -> if (!yomuAnimationsEnabled()) {
                reveal.snapTo(1f)
                revealShift.snapTo(0f)
            } else {
                coroutineScope {
                    launch { reveal.animateTo(1f, effectsSpec) }
                    launch { revealShift.animateTo(0f, spatialSpec) }
                }
            }
        }
    }
    val marginSpring = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val revealTravelPx = with(LocalDensity.current) { ChapterRevealTravel.toPx() }
    // Session creation changes which layer owns the opening scrim. Keep the indicator as movable
    // content so Compose transfers its animation state instead of disposing and restarting it.
    val openingContent = remember {
        movableContentOf<Modifier, String, String?> { modifier, title, cover -> ReaderOpening(title, cover, modifier) }
    }

    Box(
        modifier = Modifier
            .semantics { testTagsAsResourceId = true }
            .then(if (readyMarker != null) Modifier.testTag("reader-ready:${readyMarker.href}") else Modifier)
            .fillMaxSize()
            .background(background),
    ) {
        when {
            reading.failed -> ReaderFailure(
                onBack = { onAction(ReaderAction.Back) },
                onRetry = { onAction(ReaderAction.RetryOpen) },
            )

            navigator != null -> {
                // Host the navigator even while loading so it can paint and fire its ready signal;
                // an opaque scrim below covers the half-rendered page until that first paint.
                ReaderNavigatorHost(
                    navigator = navigator,
                    backgroundArgb = reading.settings.backgroundArgb,
                    immersive = true,
                    modifier = Modifier
                        .fillMaxSize()
                        // The spring may land a hair below zero; padding must not.
                        .padding(top = topInset, bottom = bottomInset.coerceAtLeast(0.dp) + belowHinge)
                        .graphicsLayer {
                            alpha = reveal.value
                            translationY = revealShift.value * revealTravelPx
                        },
                )

                // Until the first page paints, cover the WebView with the book's cover on the page's colour.
                // The top bar is drawn after it, so Back stays usable during a slow open. It fades
                // away once the page is ready, so a slow book's first page comes in instead of popping.
                AnimatedVisibility(
                    visible = reading.loading,
                    modifier = Modifier.matchParentSize(),
                    enter = EnterTransition.None,
                    exit = if (yomuAnimationsEnabled()) fadeOut(MaterialTheme.motionScheme.slowEffectsSpec()) else ExitTransition.None,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(background),
                    ) {
                        openingContent(Modifier.align(Alignment.Center), reading.title, reading.coverImagePath)
                    }
                }

                // During any chapter transition, hold an opaque cover (no message) until the new
                // chapter's layout CSS — chiefly the chapter-start top padding — has applied, so the
                // page is revealed already-padded instead of the padding popping in a few frames later.
                val coverChapterTransition = reading.renderState is ReaderRenderState.Transitioning
                if (coverChapterTransition) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(background),
                    )
                }

                // The margins' words, and the discs after a tap. A scrolling page has no margins: there
                // they only come with the controls.
                val controls = state.chrome.controlsVisible
                AnimatedVisibility(
                    visible = !reading.loading && (paged || controls),
                    enter = fadeIn(effectsSpec),
                    exit = fadeOut(fastEffectsSpec),
                    modifier = Modifier.matchParentSize(),
                ) {
                    // On a scrolling page the words leave with the controls, saying what they said.
                    val tapped = controls || !paged
                    val menu = remember { booleanArrayOf(false) }
                    if (tapped == controls) menu[0] = state.chrome.menuOpen
                    val menuOpen = menu[0]
                    // There they also come from their own edges; in a paged book's margins they stand still.
                    val moves = !paged && yomuAnimationsEnabled()
                    fun fromEdge(sign: Int) = if (!moves) {
                        Modifier
                    } else {
                        Modifier.animateEnterExit(
                            enter = slideInVertically(marginSpring) { sign * it / 4 },
                            exit = slideOutVertically(marginSpring) { sign * it / 4 },
                        )
                    }
                    Box(Modifier.fillMaxSize()) {
                        ReaderMarginText(
                            top = if (menuOpen) {
                                MarginWords(
                                    ReadingTime.chapterLabel(reading.minutesLeftInChapter)
                                        ?: chapterRemainingLabel(reading.settings.layout, reading.chapterPagesLeft, reading.chapterProgression),
                                    kind = "left",
                                )
                            } else {
                                MarginWords(reading.chapterTitle ?: reading.title, kind = "title")
                            },
                            bottom = MarginWords(
                                marginPageLabel(
                                    pageLabel = reading.shownPage,
                                    lastPage = reading.lastPage,
                                    progressPercent = reading.progressPercent,
                                    tapped = tapped,
                                ).takeUnless { noticeShown || menuOpen },
                                kind = if (tapped) "place" else "page",
                            ),
                            margins = margins,
                            washed = !paged,
                            below = belowHinge,
                            topMotion = fromEdge(-1),
                            bottomMotion = fromEdge(1),
                        )
                        ReaderBookmarkMark(reading.currentPageBookmarked, margins)
                    }
                }

                // A slow open can still be left.
                if (!readerSurfacesAvailable) {
                    ReaderDisc(
                        StackIcons.Close,
                        "Close book",
                        onClick = { onAction(ReaderAction.Back) },
                        modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = (margins.titleTop - 16.dp).coerceAtLeast(0.dp)),
                    )
                }

                // Do not create reader surfaces during the initial open. Once created, keep them
                // composed through navigator reflows so an open sheet is not dismissed and rebuilt
                // every time an in-reader display preference changes.
                if (readerSurfacesAvailable) {
                    // Extra-dim scrim over the whole reading surface (content + chrome) for going darker
                    // than the device minimum. Decorative only — no pointerInput, so taps pass through.
                    // The level is read while drawing, so dragging the slider only redraws this layer.
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                val dim = (dimDrag ?: dimCommitted ?: currentSettings.dimLevel).coerceIn(0f, 1f)
                                if (dim > 0f) {
                                    drawRect(Color.Black.copy(alpha = dim * ReaderSettings.MAX_DIM_ALPHA))
                                }
                            },
                    )

                    val menuActions = ReaderMenuActions(
                        onContents = { onAction(ReaderAction.OpenBrowse) },
                        onSearch = { onAction(ReaderAction.OpenSearch) },
                        onDisplay = { onAction(ReaderAction.OpenDisplay) },
                        onToggleBookmark = { onAction(ReaderAction.ToggleBookmark) },
                    )
                    val menuPlace = marginPageLabel(reading.shownPage, reading.lastPage, reading.progressPercent, tapped = true)
                    // Half folded, the menu stays up on the half lying flat.
                    if (tabletop) {
                        ReaderBelowHinge(belowHinge) {
                            ReaderMenuCard(
                                place = menuPlace,
                                bookmarked = reading.currentPageBookmarked,
                                actions = menuActions,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                    ReaderControls(
                        visible = chromeShown,
                        menuOpen = state.chrome.menuOpen,
                        margins = margins,
                        place = menuPlace,
                        bookmarked = reading.currentPageBookmarked,
                        onClose = { onAction(ReaderAction.Back) },
                        onOpenMenu = { onAction(ReaderAction.OpenMenu) },
                        actions = menuActions,
                    )

                    ReaderControlsSheetWithDimPreview(
                        visible = state.chrome.displaySheetVisible,
                        state = state,
                        settings = sheetSettings,
                        dimDrag = { dimDrag },
                        onAction = onAction,
                        onPreviewBrightness = { brightness ->
                            brightnessDrag = brightness.coerceIn(0f, 1f)
                        },
                        onCommitBrightness = { brightness ->
                            val value = brightness.coerceIn(0f, 1f)
                            brightnessCommitted = value
                            brightnessDrag = null
                            onAction(ReaderAction.UpdateSettings(currentSettings.copy(brightness = value)))
                        },
                        onPreviewDim = { dim -> dimDrag = dim.coerceIn(0f, 1f) },
                        onCommitDim = { dim ->
                            val value = dim.coerceIn(0f, 1f)
                            dimCommitted = value
                            dimDrag = null
                            onAction(ReaderAction.UpdateSettings(currentSettings.copy(dimLevel = value)))
                        },
                    )

                    CustomThemeSheet(
                        visible = state.chrome.customThemeSheetVisible,
                        settings = sheetSettings,
                        customThemes = state.customThemes,
                        onDismiss = { onAction(ReaderAction.CloseCustomTheme) },
                        onUpdateSettings = { onAction(ReaderAction.UpdateSettings(it)) },
                        onSave = { onAction(ReaderAction.SaveCustomTheme(it)) },
                        onApply = { onAction(ReaderAction.ApplyCustomTheme(it)) },
                        onDelete = { onAction(ReaderAction.DeleteCustomTheme(it)) },
                    )

                    ReaderBrowseSheet(
                        tab = state.chrome.browseTab,
                        minutesLeft = reading.minutesLeftInChapter,
                        pageLabel = reading.shownPage,
                        lastPage = reading.lastPage,
                        pageCount = reading.pageCount,
                        chapterTitle = reading.chapterTitle,
                        onSeekChapter = { onAction(ReaderAction.SeekInChapter(it)) },
                        currentPercent = reading.progressPercent,
                        chapterProgress = reading.chapterProgression,
                        chapterReads = state.chapterReads,
                        toc = reading.tableOfContents,
                        tocLoading = reading.tocLoading,
                        currentHref = reading.currentHref,
                        onJumpToLocator = { onAction(ReaderAction.JumpToTocEntry(it)) },
                        bookmarks = reading.bookmarks,
                        onJumpToBookmark = { onAction(ReaderAction.JumpToBookmark(it)) },
                        onDeleteBookmark = { onAction(ReaderAction.DeleteBookmark(it)) },
                        highlights = reading.highlights,
                        onJumpToHighlight = { onAction(ReaderAction.JumpToHighlight(it)) },
                        onDeleteHighlight = { onAction(ReaderAction.DeleteHighlight(it)) },
                        // A book with printed page numbers names its own pages, not counted ones.
                        contentsPages = if (reading.pageList.isEmpty()) reading.contentsPages else emptyList(),
                        pages = reading.pageList,
                        onGoToPage = { onAction(ReaderAction.GoToPage(it)) },
                        onSelectTab = { onAction(ReaderAction.SelectBrowseTab(it)) },
                        onDismiss = { onAction(ReaderAction.CloseBrowse) },
                        calibreAvailable = state.annotationTransfer.calibreAvailable,
                        onAnnotationAction = { onAction(ReaderAction.Annotations(it)) },
                    )

                    ReaderSearchSheet(
                        visible = state.chrome.searchSheetVisible,
                        searchQuery = reading.searchQuery,
                        searchResults = reading.searchResults,
                        searchInProgress = reading.searchInProgress,
                        searchError = reading.searchError,
                        searchPerformed = reading.searchPerformed,
                        recent = state.recentSearches,
                        onSearchRecent = { onAction(ReaderAction.SearchInBook(it)) },
                        onSearchQueryChange = { onAction(ReaderAction.ChangeSearchQuery(it)) },
                        onSubmitSearch = { onAction(ReaderAction.SubmitSearch) },
                        onJumpToSearchResult = { onAction(ReaderAction.JumpToSearchResult(it)) },
                        onDismiss = { onAction(ReaderAction.CloseSearch) },
                    )

                    WordLookupSheet(
                        state = reading.lookup,
                        onDismiss = { onAction(ReaderAction.CloseLookup) },
                        actions = remember(onAction) { wordLookupActions(onAction) },
                    )

                    FootnoteSheet(html = reading.footnoteHtml, onDismiss = { onAction(ReaderAction.CloseFootnote) })

                    ReaderImageViewer(
                        image = reading.viewedImage,
                        message = reading.imageMessage,
                        onSave = { onAction(ReaderAction.SaveImage) },
                        onShare = { onAction(ReaderAction.ShareImage) },
                        onClose = { onAction(ReaderAction.CloseImageViewer) },
                    )

                    HighlightEditSheet(
                        highlight = reading.editingHighlight,
                        onSelectColor = { onAction(ReaderAction.SetHighlightColor(it)) },
                        onSelectStyle = { onAction(ReaderAction.SetHighlightStyle(it)) },
                        onNoteChange = { id, note -> onAction(ReaderAction.SetHighlightNote(id, note)) },
                        onCopy = { onAction(ReaderAction.CopyEditingHighlight) },
                        onShare = { onAction(ReaderAction.ShareEditingHighlight) },
                        onDelete = { onAction(ReaderAction.DeleteEditingHighlight) },
                        onDismiss = { onAction(ReaderAction.CloseHighlightEditor) },
                    )
                }
            }

            else -> openingContent(Modifier.align(Alignment.Center), reading.title, reading.coverImagePath)
        }
    }
}

/**
 * The controls sheet, fed the live extra-dim drag value at the precision its "N%" chip shows: it
 * recomposes when that whole percent changes rather than on every drag frame, and the screen above
 * it not at all. Brightness needs no live value here — the slider tracks its own drag position.
 */
@Composable
private fun ReaderControlsSheetWithDimPreview(
    visible: Boolean,
    state: ReaderUiState,
    settings: ReaderSettings,
    dimDrag: () -> Float?,
    onAction: (ReaderAction) -> Unit,
    onPreviewBrightness: (Float) -> Unit,
    onCommitBrightness: (Float) -> Unit,
    onPreviewDim: (Float) -> Unit,
    onCommitDim: (Float) -> Unit,
) {
    val dimPercent by remember { computedStateOf { dimDrag()?.let { (it * 100).roundToInt() } } }
    val percent = dimPercent
    val sheetState = remember(state, settings, percent) {
        // The exact value (not the rounded percent) so the slider, which re-seeds from it, doesn't jump.
        val liveDim = if (percent != null) Snapshot.withoutReadObservation { dimDrag() } else null
        val sheetSettings = if (liveDim != null) settings.copy(dimLevel = liveDim) else settings
        if (sheetSettings === state.experience.settings) {
            state
        } else {
            state.copy(experience = state.experience.copy(settings = sheetSettings))
        }
    }
    ReaderControlsSheet(
        visible = visible,
        state = sheetState,
        onDismiss = { onAction(ReaderAction.CloseDisplay) },
        onOpenFontLibrary = { onAction(ReaderAction.OpenFontLibrary) },
        onUpdateSettings = { onAction(ReaderAction.UpdateSettings(it)) },
        onResetSettings = { onAction(ReaderAction.ResetSettings) },
        onOpenCustomTheme = { onAction(ReaderAction.OpenCustomTheme) },
        onApplyCustomTheme = { onAction(ReaderAction.ApplyCustomTheme(it)) },
        onPreviewBrightness = onPreviewBrightness,
        onCommitBrightness = onCommitBrightness,
        onPreviewDim = onPreviewDim,
        onCommitDim = onCommitDim,
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Until the first page is laid out: the book's cover in the middle of the page, or its name if it has none. */
@Composable
private fun ReaderOpening(title: String, coverPath: String?, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize().clearAndSetSemantics { contentDescription = "Opening $title" }, contentAlignment = Alignment.Center) {
        if (coverPath != null) {
            AsyncImage(
                model = File(coverPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(yomuOpeningCoverWidth(maxWidth, maxHeight))
                    .aspectRatio(YomuBookCoverAspectRatio)
                    .stackCoverShadow()
                    .clip(YomuShapeTokens.cover),
            )
        } else if (title.isNotBlank()) {
            Text(title, Modifier.padding(horizontal = 48.dp), color = YomuTheme.stack.ink, style = StackType.Section, textAlign = TextAlign.Center)
        }
    }
}

/** The book could not be opened: plain words on the page, and two ways out. */
@Composable
private fun BoxScope.ReaderFailure(onBack: () -> Unit, onRetry: () -> Unit) {
    val stack = YomuTheme.stack
    Column(
        modifier = Modifier.align(Alignment.Center).padding(horizontal = 40.dp).widthIn(max = ReaderFailureMaxWidth),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "This book couldn’t be opened",
            color = stack.ink,
            style = StackType.Section,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = "The file may be damaged. Your highlights and place are kept.",
            color = stack.muted,
            style = StackType.Body,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        YomuButton(text = "Try again", onClick = onRetry, modifier = Modifier.padding(top = 24.dp).widthIn(min = 200.dp))
        YomuButton(text = "Back to library", onClick = onBack, emphasis = YomuButtonEmphasis.Ghost, modifier = Modifier.padding(top = 4.dp))
    }
}

private val ReaderFailureMaxWidth = 420.dp

/** How far a newly revealed chapter travels into place. */
private val ChapterRevealTravel = 40.dp

/**
 * Whether the reader may take the window over (hide and colour the system bars, cutout mode):
 * false while navigation is still bringing the reader in over the page it opened from.
 */
val LocalReaderWindowReady = compositionLocalOf { true }

private fun applyReaderCutoutMode(window: android.view.Window) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val lp = window.attributes
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        window.attributes = lp
    }
}

/** Full-screen reading: both system bars hidden, revealed transiently by a swipe. */
// The legacy layout flags are deliberate: they keep the WebView laid out under the bars on every API
// level, which the insets controller alone does not guarantee.
@Suppress("DEPRECATION")
private fun hideReaderSystemBars(window: android.view.Window, view: View) {
    val controller = WindowCompat.getInsetsController(window, view)
    applyReaderCutoutMode(window)
    controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    window.decorView.systemUiVisibility =
        View.SYSTEM_UI_FLAG_IMMERSIVE or
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
        View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
        View.SYSTEM_UI_FLAG_FULLSCREEN
    controller.hide(WindowInsetsCompat.Type.systemBars())
}

/**
 * Menu open: bars visible so one back gesture exits. The layout flags stay, so the page is still laid
 * out edge-to-edge and the bars draw over it rather than reflowing the text.
 */
@Suppress("DEPRECATION")
private fun showReaderSystemBars(window: android.view.Window, view: View) {
    val controller = WindowCompat.getInsetsController(window, view)
    applyReaderCutoutMode(window)
    window.decorView.systemUiVisibility =
        View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
    controller.show(WindowInsetsCompat.Type.systemBars())
}
