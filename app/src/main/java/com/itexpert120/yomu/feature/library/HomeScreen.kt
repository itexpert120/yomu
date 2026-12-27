@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.app.navigation.LocalYomuNavigationBarShown
import com.itexpert120.yomu.core.designsystem.LocalYomuWidthMove
import com.itexpert120.yomu.core.designsystem.StackCompactHeader
import com.itexpert120.yomu.core.designsystem.StackHeaderFadeDistance
import com.itexpert120.yomu.core.designsystem.StackHeaderSnap
import com.itexpert120.yomu.core.designsystem.StackTitleRow
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuAppSurface
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonEmphasis
import com.itexpert120.yomu.core.designsystem.YomuButtonSize
import com.itexpert120.yomu.core.designsystem.YomuEmptyState
import com.itexpert120.yomu.core.designsystem.YomuIconButton
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.rememberStackHeaderFling
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.data.collections.LibraryTabKeys

/** Home: the book you are in, then the others you have started, then what is next. */
@Composable
fun HomeScreen(
    state: LibraryUiState,
    onOpenReader: (String) -> Unit,
    onOpenDetails: (String) -> Unit,
    onOpenShelf: (String) -> Unit,
    onImport: () -> Unit,
    onRetryImport: () -> Unit = {},
    onHaveSyncWords: (() -> Unit)? = null,
    // The gear, where the navigation doesn't carry Settings itself (a phone).
    onOpenSettings: (() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    YomuAppSurface {
        val fullExtra = with(LocalDensity.current) { LocalYomuWidthMove.current.fullExtra().toDp() }
        val wide = YomuWidthClass.fromWidth(maxWidth + fullExtra).isWide
        // Beside a book pane the two rows stack again.
        val sideBySide = wide && maxWidth >= 640.dp
        val gutter = if (wide) 40.dp else 24.dp
        val coverWidth = if (wide) 126.dp else 108.dp
        val navBottom = if (LocalYomuNavigationBarShown.current) {
            0.dp
        } else {
            WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
        }
        val gear: @Composable () -> Unit = {
            if (onOpenSettings != null) YomuIconButton(StackIcons.Settings, "Settings", onOpenSettings, tint = stack.ink)
        }
        val scroll = rememberScrollState()

        if (!state.isLoading && state.totalCount == 0) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)) {
                    StackTitleRow("Home", gutter = gutter, endPadding = gutter - 12.dp) { gear() }
                }
                EmptyLibrary(onImport, onHaveSyncWords, Modifier.weight(1f))
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll, flingBehavior = rememberStackHeaderFling(scroll))
                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                    .padding(bottom = navBottom + 24.dp),
            ) {
                StackTitleRow("Home", gutter = gutter, endPadding = gutter - 12.dp) { gear() }
                Spacer(Modifier.height(16.dp))
                val current = state.current
                if (current != null) {
                    CurrentBook(
                        book = current,
                        chapter = state.chapters[current.id],
                        timeLeft = state.currentTimeLeft,
                        coverWidth = if (wide) 200.dp else 148.dp,
                        onContinue = { onOpenReader(current.id) },
                        onOpenDetails = { onOpenDetails(current.id) },
                        modifier = Modifier.padding(horizontal = gutter).widthIn(max = 560.dp),
                    )
                } else if (!state.isLoading) {
                    YomuEmptyState(
                        title = "Nothing in progress",
                        body = "The book you are reading will be here.",
                        modifier = Modifier.fillMaxWidth(),
                        actions = {
                            YomuButton(
                                "Open library",
                                onClick = { onOpenShelf(LibraryTabKeys.DEFAULT) },
                                emphasis = YomuButtonEmphasis.Secondary,
                            )
                        },
                    )
                }
                Spacer(Modifier.height(20.dp))
                val rows = listOf(
                    Triple("Reading", LibraryTabKeys.READING, state.reading),
                    Triple("To read", LibraryTabKeys.TO_READ, state.toRead),
                ).filter { (_, key, books) -> books.isNotEmpty() || (state.small && key == LibraryTabKeys.TO_READ) }
                val import = onImport.takeIf { state.small }
                if (sideBySide && rows.size == 2) {
                    Row(Modifier.fillMaxWidth()) {
                        rows.forEach { (label, key, books) ->
                            BookRow(label, books, coverWidth, gutter, { onOpenShelf(key) }, onOpenDetails, import.takeIf { key == LibraryTabKeys.TO_READ }, Modifier.weight(1f))
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        rows.forEach { (label, key, books) ->
                            BookRow(label, books, coverWidth, gutter, { onOpenShelf(key) }, onOpenDetails, import.takeIf { key == LibraryTabKeys.TO_READ })
                        }
                    }
                }
            }
            val fade = with(LocalDensity.current) { StackHeaderFadeDistance.toPx() }
            StackHeaderSnap(scroll)
            StackCompactHeader(
                title = "Home",
                progress = remember(scroll, fade) { { scroll.value / fade } },
                gutter = gutter,
                endPadding = gutter - 12.dp,
            ) { gear() }
        }

        ImportNotice(
            importing = state.isImporting,
            importingCount = state.importingCount,
            notice = state.importNotice,
            canRetry = state.canRetryImport,
            onRetry = onRetryImport,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** The book being read: its cover, where you are in it, and the way back in. */
@Composable
private fun CurrentBook(
    book: LibraryBook,
    chapter: String?,
    timeLeft: String?,
    coverWidth: Dp,
    onContinue: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
        BookCoverImage(
            book = book,
            modifier = Modifier
                .width(coverWidth)
                .yomuPressable(onClick = onOpenDetails, shape = YomuShapeTokens.cover)
                .stackCoverShadow(),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = StackType.Section,
                color = stack.ink,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = book.author,
                style = StackType.Body,
                color = stack.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
            )
            if (chapter != null) {
                Text(text = chapter, style = StackType.Body, color = stack.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = listOfNotNull(book.statusLabel, timeLeft).joinToString(", "),
                style = StackType.Body,
                color = stack.muted,
                modifier = Modifier.padding(bottom = 16.dp),
            )
            YomuButton(
                text = "Continue",
                onClick = onContinue,
                size = YomuButtonSize.InRow,
                modifier = Modifier
                    .widthIn(max = 200.dp)
                    .fillMaxWidth()
                    .semantics { contentDescription = "Continue ${book.title}" },
            )
        }
    }
}

/** A heading that opens its collection, and a row of its covers that scrolls sideways. */
@Composable
private fun BookRow(
    label: String,
    books: List<LibraryBook>,
    coverWidth: Dp,
    gutter: Dp,
    onOpenShelf: () -> Unit,
    onOpenDetails: (String) -> Unit,
    // Ends the row with an import tile.
    onImport: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    Column(modifier) {
        Row(
            modifier = Modifier
                .padding(horizontal = gutter)
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .yomuPressable(onClick = onOpenShelf, role = Role.Button, shape = RoundedCornerShape(16.dp), pressOutset = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = StackType.Section, color = stack.ink, modifier = Modifier.weight(1f).semantics { heading() })
            Icon(StackIcons.KeyboardArrowRight, contentDescription = null, tint = stack.muted)
        }
        // A book arriving at the front (opened, imported) shows; the row would otherwise hold its place.
        val row = rememberLazyListState()
        LaunchedEffect(books.firstOrNull()?.id) { row.scrollToItem(0) }
        LazyRow(
            state = row,
            contentPadding = PaddingValues(horizontal = gutter),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(books, key = { it.id }) { book ->
                Column(
                    Modifier
                        .width(coverWidth)
                        // Room for the cover's shadow, which the row would clip.
                        .padding(top = 6.dp)
                        .yomuPressable(onClick = { onOpenDetails(book.id) }, shape = YomuShapeTokens.cover)
                        .clearAndSetSemantics { contentDescription = "${book.title}, ${book.statusLabel}" },
                ) {
                    BookCoverImage(book, Modifier.fillMaxWidth().stackCoverShadow(), described = false)
                    Text(book.statusLabel, style = StackType.Value, color = stack.muted, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
                }
            }
            if (onImport != null) item(key = "import") { ImportCell(onImport, Modifier.width(coverWidth).padding(top = 6.dp)) }
        }
    }
}
