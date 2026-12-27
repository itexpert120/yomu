package com.itexpert120.yomu.feature.library

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.itexpert120.yomu.app.navigation.LocalYomuContentReady

/** Home, over the same [viewModel] as the library: it is the start screen, so it also lets the splash go. */
@Composable
fun HomeRoute(
    viewModel: LibraryViewModel,
    onOpenReader: (String) -> Unit,
    onOpenDetails: (String) -> Unit,
    onOpenShelf: (String) -> Unit,
    onHaveSyncWords: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The splash stays up until the library has its books, so the first frame it hands over to is real.
    val contentReady = LocalYomuContentReady.current
    LaunchedEffect(state.isLoading) { if (!state.isLoading) contentReady() }
    LaunchedEffect(state.isLoading, state.current?.id) {
        if (!state.isLoading) viewModel.onLibraryShown(state.current?.id)
    }
    HomeScreen(
        state = state,
        onOpenReader = onOpenReader,
        onOpenDetails = onOpenDetails,
        onOpenShelf = onOpenShelf,
        onImport = rememberImportPicker(viewModel::onImport),
        onRetryImport = viewModel::onRetryImport,
        onHaveSyncWords = onHaveSyncWords,
        onOpenSettings = onOpenSettings,
    )
}

/** Stateful entry point for the library: binds [viewModel] and forwards navigation up. */
@Composable
fun LibraryRoute(
    viewModel: LibraryViewModel,
    onOpenDetails: (String) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit = {},
    onHaveSyncWords: (() -> Unit)? = null,
    // Opens search or the import picker once; [onEntryActionHandled] then clears it.
    entryAction: LibraryEntryAction? = null,
    onEntryActionHandled: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Selecting swaps the navigation bar for the selection's own.
    LaunchedEffect(state.selectionMode) { onSelectionModeChange(state.selectionMode) }
    DisposableEffect(Unit) { onDispose { onSelectionModeChange(false) } }
    val openImportPicker = rememberImportPicker(viewModel::onImport)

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
        state = state,
        onOpenDetails = onOpenDetails,
        onImport = openImportPicker,
        onOpenSearch = viewModel::onOpenSearch,
        onCloseSearch = viewModel::onCloseSearch,
        onSearchQueryChange = viewModel::onSearchQueryChange,
        onRememberSearch = viewModel::onRememberSearch,
        onForgetSearch = viewModel::onForgetSearch,
        onSortModeChange = viewModel::onSortModeChange,
        onViewModeChange = viewModel::onViewModeChange,
        onShowCollections = viewModel::onShowCollections,
        onOpenShelf = { viewModel.onOpenShelf(it, fromCollections = state.place.collections) },
        onLibraryBack = viewModel::onLibraryBack,
        onEnterSelection = viewModel::onEnterSelection,
        onToggleSelect = viewModel::onToggleSelect,
        onExitSelection = viewModel::onExitSelection,
        onSelectAll = viewModel::onSelectAll,
        onDeselectAll = viewModel::onDeselectAll,
        onOrganize = viewModel::onOrganize,
        onMarkFinished = viewModel::onMarkFinished,
        onRemove = viewModel::onRemove,
        onRetryImport = viewModel::onRetryImport,
        onCreateCollection = viewModel::onCreateCollection,
        onRenameCollection = viewModel::onRenameCollection,
        onDeleteCollection = viewModel::onDeleteCollection,
        onReorderTabs = viewModel::onReorderTabs,
        onSetTabHidden = viewModel::onSetTabHidden,
        onSetOrganizedInCollection = viewModel::onSetOrganizedInCollection,
        onSetOrganizedStatus = viewModel::onSetOrganizedStatus,
        onOrganizeClosed = viewModel::onOrganizeClosed,
        onHaveSyncWords = onHaveSyncWords,
    )
}

/**
 * Opens the system file picker for one or many EPUBs. The import copies them at once, so a
 * temporary read grant is enough (no persistable permission needed).
 */
@Composable
private fun rememberImportPicker(onPicked: (List<Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            onPicked(
                buildList {
                    data?.clipData?.let { clip -> for (i in 0 until clip.itemCount) add(clip.getItemAt(i).uri) }
                    data?.data?.let { add(it) }
                },
            )
        }
    }
    return remember(launcher) {
        {
            launcher.launch(
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/epub+zip"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                },
            )
        }
    }
}

/** What the library was opened to do from outside it (a launcher quick action). */
enum class LibraryEntryAction { Search, Import }
