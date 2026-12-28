@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.bookdetails

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBottomSheet
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuCoverTheme
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuDialog
import com.itexpert120.yomu.core.designsystem.YomuEmptyState
import com.itexpert120.yomu.core.designsystem.YomuFloatingPanelMargin
import com.itexpert120.yomu.core.designsystem.YomuFloatingPanelWidth
import com.itexpert120.yomu.core.designsystem.YomuMenu
import com.itexpert120.yomu.core.designsystem.YomuMenuItem
import com.itexpert120.yomu.core.designsystem.YomuPageBackdropColor
import com.itexpert120.yomu.core.designsystem.YomuSheetHeader
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuChromeEnter
import com.itexpert120.yomu.core.designsystem.yomuChromeExit
import com.itexpert120.yomu.core.designsystem.yomuFadeThroughEnter
import com.itexpert120.yomu.core.designsystem.yomuFadeThroughExit
import com.itexpert120.yomu.core.designsystem.yomuFloatingPanel
import com.itexpert120.yomu.core.designsystem.yomuFloatingPanelInsets
import com.itexpert120.yomu.core.model.ManualStatus
import com.itexpert120.yomu.core.model.ShelfStatus
import com.itexpert120.yomu.data.collections.Organize
import com.itexpert120.yomu.data.collections.StatusChoice
import com.itexpert120.yomu.feature.annotations.AnnotationTransferAction
import com.itexpert120.yomu.feature.annotations.AnnotationTransferMenuItems
import com.itexpert120.yomu.feature.collections.OrganizeSheet
import com.itexpert120.yomu.feature.contents.chapterTitle
import kotlinx.coroutines.launch

/** Which whole-screen state is showing; drives the fade-through between them. */
private enum class BookDetailsContentState { Loading, Missing, Ready }

/** Width from which the book is a pane beside the library (spec: medium and up, landscape). */
private val PaneMinWindowWidth = 600.dp

private val ExpandedMinWindowWidth = 840.dp

/** The page's column on a wide portrait screen. */
private val PageMaxWidth = 640.dp

/** Room kept clear at the end of a list for the selection toolbar. */
private val FloatingActionClearance = 96.dp

/** How far the header scrolls before its title has gone, and the bar takes it over. */
private val TitleReveal = 340.dp

/** The book panel's width beside the library: 392dp from expanded, half the window (with its margin) on medium. */
fun bookPaneWidth(windowWidth: Dp): Dp = when {
    windowWidth >= ExpandedMinWindowWidth -> YomuFloatingPanelWidth
    else -> windowWidth / 2 - YomuFloatingPanelMargin
}

/**
 * Whether a window this size shows the book as a pane beside the library: medium width and up, in
 * landscape only. A portrait tablet (or an unfolded, near-square foldable) is too narrow for both a
 * useful library and a pane, so there the book is a page, as on a phone.
 */
fun bookPaneBesideLibrary(windowWidth: Dp, windowHeight: Dp): Boolean = windowWidth >= PaneMinWindowWidth && windowWidth > windowHeight

/**
 * The book's page, in its cover's colour from edge to edge, its column no wider than reading needs.
 * With [libraryBeside] it is a pane at the end edge instead, with the library live beside it.
 */
@Composable
fun BookDetailsScreen(
    book: BookDetailsUi?,
    bookLoaded: Boolean,
    toc: TocUiState,
    onBack: () -> Unit,
    onRead: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onSaveCover: () -> Unit,
    onTocSortChange: (TocSortMode) -> Unit,
    onOpenChapter: (String) -> Unit,
    onSetChapterRead: (Int, Boolean) -> Unit,
    onEnterChapterSelection: (Int) -> Unit,
    onToggleChapterSelection: (Int) -> Unit,
    onToggleChapterBookmark: (Int) -> Unit,
    onExitChapterSelection: () -> Unit,
    onSelectAllChapters: () -> Unit,
    onDeselectAllChapters: () -> Unit,
    onMarkSelectedChapters: (Boolean) -> Unit,
    onMarkPreviousRead: () -> Unit,
    libraryBeside: Boolean = false,
    onStartChapterSelection: () -> Unit = {},
    organize: Organize = Organize(StatusChoice.Auto, emptyList()),
    onSetStatus: (ManualStatus?) -> Unit = {},
    onSetCollection: (id: String, member: Boolean) -> Unit = { _, _ -> },
    onCreateCollection: (String) -> Unit = {},
    onToggleVolume: (Int) -> Unit = {},
    onCollapseAllVolumes: () -> Unit = {},
    onExpandAllVolumes: () -> Unit = {},
    calibreHighlights: Boolean = false,
    onAnnotationAction: (AnnotationTransferAction) -> Unit = {},
) {
    var showCover by remember { mutableStateOf(false) }
    var showRemoveConfirm by remember { mutableStateOf(false) }
    var showTimeline by remember { mutableStateOf(false) }
    var showOrganize by remember { mutableStateOf(false) }
    // Chapter selection is a local mode, so it consumes ordinary back before the page closes.
    BackHandler(enabled = toc.selectionMode) { onExitChapterSelection() }

    val contentState = when {
        book != null -> BookDetailsContentState.Ready
        bookLoaded -> BookDetailsContentState.Missing
        else -> BookDetailsContentState.Loading
    }
    val hasTimeline = book != null &&
        (book.addedDate != null || book.startedDate != null || book.lastReadDate != null || book.finishedDate != null)

    val actions = SheetActions(
        onBack = onBack,
        onEdit = onEdit,
        onRead = onRead,
        onOrganize = { showOrganize = true },
        onTimeline = { showTimeline = true },
        onRemove = { showRemoveConfirm = true },
        onCover = { if (book?.coverImagePath != null) showCover = true },
        onExitSelection = onExitChapterSelection,
        onSelectAll = onSelectAllChapters,
        onDeselectAll = onDeselectAllChapters,
        calibreHighlights = calibreHighlights,
        onAnnotationAction = onAnnotationAction,
    )
    val contents = TocActions(
        onTocSortChange = onTocSortChange,
        onOpenChapter = onOpenChapter,
        onSetChapterRead = onSetChapterRead,
        onEnterSelection = onEnterChapterSelection,
        onToggleSelection = onToggleChapterSelection,
        onToggleBookmark = onToggleChapterBookmark,
        onToggleVolume = onToggleVolume,
        onCollapseAllVolumes = onCollapseAllVolumes,
        onExpandAllVolumes = onExpandAllVolumes,
        onStartSelection = onStartChapterSelection,
    )

    // The whole sheet is in the cover's colour; what opens over it (dialogs, sheets) is the app's own.
    BookSurface(book?.tone) {
        YomuPageBackdropColor(YomuTheme.stack.desk)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val windowWidth = maxWidth
            if (libraryBeside) {
                // List-detail: the library beside the pane is live (navigation narrows it); this
                // page draws only the pane, so touches outside it reach the library.
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .yomuFloatingPanelInsets()
                        .width(bookPaneWidth(windowWidth))
                        .fillMaxHeight()
                        .yomuFloatingPanel(YomuTheme.stack)
                        // The pane swallows taps so they never reach the library beneath it.
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
                ) {
                    SingleColumnBody(contentState, book, toc, hasTimeline, actions, contents, gutter = 24.dp, pane = true)
                }
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(YomuTheme.stack.desk)
                        .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(Modifier.widthIn(max = PageMaxWidth)) {
                        SingleColumnBody(contentState, book, toc, hasTimeline, actions, contents, gutter = 24.dp, pane = false)
                    }
                }
            }

            AnimatedVisibility(
                visible = toc.selectionMode,
                enter = yomuChromeEnter(),
                exit = yomuChromeExit(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .then(if (libraryBeside) Modifier.yomuFloatingPanelInsets().width(bookPaneWidth(maxWidth)) else Modifier.fillMaxWidth()),
            ) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    ChapterSelectionToolbar(
                        selectedCount = toc.selectedCount,
                        onMarkRead = { onMarkSelectedChapters(true) },
                        onMarkUnread = { onMarkSelectedChapters(false) },
                        onMarkPrevious = onMarkPreviousRead,
                    )
                }
            }
        }
    }

    if (showCover && book?.coverImagePath != null) {
        CoverViewerDialog(
            coverPath = book.coverImagePath,
            title = book.title,
            onSave = onSaveCover,
            onClose = { showCover = false },
        )
    }

    if (showRemoveConfirm) {
        YomuDialog(
            title = book?.title?.let { "Remove $it?" } ?: "Remove this book?",
            text = "This deletes the imported file and cover from this device. It can't be undone.",
            confirmLabel = "Remove",
            onConfirm = {
                showRemoveConfirm = false
                onRemove()
            },
            onDismiss = { showRemoveConfirm = false },
            destructive = true,
        )
    }

    OrganizeSheet(
        visible = showOrganize && book != null,
        title = "Add to collection",
        status = organize.status,
        collections = organize.collections,
        onSetStatus = onSetStatus,
        onSetCollection = onSetCollection,
        onCreateCollection = onCreateCollection,
        onDismiss = { showOrganize = false },
    )

    if (book != null) {
        YomuBottomSheet(visible = showTimeline, onDismiss = { showTimeline = false }) { dismiss ->
            ReadingTimeline(book = book, onClose = dismiss)
        }
    }
}

@Composable
private fun BookSurface(tone: Color?, content: @Composable () -> Unit) {
    if (tone == null) content() else YomuCoverTheme(tone, content)
}

/** The screen-level actions the sheet's bar, header and menu raise. */
private class SheetActions(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    val onRead: () -> Unit,
    val onOrganize: () -> Unit,
    val onTimeline: () -> Unit,
    val onRemove: () -> Unit,
    val onCover: () -> Unit,
    val onExitSelection: () -> Unit,
    val onSelectAll: () -> Unit,
    val onDeselectAll: () -> Unit,
    val calibreHighlights: Boolean,
    val onAnnotationAction: (AnnotationTransferAction) -> Unit,
)

/**
 * [actions] for a list whose contents header is item [headerIndex]: collapsing or expanding every
 * volume while the header is pinned brings the header back to the top of the list first, so the
 * reader lands at the start of the reshaped contents rather than somewhere inside them.
 */
@Composable
private fun rememberListTocActions(actions: TocActions, listState: LazyListState, headerIndex: Int): TocActions {
    val scope = rememberCoroutineScope()
    return remember(actions, listState, headerIndex) {
        fun atHeader(change: () -> Unit) = {
            change()
            if (listState.firstVisibleItemIndex > headerIndex) scope.launch { listState.scrollToItem(headerIndex) }
        }
        TocActions(
            onTocSortChange = actions.onTocSortChange,
            onOpenChapter = actions.onOpenChapter,
            onSetChapterRead = actions.onSetChapterRead,
            onEnterSelection = actions.onEnterSelection,
            onToggleSelection = actions.onToggleSelection,
            onToggleBookmark = actions.onToggleBookmark,
            onToggleVolume = actions.onToggleVolume,
            onCollapseAllVolumes = atHeader(actions.onCollapseAllVolumes),
            onExpandAllVolumes = atHeader(actions.onExpandAllVolumes),
            onStartSelection = actions.onStartSelection,
        )
    }
}

/** Bar + list: the page, and the pane beside the library. */
@Composable
private fun SingleColumnBody(
    contentState: BookDetailsContentState,
    book: BookDetailsUi?,
    toc: TocUiState,
    hasTimeline: Boolean,
    actions: SheetActions,
    contents: TocActions,
    gutter: Dp,
    pane: Boolean,
) {
    val listState = rememberLazyListState()
    // Item 0 is the book's header; the contents header follows it.
    val tocActions = rememberListTocActions(contents, listState, headerIndex = 1)
    val volumeMotion = rememberTocVolumeMotion(toc, listState)
    val edge = remember(listState) { ContentsEdge(listState, headerIndex = 1) }
    val sheet = MaterialTheme.colorScheme.surface
    val density = LocalDensity.current
    val revealPx = with(density) { TitleReveal.toPx() }
    val titleVisible by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > revealPx }
    }
    val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    Column(Modifier.fillMaxSize()) {
        SheetBar(
            book = book,
            toc = toc,
            hasTimeline = hasTimeline,
            titleVisible = titleVisible,
            actions = actions,
            horizontalPadding = gutter - 12.dp,
            pane = pane,
        )
        StateCrossfade(contentState, Modifier.weight(1f)) { state ->
            when (state) {
                BookDetailsContentState.Loading -> BookSheetSkeleton(gutter = gutter, modifier = Modifier.padding(top = 8.dp))

                BookDetailsContentState.Missing -> MissingBook(onBack = actions.onBack)

                BookDetailsContentState.Ready -> if (book != null) {
                    Box(Modifier.fillMaxSize()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .contentsTopFade(edge, YomuTheme.stack.rule),
                            contentPadding = PaddingValues(top = 8.dp, bottom = navBottom + 24.dp),
                        ) {
                            item {
                                BookSheetHeader(
                                    book = book,
                                    toc = toc,
                                    gutter = gutter,
                                    onCoverClick = actions.onCover,
                                    onRead = actions.onRead,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            }
                            tocSection(toc = toc, gutter = gutter, actions = tocActions, motion = volumeMotion, edge = edge)
                            // Room for the selection toolbar without shifting rows when selection toggles.
                            item { Spacer(Modifier.height(FloatingActionClearance)) }
                        }
                        ContentsCurrentChapterPill(
                            listState = listState,
                            toc = toc,
                            motion = volumeMotion,
                            onToggleVolume = contents.onToggleVolume,
                            firstRowIndex = 2,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = navBottom + YomuTheme.space.md),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StateCrossfade(
    state: BookDetailsContentState,
    modifier: Modifier,
    content: @Composable (BookDetailsContentState) -> Unit,
) {
    AnimatedContent(
        targetState = state,
        modifier = modifier.fillMaxWidth(),
        transitionSpec = { yomuFadeThroughEnter() togetherWith yomuFadeThroughExit() },
        label = "bookDetailsContent",
    ) { content(it) }
}

/**
 * The bar: back at the start and the menu at the end; a pane closes with × at the end instead. The
 * book's title appears once its own title has scrolled away. While choosing chapters it becomes the
 * selection bar (exit, count, select all).
 */
@Composable
private fun SheetBar(
    book: BookDetailsUi?,
    toc: TocUiState,
    hasTimeline: Boolean,
    titleVisible: Boolean,
    actions: SheetActions,
    horizontalPadding: Dp,
    pane: Boolean,
) {
    val animate = yomuAnimationsEnabled()
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = toc.selectionMode,
        transitionSpec = {
            if (animate) {
                fadeIn(motion.fastEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
            } else {
                EnterTransition.None togetherWith ExitTransition.None
            }
        },
        label = "bookSheetBar",
    ) { selecting ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .padding(start = horizontalPadding, end = horizontalPadding, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) {
                SheetIconButton(StackIcons.Close, "Exit chapter selection", actions.onExitSelection)
                val count = toc.selectedCount
                Text(
                    text = if (count > 0) "$count ${if (count == 1) "chapter" else "chapters"}" else "Select chapters",
                    style = MaterialTheme.typography.titleLarge,
                    color = YomuTheme.stack.ink,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
                )
                val all = toc.selectableCount > 0 && toc.selectedCount == toc.selectableCount
                TextAction(
                    text = if (all) "Deselect all" else "Select all",
                    onClick = if (all) actions.onDeselectAll else actions.onSelectAll,
                )
            } else {
                if (!pane) SheetIconButton(StackIcons.ArrowBack, "Back", actions.onBack)
                Box(Modifier.weight(1f).padding(start = if (pane) 12.dp else 4.dp, end = 8.dp)) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = titleVisible && book != null,
                        enter = if (animate) fadeIn(motion.fastEffectsSpec()) else EnterTransition.None,
                        exit = if (animate) fadeOut(motion.fastEffectsSpec()) else ExitTransition.None,
                    ) {
                        Text(
                            text = book?.title.orEmpty(),
                            style = StackType.PageBar,
                            color = YomuTheme.stack.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (book != null) BookOptions(hasTimeline = hasTimeline, actions = actions, disc = pane)
                if (pane) SheetIconButton(StackIcons.Close, "Close book", actions.onBack, disc = true)
            }
        }
    }
}

/** The book's menu. Taking highlights in and out opens in its place. */
@Composable
private fun BookOptions(hasTimeline: Boolean, actions: SheetActions, disc: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    var highlights by remember { mutableStateOf(false) }
    fun pick(action: () -> Unit) {
        expanded = false
        action()
    }
    Box {
        SheetIconButton(
            icon = StackIcons.MoreHoriz,
            contentDescription = "Book options",
            disc = disc,
            onClick = {
                highlights = false
                expanded = true
                actions.onAnnotationAction(AnnotationTransferAction.MenuOpened)
            },
        )
        YomuMenu(expanded = expanded, onDismiss = { expanded = false }, offset = DpOffset(0.dp, 4.dp)) {
            if (highlights) {
                AnnotationTransferMenuItems(
                    calibreAvailable = actions.calibreHighlights,
                    onAction = actions.onAnnotationAction,
                    closeMenu = { expanded = false },
                )
            } else {
                YomuMenuItem("Edit details", onClick = { pick(actions.onEdit) })
                YomuMenuItem("Add to collection", onClick = { pick(actions.onOrganize) })
                if (hasTimeline) YomuMenuItem("Reading dates", onClick = { pick(actions.onTimeline) })
                YomuMenuItem("Highlights", onClick = { highlights = true }, icon = StackIcons.KeyboardArrowRight)
                YomuMenuItem("Remove", onClick = { pick(actions.onRemove) }, danger = true)
            }
        }
    }
}

@Composable
private fun TextAction(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = StackType.Body.copy(fontWeight = FontWeight.SemiBold), color = YomuTheme.stack.ink)
    }
}

/** The book was removed (maybe on another device) while this page was open. */
@Composable
private fun MissingBook(onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(bottom = 96.dp), contentAlignment = Alignment.Center) {
        YomuEmptyState(
            title = "No longer in your library",
            body = "This book was removed, maybe from another of your devices.",
            actions = { YomuButton(text = "Back to library", onClick = onBack) },
        )
    }
}

/** When the book was added, started, last read and finished, and the time it has had. */
@Composable
private fun ReadingTimeline(book: BookDetailsUi, onClose: () -> Unit) {
    val stack = YomuTheme.stack
    Column {
        YomuSheetHeader(title = "Reading dates", onClose = onClose)
        listOf(
            "Added" to book.addedDate,
            "Started" to book.startedDate,
            "Last read" to book.lastReadDate,
            "Finished" to book.finishedDate,
            "Time read" to book.readingTime,
        ).forEach { (label, value) ->
            if (value == null) return@forEach
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(label, style = StackType.Body, color = stack.ink, modifier = Modifier.weight(1f))
                Text(value, style = StackType.Body, color = stack.muted)
            }
        }
    }
}

// region Previews

private val PreviewBook = BookDetailsUi(
    id = "preview",
    title = "The Wind in the Willows",
    author = "Kenneth Grahame",
    series = "Tales of the Riverbank, book 1",
    description = "Mole leaves his spring-cleaning for the river, and with the Water Rat, Badger and the irrepressible Toad finds a life of boats, picnics, motor-cars and, at last, a battle to win back Toad Hall.",
    progress = 0.42f,
    readingTime = "4h 10m",
    addedDate = "Oct 12, 2026",
    startedDate = "Oct 14, 2026",
    lastReadDate = "Nov 25, 2026",
    finishedDate = null,
    coverImagePath = null,
    coverColors = listOf(Color(0xFF3E5641), Color(0xFF22352A)),
    shelfStatus = ShelfStatus.Reading,
    collectionNames = listOf("Classics", "Bedtime"),
)

private val PreviewChapters = listOf(
    "The River Bank", "The Open Road", "The Wild Wood", "Mr. Badger", "Dulce Domum", "Mr. Toad",
    "The Piper at the Gates of Dawn", "Toad's Adventures", "Wayfarers All", "The Further Adventures of Toad",
    "Like Summer Tempests Came His Tears", "The Return of Ulysses",
)

private fun previewToc(selection: Boolean = false) = TocUiState(
    loading = false,
    selectionMode = selection,
    // Out of selection the six read chapters before the current one fold into "1–6 Read".
    items = (
        if (selection) {
            emptyList()
        } else {
            listOf(
                TocEntryUi(
                    uid = READ_RUN_UID, chapterId = "", title = "Read", locatorJson = null, depth = 0, read = true,
                    selected = false, bookmarked = false, percent = null, children = 6, expanded = false,
                    chapterCount = 6, chapterReadCount = 6, readRun = true,
                ),
            )
        }
        ) + PreviewChapters.mapIndexed { index, title ->
        TocEntryUi(
            uid = index,
            chapterId = "c$index",
            title = title,
            locatorJson = "{}",
            depth = 0,
            read = index < 6,
            selected = selection && index in 3..5,
            bookmarked = false,
            percent = if (index == 6) 0.38f else null,
            page = 1 + index * 23,
            current = index == 6,
        )
    }.filter { selection || it.uid >= 6 },
    selectedCount = if (selection) 3 else 0,
    selectableCount = PreviewChapters.size,
    readCount = 6,
    unreadCount = 6,
    currentNumber = 7,
    currentTitle = PreviewChapters[6],
    chapterTotal = PreviewChapters.size,
    flat = true,
)

/** A serial in volumes: front matter, an open volume holding the reading position, closed ones. */
private fun previewVolumesToc(): TocUiState {
    fun entry(uid: Int, title: String, depth: Int = 0, read: Boolean = false) = TocEntryUi(
        uid = uid,
        chapterId = "c$uid",
        title = title,
        locatorJson = "{}",
        depth = depth,
        read = read,
        selected = false,
        bookmarked = false,
        percent = null,
        name = chapterTitle(title).name,
        number = chapterTitle(title).label,
        page = 1 + uid * 9,
    )
    return TocUiState(
        loading = false,
        items = listOf(
            entry(0, "Foreword", read = true),
            entry(1, "Credits", read = true),
            entry(2, "Volume 1: Clown").copy(volume = true, children = 4, chapterCount = 4, chapterReadCount = 2),
            entry(3, "Chapter 1: Crimson", depth = 1, read = true),
            entry(4, "Chapter 2: Situation", depth = 1, read = true),
            entry(5, "Chapter 3: Melissa", depth = 1).copy(current = true, percent = 0.4f),
            entry(6, "Chapter 4: Divination", depth = 1),
            entry(7, "Volume 2: Faceless").copy(volume = true, children = 213, chapterCount = 213, expanded = false),
            entry(221, "Volume 3: Traveler").copy(volume = true, children = 249, chapterCount = 249, expanded = false),
            entry(471, "Volume 4: Undying").copy(volume = true, children = 250, chapterCount = 250, chapterReadCount = 250, expanded = false, read = true),
        ),
        selectableCount = 720,
        readCount = 256,
        unreadCount = 464,
        currentNumber = 5,
        currentTitle = "Chapter 3: Melissa",
        chapterTotal = 718,
        collapsibleCount = 4,
        collapsedCount = 3,
    )
}

@Composable
private fun PreviewDetails(
    book: BookDetailsUi? = PreviewBook,
    loaded: Boolean = true,
    toc: TocUiState = previewToc(),
    libraryBeside: Boolean = false,
) {
    Box(Modifier.fillMaxSize().background(YomuTheme.stack.desk)) {
        BookDetailsScreen(
            book = book,
            bookLoaded = loaded,
            toc = toc,
            libraryBeside = libraryBeside,
            onBack = {},
            onRead = {},
            onEdit = {},
            onRemove = {},
            onSaveCover = {},
            onTocSortChange = {},
            onOpenChapter = {},
            onSetChapterRead = { _, _ -> },
            onEnterChapterSelection = {},
            onToggleChapterSelection = {},
            onToggleChapterBookmark = {},
            onExitChapterSelection = {},
            onSelectAllChapters = {},
            onDeselectAllChapters = {},
            onMarkSelectedChapters = {},
            onMarkPreviousRead = {},
        )
    }
}

@Preview(name = "Details light", widthDp = 390, heightDp = 844)
@Composable
private fun BookDetailsLightPreview() {
    YomuDesignTheme(darkTheme = false) { PreviewDetails() }
}

@Preview(name = "Details dark", widthDp = 390, heightDp = 844)
@Composable
private fun BookDetailsDarkPreview() {
    YomuDesignTheme(darkTheme = true) { PreviewDetails() }
}

@Preview(name = "Details new, no contents", widthDp = 390, heightDp = 844)
@Composable
private fun BookDetailsNewPreview() {
    YomuDesignTheme(darkTheme = false) {
        PreviewDetails(
            book = PreviewBook.copy(title = "Notes from the Field", author = "Ada Lindqvist", progress = 0f, readingTime = null, shelfStatus = ShelfStatus.ToRead, collectionNames = emptyList(), description = null),
            toc = TocUiState(loading = false),
        )
    }
}

@Preview(name = "Details volumes", widthDp = 390, heightDp = 1400)
@Composable
private fun BookDetailsVolumesPreview() {
    YomuDesignTheme(darkTheme = false) { PreviewDetails(toc = previewVolumesToc()) }
}

@Preview(name = "Details volumes dark", widthDp = 390, heightDp = 1400)
@Composable
private fun BookDetailsVolumesDarkPreview() {
    YomuDesignTheme(darkTheme = true) { PreviewDetails(toc = previewVolumesToc()) }
}

@Preview(name = "Details building contents", widthDp = 390, heightDp = 844)
@Composable
private fun BookDetailsBuildingPreview() {
    YomuDesignTheme(darkTheme = true) { PreviewDetails(toc = TocUiState(loading = true)) }
}

@Preview(name = "Details selecting", widthDp = 390, heightDp = 844)
@Composable
private fun BookDetailsSelectionPreview() {
    YomuDesignTheme(darkTheme = false) { PreviewDetails(toc = previewToc(selection = true)) }
}

@Preview(name = "Details loading / missing", widthDp = 780, heightDp = 844)
@Composable
private fun BookDetailsStatesPreview() {
    YomuDesignTheme(darkTheme = false) {
        Row {
            Box(Modifier.width(390.dp)) { PreviewDetails(book = null, loaded = false) }
            Box(Modifier.width(390.dp)) { PreviewDetails(book = null, loaded = true) }
        }
    }
}

@Preview(name = "Details tablet pane", widthDp = 1280, heightDp = 800)
@Composable
private fun BookDetailsTabletPanePreview() {
    YomuDesignTheme(darkTheme = false) { PreviewDetails(libraryBeside = true) }
}

@Preview(name = "Details foldable pane dark", widthDp = 840, heightDp = 900)
@Composable
private fun BookDetailsFoldPanePreview() {
    YomuDesignTheme(darkTheme = true) { PreviewDetails(libraryBeside = true) }
}

@Preview(name = "Details medium pane", widthDp = 700, heightDp = 1000)
@Composable
private fun BookDetailsMediumPanePreview() {
    YomuDesignTheme(darkTheme = false) { PreviewDetails(libraryBeside = true) }
}

// endregion
