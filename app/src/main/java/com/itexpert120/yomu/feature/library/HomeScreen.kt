@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.LocalStackPlacesHeight
import com.itexpert120.yomu.core.designsystem.StackHeaderFadeDistance
import com.itexpert120.yomu.core.designsystem.StackHeaderSnap
import com.itexpert120.yomu.core.designsystem.StackTitleRow
import com.itexpert120.yomu.core.designsystem.StackTopHeader
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuAppSurface
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonEmphasis
import com.itexpert120.yomu.core.designsystem.YomuButtonSize
import com.itexpert120.yomu.core.designsystem.YomuCoverTheme
import com.itexpert120.yomu.core.designsystem.YomuEmptyState
import com.itexpert120.yomu.core.designsystem.YomuIconButton
import com.itexpert120.yomu.core.designsystem.YomuProgressBar
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.rememberStackHeaderFling
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.stackPageBottom
import com.itexpert120.yomu.core.designsystem.yomuOpeningCover
import com.itexpert120.yomu.core.designsystem.yomuPaneRoom
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.designsystem.yomuUnderPane
import com.itexpert120.yomu.data.collections.LibraryTabKeys

/** Home: the books you are in, each on a card in its own colour, then what is next. */
@Composable
fun HomeScreen(
    state: LibraryUiState,
    onOpenReader: (String) -> Unit,
    onOpenDetails: (String) -> Unit,
    onOpenShelf: (String) -> Unit,
    onImport: () -> Unit,
    onRetryImport: () -> Unit = {},
    onHaveSyncWords: (() -> Unit)? = null,
    // The gear; on a wide window it stands in the row of places instead.
    onOpenSettings: (() -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    // The part of the page's end a book pane floats over: its rows run on under it.
    val room = yomuPaneRoom()
    YomuAppSurface(Modifier.yomuUnderPane()) {
        val wide = YomuWidthClass.fromWidth(maxWidth).isWide
        val gutter = if (wide) 40.dp else 24.dp
        val navBottom = stackPageBottom()
        val gear: @Composable () -> Unit = {
            if (onOpenSettings != null && LocalStackPlacesHeight.current == null) YomuIconButton(StackIcons.Settings, "Settings", onOpenSettings, tint = stack.ink)
        }
        val scroll = rememberScrollState()

        if (!state.isLoading && state.totalCount == 0) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)) {
                    StackTitleRow("Home", gutter = gutter, endPadding = room + gutter - 12.dp) { gear() }
                }
                EmptyLibrary(onImport, onHaveSyncWords, Modifier.weight(1f).padding(end = room))
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll, flingBehavior = rememberStackHeaderFling(scroll))
                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                    .padding(bottom = navBottom + 24.dp),
            ) {
                StackTitleRow("Home", gutter = gutter, endPadding = room + gutter - 12.dp, pinned = true) { gear() }
                Spacer(Modifier.height(16.dp))
                val inProgress = listOfNotNull(state.current) + state.reading
                if (inProgress.isNotEmpty()) {
                    ContinueCards(
                        books = inProgress,
                        state = state,
                        gutter = gutter,
                        room = room,
                        coverWidth = if (wide) 148.dp else 124.dp,
                        onContinue = onOpenReader,
                        onOpenDetails = onOpenDetails,
                        onOpenShelf = { onOpenShelf(LibraryTabKeys.READING) },
                    )
                } else if (!state.isLoading) {
                    YomuEmptyState(
                        title = "Nothing in progress",
                        body = "The book you are reading will be here.",
                        modifier = Modifier.fillMaxWidth().padding(end = room),
                        actions = {
                            YomuButton(
                                "Open library",
                                onClick = { onOpenShelf(LibraryTabKeys.DEFAULT) },
                                emphasis = YomuButtonEmphasis.Secondary,
                            )
                        },
                    )
                }
                Spacer(Modifier.height(28.dp))
                if (!state.isLoading) {
                    BookRow(
                        label = "To read",
                        books = state.toRead,
                        coverWidth = if (wide) 164.dp else 148.dp,
                        gutter = gutter,
                        room = room,
                        onOpenShelf = { onOpenShelf(LibraryTabKeys.TO_READ) },
                        onOpenDetails = onOpenDetails,
                        // With nothing left to read the row is where the next books come from.
                        onImport = onImport.takeIf { state.small || state.toRead.isEmpty() },
                    )
                }
            }
            val fade = with(LocalDensity.current) { StackHeaderFadeDistance.toPx() }
            StackHeaderSnap(scroll)
            StackTopHeader(
                title = "Home",
                progress = remember(scroll, fade) { { scroll.value / fade } },
                gutter = gutter,
                endPadding = gutter - 12.dp,
                paneRoom = room,
            ) { gear() }
        }

        ImportNotice(
            importing = state.isImporting,
            importingCount = state.importingCount,
            notice = state.importNotice,
            canRetry = state.canRetryImport,
            onRetry = onRetryImport,
            modifier = Modifier.align(Alignment.BottomCenter).padding(end = room),
        )
    }
}

/** The books in progress, each on a card in its cover's colour, the last one read first. */
@Composable
private fun ContinueCards(
    books: List<LibraryBook>,
    state: LibraryUiState,
    gutter: Dp,
    room: Dp,
    coverWidth: Dp,
    onContinue: (String) -> Unit,
    onOpenDetails: (String) -> Unit,
    onOpenShelf: () -> Unit,
) {
    RowHeading("Continue", gutter, onOpenShelf)
    val row = rememberLazyListState()
    // The book just read comes back at the front.
    LaunchedEffect(books.first().id) { row.scrollToItem(0) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // The next card shows at the edge when there is one.
        val card = (maxWidth - room - gutter * 2 - if (books.size > 1) 8.dp else 0.dp).coerceAtMost(440.dp)
        LazyRow(
            state = row,
            flingBehavior = rememberSnapFlingBehavior(row, SnapPosition.Start),
            contentPadding = PaddingValues(start = gutter, end = room + gutter, top = 6.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(books, key = { it.id }) { book ->
                ContinueCard(
                    book = book,
                    chapter = state.chapters[book.id],
                    timeLeft = state.timeLeft[book.id],
                    coverWidth = coverWidth,
                    onContinue = { onContinue(book.id) },
                    onOpenDetails = { onOpenDetails(book.id) },
                    modifier = Modifier.width(card),
                )
            }
        }
    }
}

private val ContinueCardShape = RoundedCornerShape(24.dp)

/** A book in progress: its cover, where you are in it, and the way back in. The card opens the book's page. */
@Composable
private fun ContinueCard(
    book: LibraryBook,
    chapter: String?,
    timeLeft: String?,
    coverWidth: Dp,
    onContinue: () -> Unit,
    onOpenDetails: () -> Unit,
    modifier: Modifier = Modifier,
) = YomuCoverTheme(book.tone) {
    val stack = YomuTheme.stack
    Row(
        modifier
            .clip(ContinueCardShape)
            .background(stack.sheet)
            .yomuPressable(onClick = onOpenDetails, shape = ContinueCardShape)
            .padding(16.dp)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BookCoverImage(
            book,
            Modifier
                .align(Alignment.CenterVertically)
                .width(coverWidth)
                .yomuOpeningCover(book.id) { BookCoverImage(book, it.stackCoverShadow(), described = false) }
                .stackCoverShadow(),
            described = false,
        )
        // The words start at the cover's top and the button ends at its bottom.
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Text(
                text = book.shortTitle,
                style = StackType.Section,
                color = stack.ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = book.author,
                style = StackType.Value,
                color = stack.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(10.dp).weight(1f))
            Text(
                text = chapter ?: timeLeft ?: "",
                style = StackType.Value.copy(fontWeight = FontWeight.Medium),
                color = stack.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            YomuProgressBar(book.progress, Modifier.padding(vertical = 7.dp).clearAndSetSemantics { })
            Text(
                text = listOfNotNull(book.placeLabel, timeLeft.takeIf { chapter != null }).joinToString(", "),
                style = StackType.Value,
                color = stack.muted,
                maxLines = 1,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            YomuButton(
                text = "Continue",
                onClick = onContinue,
                size = YomuButtonSize.Small,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Continue ${book.title}" },
            )
        }
    }
}

/** A heading over a row, which opens the whole collection. */
@Composable
internal fun RowHeading(label: String, gutter: Dp, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    Row(
        modifier = Modifier
            .padding(horizontal = gutter)
            .heightIn(min = 48.dp)
            .yomuPressable(onClick = onClick, role = Role.Button, shape = CircleShape, pressOutset = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The arrow is centred on the letters themselves, whatever face the heading is set in, not on
        // the line they stand in.
        val style = StackType.Section
        val lettersMiddle = with(LocalDensity.current) { (style.fontSize * 0.27f).roundToPx() }
        Row {
            Text(label, style = style, color = stack.ink, modifier = Modifier.alignByBaseline().semantics { heading() })
            Icon(
                StackIcons.KeyboardArrowRight,
                contentDescription = null,
                tint = stack.muted,
                modifier = Modifier.alignBy { it.measuredHeight / 2 + lettersMiddle },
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
    room: Dp,
    onOpenShelf: () -> Unit,
    onOpenDetails: (String) -> Unit,
    // Ends the row with an import tile.
    onImport: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        RowHeading(label, gutter, onOpenShelf)
        // A book arriving at the front (opened, imported) shows; the row would otherwise hold its place.
        val row = rememberLazyListState()
        LaunchedEffect(books.firstOrNull()?.id) { row.scrollToItem(0) }
        LazyRow(
            state = row,
            // Room at the bottom for the covers' shadow and captions.
            contentPadding = PaddingValues(start = gutter, end = room + gutter, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(books, key = { it.id }) { book ->
                Column(
                    Modifier
                        .width(coverWidth)
                        // Room for the cover's shadow, which the row would clip.
                        .padding(top = 6.dp)
                        .yomuPressable(onClick = { onOpenDetails(book.id) }, shape = YomuShapeTokens.cover)
                        .clearAndSetSemantics { contentDescription = "${book.title}, ${book.placeLabel}" },
                ) {
                    BookCoverImage(book, Modifier.fillMaxWidth().stackCoverShadow(), described = false)
                    BookCaption(book)
                }
            }
            if (onImport != null) item(key = "import") { ImportCell(onImport, Modifier.width(coverWidth).padding(top = 6.dp)) }
        }
    }
}
