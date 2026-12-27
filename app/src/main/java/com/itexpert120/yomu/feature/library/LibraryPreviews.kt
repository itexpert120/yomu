package com.itexpert120.yomu.feature.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuThemeMode
import com.itexpert120.yomu.core.model.LibraryViewMode
import com.itexpert120.yomu.data.collections.LibraryTab
import com.itexpert120.yomu.data.collections.LibraryTabKeys

private fun book(id: Int, title: String, author: String, progress: Float, color: Long) = LibraryBook(
    id = "$id",
    title = title,
    shortTitle = title,
    author = author,
    authorLastName = author.substringAfterLast(' ').uppercase(),
    progress = progress,
    coverImagePath = null,
    coverColors = listOf(Color(color)),
    lastOpenedAt = 0,
    series = null,
)

private val Books = listOf(
    book(1, "Moby Dick", "Herman Melville", 0.34f, 0xFF2F4858),
    book(2, "Pride and Prejudice", "Jane Austen", 0.61f, 0xFF7A4B4B),
    book(3, "The Count of Monte Cristo", "Alexandre Dumas", 0.08f, 0xFF3D5A40),
    book(4, "Emma", "Jane Austen", 0f, 0xFF6B5B7B),
    book(5, "Dracula", "Bram Stoker", 1f, 0xFF4A4A4A),
)

private val Sample = LibraryUiState(
    isLoading = false,
    totalCount = Books.size,
    current = Books[0],
    timeLeft = mapOf("1" to "7 h left"),
    reading = Books.subList(1, 3),
    toRead = Books.subList(3, 4),
    chapters = mapOf("1" to "Chapter 32"),
    tabs = listOf(LibraryTab(LibraryTabKeys.DEFAULT, "Default", 2), LibraryTab(LibraryTabKeys.collection("1"), "Classics", 3, isCollection = true)),
    pages = listOf(LibraryPage(LibraryTabKeys.DEFAULT, Books.drop(3)), LibraryPage(LibraryTabKeys.collection("1"), Books.take(3))),
)

@Composable
private fun Library(state: LibraryUiState, mode: YomuThemeMode = YomuThemeMode.Light) = YomuDesignTheme(themeMode = mode) {
    LibraryScreen(
        state = state,
        onOpenDetails = {},
        onImport = {},
        onOpenSearch = {},
        onCloseSearch = {},
        onSearchQueryChange = {},
        onRememberSearch = {},
        onForgetSearch = {},
        onSortModeChange = {},
        onViewModeChange = {},
        onOpenShelf = {},
        onLibraryBack = {},
        onEnterSelection = {},
        onToggleSelect = {},
        onExitSelection = {},
        onSelectAll = {},
        onDeselectAll = {},
        onOrganize = {},
        onMarkFinished = { _, _ -> },
        onRemove = {},
    )
}

@Composable
private fun Home(state: LibraryUiState, mode: YomuThemeMode = YomuThemeMode.Light) = YomuDesignTheme(themeMode = mode) {
    HomeScreen(state = state, onOpenReader = {}, onOpenDetails = {}, onOpenShelf = {}, onImport = {}, onOpenSettings = {})
}

@Preview(name = "Home", widthDp = 390, heightDp = 844)
@Composable
private fun HomePreview() = Home(Sample)

@Preview(name = "Home, dark tablet", widthDp = 1032, heightDp = 800)
@Composable
private fun HomeTabletPreview() = Home(Sample, YomuThemeMode.Dark)

@Preview(name = "Home, first run", widthDp = 390, heightDp = 844)
@Composable
private fun HomeEmptyPreview() = Home(LibraryUiState(isLoading = false))

@Preview(name = "Library", widthDp = 390, heightDp = 844)
@Composable
private fun LibraryPreview() = Library(Sample)

@Preview(name = "Library, list, dark", widthDp = 390, heightDp = 844)
@Composable
private fun LibraryListPreview() = Library(Sample.copy(viewMode = LibraryViewMode.List), YomuThemeMode.Dark)

@Preview(name = "One collection", widthDp = 390, heightDp = 844)
@Composable
private fun CollectionsPreview() = Library(Sample.copy(place = LibraryPlace(shelf = LibraryTabKeys.collection("1"))))

@Preview(name = "Selecting", widthDp = 390, heightDp = 844)
@Composable
private fun SelectingPreview() = Library(Sample.copy(selectionMode = true, selectedIds = setOf("1", "3")))
