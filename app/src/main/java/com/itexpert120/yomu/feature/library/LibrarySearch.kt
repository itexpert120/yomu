package com.itexpert120.yomu.feature.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.LocalYomuSheetBottomInset
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBottomSheet
import com.itexpert120.yomu.core.designsystem.YomuEmptyState
import com.itexpert120.yomu.core.designsystem.YomuIconButton
import com.itexpert120.yomu.core.designsystem.YomuSheetHeader
import com.itexpert120.yomu.core.designsystem.YomuTextField
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.designsystem.yomuScrollEdgeRule
import com.itexpert120.yomu.core.designsystem.yomuSheetHeight

/** Library search: a tall sheet that opens ready to type, over every book whatever page is open. */
@Composable
internal fun LibrarySearchSheet(
    state: LibraryUiState,
    actions: LibraryBookActions,
    onQueryChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onForget: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    YomuBottomSheet(visible = state.searchActive, onDismiss = onDismiss, scrollable = false, tall = true) { dismiss ->
        Column(Modifier.yomuSheetHeight(fill = true)) {
            YomuSheetHeader(title = "Search", onClose = dismiss)
            // Kept here as well: the state comes back a moment later, which would undo fast typing.
            var text by remember { mutableStateOf(state.searchQuery) }
            val type = { value: String ->
                text = value
                onQueryChange(value)
            }
            SearchField(text, type, onSubmit)
            val query = state.searchQuery.trim()
            when {
                query.isEmpty() -> RecentSearches(state.recentSearches, type, onForget)

                state.results.isEmpty() -> YomuEmptyState(
                    title = "No matches",
                    body = "Nothing in your library is called “$query”.",
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                )

                else -> SearchResults(state, query, actions)
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onSubmit: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Opens focused, keyboard up. The field attaches during this frame's layout; focus after it.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    YomuTextField(
        value = query,
        onValueChange = onQueryChange,
        label = "Search your library",
        placeholder = "Title or author",
        showLabel = false,
        leadingIcon = StackIcons.Search,
        imeAction = ImeAction.Search,
        onImeAction = {
            onSubmit(query)
            focusManager.clearFocus()
        },
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp).focusRequester(focus),
    )
}

@Composable
private fun ColumnScope.SearchResults(state: LibraryUiState, query: String, actions: LibraryBookActions) {
    val list = rememberLazyListState()
    // Scrolling the results means the user is done typing: drop the keyboard so it doesn't cover them.
    val focusManager = LocalFocusManager.current
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.collect { if (it) focusManager.clearFocus() }
    }
    LazyColumn(
        state = list,
        modifier = Modifier
            .weight(1f)
            .yomuScrollEdgeRule(top = list.canScrollBackward)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentPadding = PaddingValues(top = 8.dp, bottom = LocalYomuSheetBottomInset.current),
    ) {
        items(state.results, key = { it.id }) { book ->
            BookListRow(book = book, actions = actions, title = book.title.emphasizing(query))
        }
    }
}

/** Bolds every case-insensitive occurrence of [query]. */
private fun String.emphasizing(query: String): AnnotatedString = buildAnnotatedString {
    append(this@emphasizing)
    if (query.isEmpty()) return@buildAnnotatedString
    var from = 0
    while (true) {
        val at = this@emphasizing.indexOf(query, startIndex = from, ignoreCase = true)
        if (at < 0) break
        addStyle(SpanStyle(fontWeight = FontWeight.Bold), at, at + query.length)
        from = at + query.length
    }
}

@Composable
private fun RecentSearches(recent: List<String>, onPick: (String) -> Unit, onForget: (String) -> Unit) {
    val stack = YomuTheme.stack
    Column(Modifier.padding(top = 8.dp)) {
        recent.forEach { term ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .yomuPressable(onClick = { onPick(term) }, role = Role.Button, shape = RoundedCornerShape(16.dp), pressOutset = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = term,
                    style = StackType.Row,
                    color = stack.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                YomuIconButton(
                    icon = StackIcons.Close,
                    contentDescription = "Remove $term from recent",
                    onClick = { onForget(term) },
                    tint = stack.muted,
                    modifier = Modifier.offset(x = 12.dp),
                )
            }
        }
    }
}
