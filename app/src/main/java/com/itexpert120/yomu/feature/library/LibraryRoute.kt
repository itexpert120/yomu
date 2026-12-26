package com.itexpert120.yomu.feature.library

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.app.navigation.LocalYomuContentReady

/**
 * Stateful entry point for the library: binds [LibraryViewModel], owns the SAF import launcher,
 * and forwards navigation intents up. The screen itself ([LibraryScreen]) stays stateless.
 */
@Composable
fun LibraryRoute(
    onOpenReader: (String) -> Unit,
    onOpenDetails: (String) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit = {},
    onHaveSyncWords: (() -> Unit)? = null,
    // Opens search or the import picker once; [onEntryActionHandled] then clears it.
    entryAction: LibraryEntryAction? = null,
    onEntryActionHandled: () -> Unit = {},
) {
    val viewModel: LibraryViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Selection swaps the navigation bar for its toolbar, and search takes the whole screen.
    val barHidden = state.selectionMode || state.searchActive
    LaunchedEffect(barHidden) { onSelectionModeChange(barHidden) }
    // The splash stays up until the library has its books, so the first frame it hands over to is
    // the real library (pile and shelf in place) rather than a skeleton that then swaps.
    val contentReady = LocalYomuContentReady.current
    LaunchedEffect(state.isLoading) { if (!state.isLoading) contentReady() }
    LaunchedEffect(state.isLoading, state.continueReading?.id) {
        if (!state.isLoading) viewModel.onLibraryShown(state.continueReading?.id)
    }
    DisposableEffect(Unit) { onDispose { onSelectionModeChange(false) } }

    // The picker returns one or many EPUBs; the use case copies them immediately, so a temporary
    // read grant is enough (no persistable permission needed).
    val safLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val uris = buildList {
                data?.clipData?.let { clip ->
                    for (i in 0 until clip.itemCount) add(clip.getItemAt(i).uri)
                }
                data?.data?.let { add(it) }
            }
            viewModel.onImport(uris)
        }
    }
    fun openImportPicker() = safLauncher.launch(
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/epub+zip"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        },
    )

    // Once the library has its books, so search opens over the real shelf.
    LaunchedEffect(entryAction, state.isLoading) {
        val action = entryAction ?: return@LaunchedEffect
        if (state.isLoading) return@LaunchedEffect
        viewModel.onExitSelection()
        when (action) {
            LibraryEntryAction.Search -> viewModel.onOpenSearch()
            LibraryEntryAction.Import -> openImportPicker()
        }
        onEntryActionHandled()
    }

    LibraryScreen(
        onHaveSyncWords = onHaveSyncWords,
        state = state,
        onSearchToggle = viewModel::onSearchToggle,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onSortModeChange = viewModel::onSortModeChange,
        onViewModeChange = viewModel::onViewModeChange,
        onPortraitGridColumnsChange = viewModel::onPortraitGridColumnsChange,
        onLandscapeGridColumnsChange = viewModel::onLandscapeGridColumnsChange,
        onOpenReader = onOpenReader,
        onOpenDetails = onOpenDetails,
        onEnterSelection = viewModel::onEnterSelection,
        onToggleSelect = viewModel::onToggleSelect,
        onExitSelection = viewModel::onExitSelection,
        onSelectAll = viewModel::onSelectAll,
        onDeselectAll = viewModel::onDeselectAll,
        onRemoveSelected = viewModel::onRemoveSelected,
        onMarkSelectedRead = viewModel::onMarkSelectedRead,
        onMarkSelectedUnread = viewModel::onMarkSelectedUnread,
        onRetryImport = viewModel::onRetryImport,
        onSelectTab = viewModel::onSelectTab,
        onCreateCollection = viewModel::onCreateCollection,
        onRenameCollection = viewModel::onRenameCollection,
        onDeleteCollection = viewModel::onDeleteCollection,
        onReorderTabs = viewModel::onReorderTabs,
        onSetTabHidden = viewModel::onSetTabHidden,
        onSetSelectedInCollection = viewModel::onSetSelectedInCollection,
        onSetSelectedStatus = viewModel::onSetSelectedStatus,
        onOrganizeOpened = viewModel::onOrganizeOpened,
        onOrganizeClosed = viewModel::onOrganizeClosed,
        onSearchEverywhere = viewModel::onSearchEverywhere,
        onRememberSearch = viewModel::onRememberSearch,
        onForgetSearch = viewModel::onForgetSearch,
        onImport = ::openImportPicker,
    )
}

/** What the library was opened to do from outside it (a launcher quick action). */
enum class LibraryEntryAction { Search, Import }
