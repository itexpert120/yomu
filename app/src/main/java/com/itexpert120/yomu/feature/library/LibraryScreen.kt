@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.app.navigation.LocalYomuNavigationBarShown
import com.itexpert120.yomu.app.navigation.LocalYomuSidebarShown
import com.itexpert120.yomu.core.designsystem.LocalYomuWidthMove
import com.itexpert120.yomu.core.designsystem.StackCompactHeader
import com.itexpert120.yomu.core.designsystem.StackHeaderFadeDistance
import com.itexpert120.yomu.core.designsystem.StackTitleRow
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuAppSurface
import com.itexpert120.yomu.core.designsystem.YomuBackButton
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonEmphasis
import com.itexpert120.yomu.core.designsystem.YomuIconButton
import com.itexpert120.yomu.core.designsystem.YomuMenu
import com.itexpert120.yomu.core.designsystem.YomuMenuItem
import com.itexpert120.yomu.core.designsystem.YomuPageStack
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.bleedHorizontally
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.yomuFadeThroughEnter
import com.itexpert120.yomu.core.designsystem.yomuFadeThroughExit
import com.itexpert120.yomu.core.designsystem.yomuPinnedHeaderRule
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.designsystem.yomuSteadyAdaptiveCells
import com.itexpert120.yomu.core.model.LibraryViewMode
import com.itexpert120.yomu.core.model.ManualStatus
import com.itexpert120.yomu.core.model.SortMode
import com.itexpert120.yomu.data.collections.LibraryTabKeys
import com.itexpert120.yomu.feature.collections.ManageTabsSheet
import com.itexpert120.yomu.feature.collections.NewCollectionDialog
import com.itexpert120.yomu.feature.collections.OrganizeSheet

/** The library's pages on a phone: every book, the list of collections, or one collection. */
private const val RootPage = "root"
private const val CollectionsPage = "collections"

/**
 * The library: every book as covers (or rows), and its collections. On a phone the collections are a
 * page of their own, each opening the same grid; beside the sidebar, which lists them, the
 * library is the one page of whatever collection is picked there.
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
    onShowCollections: () -> Unit,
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
    var newCollection by rememberSaveable { mutableStateOf(false) }
    // The books the remove dialog asks about: one from its menu, or the picked ones.
    var removing by remember { mutableStateOf<Removing?>(null) }
    // One scroll position per collection, so going back finds each where it was.
    val gridStates = remember { mutableMapOf<String, LazyGridState>() }
    val selecting = state.selectionMode
    val sidebar = LocalYomuSidebarShown.current

    val bookActions = LibraryBookActions(
        onOpen = { onOpenDetails(it.id) },
        onOrganize = { onOrganize(it.id) },
        onMarkFinished = { book, finished -> onMarkFinished(finished, book.id) },
        onRemove = { removing = Removing(it.id, listOf(it.title)) },
        onToggleSelect = { onToggleSelect(it.id) },
    )

    YomuAppSurface {
        val fullExtra = with(LocalDensity.current) { LocalYomuWidthMove.current.fullExtra().toDp() }
        // From the full width, so the gutter and density are the same beside a book pane.
        val wide = YomuWidthClass.fromWidth(maxWidth + fullExtra).isWide || sidebar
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
                onShowCollections = onShowCollections.takeIf { !child && !sidebar },
                actions = bookActions,
                onImport = onImport,
                headerActions = {
                    LibraryHeaderActions(
                        state = state,
                        onSearch = onOpenSearch,
                        onImport = onImport,
                        onSelect = onEnterSelection,
                        onSortModeChange = onSortModeChange,
                        onViewModeChange = onViewModeChange,
                        onEditCollections = { editCollections = true }.takeIf { sidebar },
                    )
                },
            )
        }
        val shelf = state.place.shelf
        when {
            !state.isLoading && state.totalCount == 0 -> Column(Modifier.fillMaxSize()) {
                Box(Modifier.windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)) { StackTitleRow("Library", gutter = gutter) }
                EmptyLibrary(onImport, onHaveSyncWords, Modifier.weight(1f))
            }

            sidebar -> {
                BackHandler(enabled = shelf != null && shelf != LibraryTabKeys.DEFAULT) { onOpenShelf(LibraryTabKeys.DEFAULT) }
                AnimatedContent(
                    targetState = shelf ?: LibraryTabKeys.DEFAULT,
                    transitionSpec = { yomuFadeThroughEnter() togetherWith yomuFadeThroughExit() },
                    label = "librarySidebarShelf",
                ) { shelfPage(it, false) }
            }

            else -> YomuPageStack(
                page = when {
                    state.place.collections -> CollectionsPage
                    else -> shelf ?: RootPage
                },
                root = RootPage,
                onBack = onLibraryBack,
            ) { page ->
                when (page) {
                    RootPage -> shelfPage(LibraryTabKeys.DEFAULT, false)

                    CollectionsPage -> YomuPageStack(
                        page = shelf.takeIf { state.place.collections } ?: RootPage,
                        root = RootPage,
                        onBack = onLibraryBack,
                    ) { inner ->
                        if (inner == RootPage) {
                            CollectionsPage(
                                state = state,
                                gutter = gutter,
                                onBack = onLibraryBack,
                                onOpen = onOpenShelf,
                                onEdit = { editCollections = true },
                                onNew = { newCollection = true },
                            )
                        } else {
                            shelfPage(inner, true)
                        }
                    }

                    else -> shelfPage(page, true)
                }
            }
        }

        // After the pages, so it wins over their back.
        BackHandler(enabled = selecting, onBack = onExitSelection)

        val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
        AnimatedVisibility(visible = selecting, enter = fadeIn(fade), exit = fadeOut(fade), modifier = Modifier.align(Alignment.TopCenter)) {
            LibrarySelectionHeader(
                selectedCount = state.selectedIds.size,
                allSelected = state.allSelected,
                onExitSelection = onExitSelection,
                onSelectAll = onSelectAll,
                onDeselectAll = onDeselectAll,
                gutter = gutter,
            )
        }
        AnimatedVisibility(visible = selecting, enter = fadeIn(fade), exit = fadeOut(fade), modifier = Modifier.align(Alignment.BottomCenter)) {
            LibrarySelectionBar(
                enabled = state.selectedIds.isNotEmpty(),
                onOrganize = { onOrganize(null) },
                onMarkFinished = { onMarkFinished(true, null) },
                onMarkUnread = { onMarkFinished(false, null) },
                onRemove = { removing = Removing(null, state.selectedTitles) },
            )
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

    if (newCollection) NewCollectionDialog(onCreate = onCreateCollection, onDismiss = { newCollection = false })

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
    onShowCollections: (() -> Unit)?,
    actions: LibraryBookActions,
    onImport: () -> Unit,
    headerActions: @Composable RowScope.() -> Unit,
) {
    val books = state.page(key)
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
                            Column {
                                StackTitleRow(title, Modifier.bleedHorizontally(gutter), gutter = gutter, endPadding = gutter - 12.dp, actions = headerActions)
                                if (onShowCollections != null) CollectionsEntry(onShowCollections)
                            }
                        }
                    }
                    if (books.isEmpty()) {
                        item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                            EmptyShelf(state.tab(key), Modifier.padding(top = 96.dp))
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
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp),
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

@Composable
private fun CollectionsEntry(onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .yomuPressable(onClick = onClick, role = Role.Button, shape = RoundedCornerShape(16.dp), pressOutset = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Collections", style = StackType.Row, color = stack.ink, modifier = Modifier.weight(1f))
        Icon(StackIcons.KeyboardArrowRight, contentDescription = null, tint = stack.muted, modifier = Modifier.size(24.dp))
    }
}

/** A collection: its newest books fanned out, its name, and how many it holds. */
@Composable
private fun CollectionRow(label: String, count: Int, books: List<LibraryBook>, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 112.dp)
            .yomuPressable(onClick = onClick, role = Role.Button, shape = RoundedCornerShape(20.dp), pressOutset = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        CoverFan(books)
        Column(Modifier.weight(1f)) {
            Text(label, style = StackType.Section, color = stack.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (count == 1) "1 book" else "$count books", style = StackType.Value, color = stack.muted, modifier = Modifier.padding(top = 2.dp))
        }
        Icon(StackIcons.KeyboardArrowRight, contentDescription = null, tint = stack.faint, modifier = Modifier.size(20.dp))
    }
}

/** Up to three covers, each behind and beside the one before it. An empty collection shows a blank one. */
@Composable
private fun CoverFan(books: List<LibraryBook>) {
    val stack = YomuTheme.stack
    Box(Modifier.width(116.dp).height(90.dp).clearAndSetSemantics { }) {
        if (books.isEmpty()) {
            Box(Modifier.width(60.dp).height(90.dp).background(stack.raised, YomuShapeTokens.cover))
        }
        books.take(3).asReversed().forEachIndexed { index, book ->
            val back = books.take(3).lastIndex - index
            BookCoverImage(
                book,
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = 30.dp * back)
                    .width(60.dp - 7.dp * back)
                    .stackCoverShadow(),
                described = false,
            )
        }
    }
}

@Composable
private fun CollectionsPage(
    state: LibraryUiState,
    gutter: Dp,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onEdit: () -> Unit,
    onNew: () -> Unit,
) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        PageHeader(title = "Collections", onBack = onBack, scrolledUnder = { scroll.canScrollBackward }) {
            YomuButton(text = "Edit", onClick = onEdit, emphasis = YomuButtonEmphasis.Ghost)
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = gutter).padding(bottom = 24.dp)) {
            state.tabs.forEach { tab -> CollectionRow(tab.label, tab.count, state.page(tab.key)) { onOpen(tab.key) } }
            YomuButton(
                text = "New collection",
                onClick = onNew,
                emphasis = YomuButtonEmphasis.Secondary,
                modifier = Modifier.padding(top = 20.dp).widthIn(max = 420.dp).fillMaxWidth(),
            )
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
    onEditCollections: (() -> Unit)?,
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
                    if (onEditCollections != null) YomuMenuItem("Edit collections", onClick = { act(onEditCollections) })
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
