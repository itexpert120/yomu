@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.app.navigation.LocalYomuNavigationBarShown
import com.itexpert120.yomu.core.designsystem.LocalStackPlacesHeight
import com.itexpert120.yomu.core.designsystem.LocalYomuWidthMove
import com.itexpert120.yomu.core.designsystem.StackCompactHeader
import com.itexpert120.yomu.core.designsystem.StackHeaderFadeDistance
import com.itexpert120.yomu.core.designsystem.StackTitleRow
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuAppSurface
import com.itexpert120.yomu.core.designsystem.YomuBackButton
import com.itexpert120.yomu.core.designsystem.YomuIconButton
import com.itexpert120.yomu.core.designsystem.YomuMenu
import com.itexpert120.yomu.core.designsystem.YomuMenuItem
import com.itexpert120.yomu.core.designsystem.YomuPageStack
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.bleedHorizontally
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPinnedHeaderRule
import com.itexpert120.yomu.core.designsystem.yomuSteadyAdaptiveCells
import com.itexpert120.yomu.core.model.LibraryViewMode
import com.itexpert120.yomu.core.model.ManualStatus
import com.itexpert120.yomu.core.model.SortMode
import com.itexpert120.yomu.data.collections.LibraryTabKeys
import com.itexpert120.yomu.feature.collections.ManageTabsSheet
import com.itexpert120.yomu.feature.collections.OrganizeSheet

/** The library itself, as against the page of one collection. */
private const val RootPage = "root"

/**
 * The library as the reader arranged it: the books in no collection first, then each collection in
 * their order as a row of covers, which opens as a page of its own (or in place, beside the sidebar
 * that lists them).
 */
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onOpenDetails: (String) -> Unit,
    onImport: () -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRememberSearch: (String) -> Unit,
    onForgetSearch: (String) -> Unit,
    onSortModeChange: (SortMode) -> Unit,
    onViewModeChange: (LibraryViewMode) -> Unit,
    onOpenShelf: (String) -> Unit,
    onLibraryBack: () -> Unit,
    onEnterSelection: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onExitSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    // One book, or null for the picked ones.
    onOrganize: (bookId: String?) -> Unit,
    onMarkFinished: (finished: Boolean, bookId: String?) -> Unit,
    onRemove: (bookId: String?) -> Unit,
    onRetryImport: () -> Unit = {},
    onCreateCollection: (String) -> Unit = {},
    onRenameCollection: (id: String, name: String) -> Unit = { _, _ -> },
    onDeleteCollection: (String) -> Unit = {},
    onReorderTabs: (order: List<String>) -> Unit = {},
    onSetTabHidden: (key: String, hidden: Boolean) -> Unit = { _, _ -> },
    onSetOrganizedInCollection: (id: String, member: Boolean) -> Unit = { _, _ -> },
    onSetOrganizedStatus: (ManualStatus?) -> Unit = {},
    onOrganizeClosed: () -> Unit = {},
    // Shown on the empty library when the app can take the user to join sync.
    onHaveSyncWords: (() -> Unit)? = null,
) {
    var editCollections by rememberSaveable { mutableStateOf(false) }
    // The books the remove dialog asks about: one from its menu, or the picked ones.
    var removing by remember { mutableStateOf<Removing?>(null) }
    // One scroll position per collection, so going back finds each where it was.
    val gridStates = remember { mutableMapOf<String, LazyGridState>() }
    val selecting = state.selectionMode

    val bookActions = LibraryBookActions(
        onOpen = { onOpenDetails(it.id) },
        onOrganize = { onOrganize(it.id) },
        onMarkFinished = { book, finished -> onMarkFinished(finished, book.id) },
        onRemove = { removing = Removing(it.id, listOf(it.title)) },
        onToggleSelect = { onToggleSelect(it.id) },
        // The first pick turns selecting on.
        onHold = { onToggleSelect(it.id) },
    )

    YomuAppSurface {
        val fullExtra = with(LocalDensity.current) { LocalYomuWidthMove.current.fullExtra().toDp() }
        // From the full width, so the gutter and density are the same beside a book pane.
        val wide = YomuWidthClass.fromWidth(maxWidth + fullExtra).isWide
        val gutter = if (wide) 40.dp else 24.dp

        val shelfPage: @Composable (String, Boolean) -> Unit = { key, child ->
            ShelfPage(
                key = key,
                state = state,
                grid = gridStates.getOrPut(key) { LazyGridState() },
                title = if (key == LibraryTabKeys.DEFAULT && !child) "Library" else state.tab(key)?.label.orEmpty(),
                gutter = gutter,
                wide = wide,
                onBack = onLibraryBack.takeIf { child },
                onOpenCollection = onOpenShelf,
                actions = bookActions,
                onImport = onImport,
                headerActions = {
                    // Picking books puts them aside: the selection header has its own.
                    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
                    AnimatedVisibility(visible = !selecting, enter = fadeIn(fade), exit = fadeOut(fade)) {
                        Row {
                            LibraryHeaderActions(
                                state = state,
                                onSearch = onOpenSearch,
                                onImport = onImport,
                                onSelect = onEnterSelection,
                                onSortModeChange = onSortModeChange,
                                onViewModeChange = onViewModeChange,
                                onEditCollections = { editCollections = true },
                            )
                        }
                    }
                },
            )
        }
        val shelf = state.place.shelf
        when {
            !state.isLoading && state.totalCount == 0 -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)) { StackTitleRow("Library", gutter = gutter) }
                EmptyLibrary(onImport, onHaveSyncWords, Modifier.weight(1f))
            }

            else -> YomuPageStack(
                page = shelf ?: RootPage,
                root = RootPage,
                onBack = onLibraryBack,
            ) { page ->
                if (page == RootPage) shelfPage(LibraryTabKeys.DEFAULT, false) else shelfPage(page, true)
            }
        }

        // After the pages, so it wins over their back.
        BackHandler(enabled = selecting, onBack = onExitSelection)

        val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        val picked = rememberWhile(selecting, state.selectedIds.size)
        val allPicked = rememberWhile(selecting, state.allSelected)
        AnimatedVisibility(visible = selecting, enter = fadeIn(fade), exit = fadeOut(fade), modifier = Modifier.align(Alignment.TopCenter)) {
            LibrarySelectionHeader(
                selectedCount = picked,
                allSelected = allPicked,
                onExitSelection = onExitSelection,
                onSelectAll = onSelectAll,
                onDeselectAll = onDeselectAll,
                gutter = gutter,
            )
        }
        val selectionBar: @Composable (Modifier) -> Unit = { modifier ->
            LibrarySelectionBar(
                modifier = modifier,
                enabled = picked > 0,
                onOrganize = { onOrganize(null) },
                onMarkFinished = { onMarkFinished(true, null) },
                onMarkUnread = { onMarkFinished(false, null) },
                onRemove = { removing = Removing(null, state.selectedTitles) },
            )
        }
        if (wide) {
            AnimatedVisibility(visible = selecting, enter = fadeIn(fade), exit = fadeOut(fade), modifier = Modifier.align(Alignment.BottomCenter)) {
                selectionBar(Modifier)
            }
        } else {
            // The navigation bar fades out and in over this place, so the selection bar doesn't move or
            // fade itself: it is there from when that bar gives up the place until it stands again.
            val navigationStands = LocalYomuNavigationBarShown.current
            val inPlace = remember { booleanArrayOf(false) }
            inPlace[0] = !navigationStands && (selecting || inPlace[0])
            if (inPlace[0]) selectionBar(Modifier.align(Alignment.BottomCenter))
        }
        ImportNotice(
            importing = state.isImporting,
            importingCount = state.importingCount,
            notice = state.importNotice,
            canRetry = state.canRetryImport,
            onRetry = onRetryImport,
            aboveSelectionBar = selecting,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    LibrarySearchSheet(
        state = state,
        actions = LibraryBookActions(
            onOpen = { book ->
                onRememberSearch(state.searchQuery)
                onCloseSearch()
                onOpenDetails(book.id)
            },
            onOrganize = bookActions.onOrganize,
            onMarkFinished = bookActions.onMarkFinished,
            onRemove = bookActions.onRemove,
            onToggleSelect = {},
        ),
        onQueryChange = onSearchQueryChange,
        onSubmit = onRememberSearch,
        onForget = onForgetSearch,
        onDismiss = onCloseSearch,
    )

    OrganizeSheet(
        visible = state.organizing > 0,
        title = if (state.organizing == 1) "Add to collection" else "Organize ${state.organizing} books",
        status = state.organize.status,
        collections = state.organize.collections,
        onSetStatus = onSetOrganizedStatus,
        onSetCollection = onSetOrganizedInCollection,
        onCreateCollection = onCreateCollection,
        onDismiss = onOrganizeClosed,
    )

    ManageTabsSheet(
        visible = editCollections,
        tabs = state.allTabs,
        hiddenKeys = state.hiddenTabs,
        onCreate = onCreateCollection,
        onRename = onRenameCollection,
        onDelete = onDeleteCollection,
        onReorder = onReorderTabs,
        onSetHidden = onSetTabHidden,
        onDismiss = { editCollections = false },
    )

    ConfirmRemoveDialog(
        visible = removing != null,
        titles = removing?.titles.orEmpty(),
        onCancel = { removing = null },
        onConfirm = {
            removing?.let { onRemove(it.bookId) }
            removing = null
        },
    )
}

private class Removing(val bookId: String?, val titles: List<String>)

/**
 * One page of books. The top-level library has the large title, which scrolls away under the compact
 * header; a page with a way back ([onBack]) has the small title pinned.
 */
@Composable
private fun ShelfPage(
    key: String,
    state: LibraryUiState,
    grid: LazyGridState,
    title: String,
    gutter: Dp,
    wide: Boolean,
    onBack: (() -> Unit)?,
    onOpenCollection: (String) -> Unit,
    actions: LibraryBookActions,
    onImport: () -> Unit,
    headerActions: @Composable RowScope.() -> Unit,
) {
    val books = state.page(key)
    val collections = if (key == LibraryTabKeys.DEFAULT) state.collections else emptyList()
    val large = onBack == null
    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    // Over the navigation bar the page already ends above the gesture area.
    val navBottom = if (LocalYomuNavigationBarShown.current) {
        0.dp
    } else {
        WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    }
    val bottom = navBottom + 24.dp + if (state.selectionMode) SelectionBarHeight else 0.dp
    val list = state.viewMode == LibraryViewMode.List
    val small = state.viewMode == LibraryViewMode.CompactGrid || state.viewMode == LibraryViewMode.CoverOnlyGrid

    Column(Modifier.fillMaxSize()) {
        if (!large) PageHeader(title = title, onBack = onBack, scrolledUnder = { grid.canScrollBackward }, actions = headerActions)
        Box(Modifier.weight(1f)) {
            if (state.isLoading) {
                LibrarySkeleton(PaddingValues(start = gutter, end = gutter, top = statusTop + 100.dp))
            } else {
                LazyVerticalGrid(
                    state = grid,
                    columns = when {
                        list && !wide -> GridCells.Fixed(1)
                        list -> GridCells.Adaptive(360.dp)
                        !wide -> GridCells.Fixed(if (small) 3 else 2)
                        else -> yomuSteadyAdaptiveCells(minSize = if (small) 108.dp else 148.dp)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { testTagsAsResourceId = true }
                        .testTag("library-grid"),
                    contentPadding = PaddingValues(start = gutter, end = gutter, top = if (large) statusTop else 12.dp, bottom = bottom),
                    horizontalArrangement = Arrangement.spacedBy(if (small) 18.dp else 24.dp),
                    verticalArrangement = Arrangement.spacedBy(if (list) 0.dp else 26.dp),
                ) {
                    if (large) {
                        item(key = "title", span = { GridItemSpan(maxLineSpan) }, contentType = "title") {
                            StackTitleRow(title, Modifier.bleedHorizontally(gutter), gutter = gutter, endPadding = gutter - 12.dp, actions = headerActions)
                        }
                    }
                    if (books.isEmpty() && collections.isEmpty()) {
                        item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                            EmptyShelf(state.tab(key), Modifier.padding(top = 96.dp))
                        }
                    }
                    // Named once there are collections for it to stand beside.
                    if (collections.isNotEmpty() && books.isNotEmpty()) {
                        item(key = "default", span = { GridItemSpan(maxLineSpan) }, contentType = "heading") {
                            Text(
                                text = state.tab(key)?.label.orEmpty(),
                                style = StackType.Section,
                                color = YomuTheme.stack.ink,
                                modifier = Modifier.padding(top = 4.dp).semantics { heading() },
                            )
                        }
                    }
                    items(books, key = { it.id }, contentType = { state.viewMode }) { book ->
                        // Re-sorting slides covers to their new places.
                        val place = Modifier.animateItem(
                            fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                            placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                            fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                        )
                        val selected = book.id in state.selectedIds
                        if (list) {
                            BookListRow(book, actions, place, selected = selected, selecting = state.selectionMode)
                        } else {
                            BookCell(book, actions, place, selected = selected, selecting = state.selectionMode, small = small)
                        }
                    }
                    if (state.small && key == LibraryTabKeys.DEFAULT && !list && !state.selectionMode) {
                        item(key = "import", contentType = "import") { ImportCell(onImport) }
                    }
                    collections.forEach { collection ->
                        item(key = collection.key, span = { GridItemSpan(maxLineSpan) }, contentType = "collection") {
                            CollectionShelf(
                                label = collection.label,
                                books = state.page(collection.key),
                                state = state,
                                actions = actions,
                                coverWidth = if (small) 104.dp else 140.dp,
                                gutter = gutter,
                                onOpen = { onOpenCollection(collection.key) },
                                modifier = Modifier
                                    .bleedHorizontally(gutter)
                                    .animateItem(
                                        fadeInSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                                        placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                                        fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    ),
                            )
                        }
                    }
                }
            }
            if (large && !state.isLoading) {
                val fade = with(LocalDensity.current) { StackHeaderFadeDistance.toPx() }
                GridHeaderSnap(grid, fade)
                StackCompactHeader(
                    title = title,
                    progress = remember(grid, fade) { { grid.headerScroll(fade) / fade } },
                    gutter = gutter,
                    endPadding = gutter - 12.dp,
                    actions = headerActions,
                )
            }
        }
    }
}

/** How far the large title has scrolled away, up to [fade]. */
private fun LazyGridState.headerScroll(fade: Float): Float = if (firstVisibleItemIndex > 0) fade else firstVisibleItemScrollOffset.toFloat().coerceIn(0f, fade)

/** Never rests with the large title and the compact header both half shown: settles to the nearer. */
@Composable
private fun GridHeaderSnap(grid: LazyGridState, fade: Float) {
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(grid, fade) {
        snapshotFlow { grid.isScrollInProgress }.collect { scrolling ->
            val at = grid.headerScroll(fade)
            if (!scrolling && at > 0f && at < fade) grid.animateScrollBy(if (at < fade / 2f) -at else fade - at, spring)
        }
    }
}

/** A page with a way back: 48dp arrow, its name, its actions; pinned. */
@Composable
private fun PageHeader(
    title: String,
    onBack: () -> Unit,
    scrolledUnder: () -> Boolean,
    actions: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .yomuPinnedHeaderRule(scrolledUnder)
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            // Under the row of places on a wide window, which stays.
            .padding(top = LocalStackPlacesHeight.current ?: 0.dp)
            .heightIn(min = if (LocalStackPlacesHeight.current == null) 64.dp else 56.dp)
            .padding(horizontal = if (LocalStackPlacesHeight.current == null) 12.dp else 28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        YomuBackButton(onClick = onBack)
        Text(
            text = title,
            style = StackType.PageBar,
            color = YomuTheme.stack.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() },
        )
        actions()
    }
}

/** One of the reader's collections in the library: its name, which opens it, over a row of its covers. */
@Composable
private fun CollectionShelf(
    label: String,
    books: List<LibraryBook>,
    state: LibraryUiState,
    actions: LibraryBookActions,
    coverWidth: Dp,
    gutter: Dp,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        RowHeading(label, gutter, onOpen)
        if (books.isEmpty()) {
            Text("No books yet", style = StackType.Value, color = YomuTheme.stack.muted, modifier = Modifier.padding(horizontal = gutter))
        } else {
            LazyRow(
                // Room at the bottom for the covers' shadow and captions.
                contentPadding = PaddingValues(start = gutter, end = gutter, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                items(books, key = { it.id }) { book ->
                    // The padding is room for the cover's shadow and its mark, which the row would clip.
                    BookCell(
                        book,
                        actions,
                        Modifier.width(coverWidth).padding(top = 6.dp).animateItem(placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
                        selected = book.id in state.selectedIds,
                        selecting = state.selectionMode,
                        small = coverWidth < 120.dp,
                    )
                }
            }
        }
    }
}

private enum class MenuPage { Main, Sort, View }

/** Search, import, and the library's one menu: select, sort and view. */
@Composable
private fun RowScope.LibraryHeaderActions(
    state: LibraryUiState,
    onSearch: () -> Unit,
    onImport: () -> Unit,
    onSelect: () -> Unit,
    onSortModeChange: (SortMode) -> Unit,
    onViewModeChange: (LibraryViewMode) -> Unit,
    onEditCollections: () -> Unit,
) {
    val ink = YomuTheme.stack.ink
    var open by remember { mutableStateOf<MenuPage?>(null) }
    fun act(action: () -> Unit) {
        open = null
        action()
    }
    YomuIconButton(StackIcons.Search, contentDescription = "Search", onClick = onSearch, tint = ink)
    YomuIconButton(StackIcons.Add, contentDescription = "Import books", onClick = onImport, tint = ink)
    Box {
        YomuIconButton(StackIcons.MoreHoriz, contentDescription = "Library menu", onClick = { open = MenuPage.Main }, tint = ink)
        // The page last shown stays while the menu closes.
        val shown = remember { arrayOf(MenuPage.Main) }
        open?.let { shown[0] = it }
        YomuMenu(expanded = open != null, onDismiss = { open = null }) {
            when (shown[0]) {
                MenuPage.Main -> {
                    YomuMenuItem("Select", onClick = { act(onSelect) })
                    YomuMenuItem("Sort", value = state.sortMode.menuLabel, onClick = { open = MenuPage.Sort })
                    YomuMenuItem("View", value = state.viewMode.menuLabel, onClick = { open = MenuPage.View })
                    YomuMenuItem("Edit collections", onClick = { act(onEditCollections) })
                }

                MenuPage.Sort -> SortMode.entries.forEach { mode ->
                    YomuMenuItem(mode.menuLabel, selected = mode == state.sortMode, onClick = { act { onSortModeChange(mode) } })
                }

                MenuPage.View -> ViewChoices.forEach { mode ->
                    YomuMenuItem(
                        mode.menuLabel,
                        selected = mode.menuLabel == state.viewMode.menuLabel,
                        onClick = { act { onViewModeChange(mode) } },
                    )
                }
            }
        }
    }
}

private val ViewChoices = listOf(LibraryViewMode.ComfortableGrid, LibraryViewMode.CompactGrid, LibraryViewMode.List)

private val SortMode.menuLabel: String get() = if (this == SortMode.Unread) "Least read" else label

private val LibraryViewMode.menuLabel: String
    get() = when (this) {
        LibraryViewMode.ComfortableGrid -> "Covers"
        LibraryViewMode.CompactGrid, LibraryViewMode.CoverOnlyGrid -> "Small covers"
        LibraryViewMode.List -> "List"
    }
