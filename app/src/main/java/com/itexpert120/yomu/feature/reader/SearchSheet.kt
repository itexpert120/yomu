package com.itexpert120.yomu.feature.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.core.designsystem.LocalYomuSheetBottomInset
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBottomSheet
import com.itexpert120.yomu.core.designsystem.YomuNotice
import com.itexpert120.yomu.core.designsystem.YomuNoticeTone
import com.itexpert120.yomu.core.designsystem.YomuSheetHeader
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuScrollEdgeRule
import com.itexpert120.yomu.core.designsystem.yomuSheetHeight
import com.itexpert120.yomu.core.reader.ReaderSearchResult

/**
 * Search in the book, on a tall sheet that opens at the same height whatever it holds and stays
 * above the keyboard. Its header is the search field, with the close × at the end. Below it the
 * live state: a hint before the first search, searching (2dp line), an error, no matches (with a
 * way out to the web) or the ruled results, each showing its chapter over the passage with the
 * match marked as a highlight.
 */
@Composable
internal fun ReaderSearchSheet(
    visible: Boolean,
    searchQuery: String,
    searchResults: List<ReaderSearchResult>,
    searchInProgress: Boolean,
    searchError: String?,
    searchPerformed: Boolean,
    recent: List<String> = emptyList(),
    onSearchRecent: (String) -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onJumpToSearchResult: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    YomuBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        scrollable = false,
        tall = true,
        horizontalContentPadding = 0.dp,
        showScrollEdgeShadow = false,
    ) { dismiss ->
        ReaderSearchSheetContent(
            searchQuery = searchQuery,
            searchResults = searchResults,
            searchInProgress = searchInProgress,
            searchError = searchError,
            searchPerformed = searchPerformed,
            recent = recent,
            onSearchRecent = onSearchRecent,
            onSearchQueryChange = onSearchQueryChange,
            onSubmitSearch = onSubmitSearch,
            onJumpToSearchResult = onJumpToSearchResult,
            dismiss = dismiss,
        )
    }
}

/** The search sheet's body, separate from its sheet so it can be previewed. */
@Composable
internal fun ReaderSearchSheetContent(
    searchQuery: String,
    searchResults: List<ReaderSearchResult>,
    searchInProgress: Boolean,
    searchError: String?,
    searchPerformed: Boolean,
    recent: List<String> = emptyList(),
    onSearchRecent: (String) -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onJumpToSearchResult: (String) -> Unit,
    dismiss: () -> Unit,
) {
    val stack = YomuTheme.stack
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    // Opening search means the user wants to type: focus the field (unless results are already
    // showing, e.g. when returning to a previous search).
    LaunchedEffect(Unit) { if (searchQuery.isEmpty()) focusRequester.requestFocus() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .yomuSheetHeight(fill = true),
    ) {
        YomuSheetHeader(title = "Search", onClose = dismiss, modifier = Modifier.padding(horizontal = YomuTheme.space.lg))
        ReaderFilterField(
            query = searchQuery,
            onQueryChange = onSearchQueryChange,
            placeholder = "Search this book",
            onSearch = {
                onSubmitSearch()
                // Drop the keyboard so the results list has the room.
                focusManager.clearFocus()
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = YomuTheme.space.lg)
                .padding(top = 6.dp, bottom = YomuTheme.space.xs)
                .focusRequester(focusRequester),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            when {
                searchInProgress -> ReaderLoadingBlock("Searching the whole book…")

                searchError != null -> YomuNotice(
                    text = searchError,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = YomuTheme.space.lg),
                    icon = StackIcons.Error,
                    tone = YomuNoticeTone.Error,
                )

                searchPerformed && searchResults.isEmpty() -> Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp).padding(top = 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "No match for “${searchQuery.trim()}”",
                        color = stack.ink,
                        style = StackType.Section,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "Check the spelling or try fewer words.",
                        color = stack.muted,
                        style = StackType.Body,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                searchResults.isNotEmpty() -> SearchResults(searchResults, onJumpToSearchResult)

                else -> Column(Modifier.fillMaxWidth()) {
                    if (recent.isNotEmpty()) ReaderListHeading("Recent")
                    recent.forEach { term ->
                        ReaderBrowseRow(
                            title = AnnotatedString(term),
                            onClick = {
                                focusManager.clearFocus()
                                onSearchRecent(term)
                            },
                            titleMaxLines = 1,
                            leading = { Icon(StackIcons.History, contentDescription = null, tint = stack.muted, modifier = Modifier.size(22.dp)) },
                        )
                    }
                }
            }
        }
    }
}

/** The matches in their sentences, under the chapters they are in. */
@Composable
private fun SearchResults(results: List<ReaderSearchResult>, onJump: (String) -> Unit) {
    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().yomuScrollEdgeRule(top = listState.canScrollBackward),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = LocalYomuSheetBottomInset.current),
    ) {
        item {
            Text(
                text = when {
                    results.size >= 150 -> "First ${results.size} matches"
                    results.size == 1 -> "1 match"
                    else -> "${results.size} matches"
                },
                color = YomuTheme.stack.muted,
                style = StackType.Value,
                modifier = Modifier.padding(horizontal = YomuTheme.space.lg, vertical = 4.dp),
            )
        }
        itemsIndexed(results) { index, result ->
            val chapter = result.chapterTitle?.takeIf { it.isNotBlank() }
            if (chapter != null && chapter != results.getOrNull(index - 1)?.chapterTitle) ReaderListHeading(chapter)
            SearchResultRow(result = result, onClick = { onJump(result.locatorJson) })
        }
    }
}

/**
 * Stack's search field: raised, 48 tall, radius 16, a search glyph and a clear button inside.
 * In-book search runs on the keyboard's search key ([onSearch]); the Contents filter is live.
 */
@Composable
internal fun ReaderFilterField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    onSearch: (() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    val focusManager = LocalFocusManager.current
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(stack.raised)
            .padding(start = 14.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(StackIcons.Search, contentDescription = null, tint = stack.muted, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(text = placeholder, color = stack.faint, style = StackType.Body.copy(fontSize = 16.sp), maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = StackType.Body.copy(fontSize = 16.sp, color = stack.ink),
                cursorBrush = SolidColor(stack.ink),
                keyboardOptions = KeyboardOptions(imeAction = if (onSearch != null) ImeAction.Search else ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onSearch = { onSearch?.invoke() },
                    onDone = { focusManager.clearFocus() },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = placeholder },
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                colors = IconButtonDefaults.iconButtonColors(contentColor = stack.muted),
                modifier = Modifier.size(44.dp),
            ) {
                Icon(StackIcons.Close, contentDescription = "Clear", modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** A single in-book match in its sentence, marked like a highlight. */
@Composable
internal fun SearchResultRow(
    result: ReaderSearchResult,
    onClick: () -> Unit,
) {
    val mark = YomuTheme.reading.highlightYellow.copy(alpha = 0.55f)
    val ink = YomuTheme.stack.ink
    val context = remember(result, mark, ink) {
        buildAnnotatedString {
            // Trim long context so the match stays visible within two lines.
            val before = result.before.takeLast(48)
            if (before.length < result.before.length) append("…")
            append(before)
            withStyle(SpanStyle(background = mark, color = ink, fontWeight = FontWeight.Medium)) {
                append(result.match)
            }
            val after = result.after.take(64)
            append(after)
            if (after.length < result.after.length) append("…")
        }
    }
    ReaderBrowseRow(
        title = context,
        onClick = onClick,
        titleMaxLines = 3,
        titleStyle = StackType.Body.copy(fontFamily = rememberReadingSerif(), fontSize = 16.sp, lineHeight = 24.sp),
    )
}
