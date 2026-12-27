package com.itexpert120.yomu.feature.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBookCoverAspectRatio
import com.itexpert120.yomu.core.designsystem.YomuIconButton
import com.itexpert120.yomu.core.designsystem.YomuMenu
import com.itexpert120.yomu.core.designsystem.YomuMenuItem
import com.itexpert120.yomu.core.designsystem.YomuProgressBar
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.BookPages
import java.io.File

/*
 * One selection language for every library view: while selecting, each cover carries a round mark
 * at its corner; a selected cover settles a little smaller and its mark fills with ink.
 */

/** What a book in the library can be asked to do, besides opening. */
@Immutable
class LibraryBookActions(
    val onOpen: (LibraryBook) -> Unit,
    val onOrganize: (LibraryBook) -> Unit,
    val onMarkFinished: (LibraryBook, Boolean) -> Unit,
    val onRemove: (LibraryBook) -> Unit,
    val onToggleSelect: (LibraryBook) -> Unit,
    /** Holding a book starts selecting with it; null where books can't be selected (search), and holding opens its menu. */
    val onHold: ((LibraryBook) -> Unit)? = null,
)

/**
 * A book in the grid: its cover, title and author. Holding it starts selecting with it picked; while
 * [selecting] a tap picks it. [small] is the denser grid, titles only.
 */
@Composable
fun BookCell(
    book: LibraryBook,
    actions: LibraryBookActions,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    selecting: Boolean = false,
    small: Boolean = false,
) {
    val coverScale = rememberCoverScale(selected)
    Column(modifier) {
        SelectableCover(
            book = book,
            selected = selected,
            selecting = selecting,
            scale = coverScale,
            modifier = Modifier
                .fillMaxWidth()
                .yomuPressable(
                    onClick = { if (selecting) actions.onToggleSelect(book) else actions.onOpen(book) },
                    onLongClick = { if (selecting) actions.onToggleSelect(book) else actions.onHold?.invoke(book) },
                    shape = YomuShapeTokens.cover,
                    pressOutset = 0.dp,
                    contentScale = coverScale,
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = book.title
                    stateDescription = book.placeLabel
                    this.selected = selected
                },
        )
        BookCaption(book, withAuthor = !small)
    }
}

/** What stands under a cover: its title, then how far in you are, or whose it is. */
@Composable
internal fun BookCaption(book: LibraryBook, withAuthor: Boolean = true) {
    val stack = YomuTheme.stack
    val started = book.progress > 0f && book.progress < 0.995f
    Column(Modifier.padding(top = 9.dp).clearAndSetSemantics { }) {
        Text(book.shortTitle, style = StackType.Value.copy(fontWeight = FontWeight.Medium), color = stack.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (started) {
            Row(Modifier.height(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                YomuProgressBar(book.progress, Modifier.weight(1f))
                Text(book.placeLabel, style = StackType.Caption.copy(fontFeatureSettings = "tnum"), color = stack.muted, maxLines = 1)
            }
        } else if (withAuthor) {
            Text(book.author, style = StackType.Value, color = stack.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A cover's place with a + on it: while there are only a few books, the way to more sits among them. */
@Composable
internal fun ImportCell(onImport: () -> Unit, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    Column(modifier.yomuPressable(onClick = onImport, shape = YomuShapeTokens.cover)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(YomuBookCoverAspectRatio)
                .background(stack.raised, YomuShapeTokens.cover),
            contentAlignment = Alignment.Center,
        ) {
            Icon(StackIcons.Add, contentDescription = null, tint = stack.muted, modifier = Modifier.size(28.dp))
        }
        Text("Import books", style = StackType.Value, color = stack.muted, maxLines = 1, modifier = Modifier.padding(top = 9.dp))
    }
}

/** The dots by a book, and the menu they open. */
@Composable
private fun BookMenuButton(
    book: LibraryBook,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    actions: LibraryBookActions,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        if (enabled) {
            YomuIconButton(
                icon = StackIcons.MoreHoriz,
                contentDescription = "More for ${book.title}",
                onClick = { onExpandedChange(true) },
                tint = YomuTheme.stack.muted,
            )
        } else {
            Spacer(Modifier.size(48.dp))
        }
        BookMenu(book, expanded, { onExpandedChange(false) }, actions)
    }
}

@Composable
private fun BookMenu(book: LibraryBook, expanded: Boolean, onDismiss: () -> Unit, actions: LibraryBookActions) {
    fun act(action: () -> Unit) {
        onDismiss()
        action()
    }
    YomuMenu(expanded = expanded, onDismiss = onDismiss) {
        val finished = book.progress >= 0.995f
        YomuMenuItem("Details", onClick = { act { actions.onOpen(book) } })
        YomuMenuItem("Add to collection", onClick = { act { actions.onOrganize(book) } })
        YomuMenuItem(
            if (finished) "Mark as not read" else "Mark as finished",
            onClick = { act { actions.onMarkFinished(book, !finished) } },
        )
        YomuMenuItem("Remove", danger = true, onClick = { act { actions.onRemove(book) } })
    }
}

/** Where a book stands: Finished, New, or the page you are on ("149 of 480"). */
internal val LibraryBook.placeLabel: String
    get() = when {
        progress >= 0.995f -> "Finished"
        progress <= 0f -> "New"
        else -> BookPages.place(progress.toDouble(), pageCount)
    }

/** A book as a row: cover, title, author, where it stands, and its menu. Search bolds what matched in [title]. */
@Composable
fun BookListRow(
    book: LibraryBook,
    actions: LibraryBookActions,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    selecting: Boolean = false,
    title: AnnotatedString = AnnotatedString(book.title),
) {
    val stack = YomuTheme.stack
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .yomuPressable(
                onClick = { if (selecting) actions.onToggleSelect(book) else actions.onOpen(book) },
                onLongClick = {
                    when {
                        selecting -> actions.onToggleSelect(book)
                        actions.onHold != null -> actions.onHold.invoke(book)
                        else -> menu = true
                    }
                },
                shape = RoundedCornerShape(16.dp),
                pressOutset = 8.dp,
            )
            .semantics { this.selected = selected },
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectableCover(
            book = book,
            selected = selected,
            selecting = selecting,
            thumbnail = true,
            modifier = Modifier.width(52.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = stack.ink, style = StackType.Row, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = book.author, color = stack.muted, style = StackType.Value, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = book.placeLabel, color = stack.muted, style = StackType.Value, maxLines = 1)
        }
        BookMenuButton(book, menu, { menu = it }, actions, enabled = !selecting, modifier = Modifier.offset(x = 12.dp))
    }
}

/**
 * A cover that carries the selection treatment: while [selecting], a round mark sits on its corner;
 * once [selected], the cover settles smaller and the mark fills with ink.
 */
@Composable
private fun SelectableCover(
    book: LibraryBook,
    selected: Boolean,
    selecting: Boolean,
    modifier: Modifier = Modifier,
    thumbnail: Boolean = false,
    scale: State<Float> = rememberCoverScale(selected),
) {
    val shape = if (thumbnail) RoundedCornerShape(3.dp) else YomuShapeTokens.cover
    Box(modifier = modifier) {
        BookCoverImage(
            book = book,
            shape = shape,
            showTitle = !thumbnail,
            modifier = Modifier
                .fillMaxWidth()
                // Read in the draw phase, so settling the cover never recomposes the card.
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                }
                .stackCoverShadow(shape),
            // Every card names its book itself; TalkBack shouldn't hear the title twice.
            described = false,
        )
        SelectionMark(selecting = selecting, picked = selected, small = thumbnail)
    }
}

@Composable
private fun BoxScope.SelectionMark(selecting: Boolean, picked: Boolean, small: Boolean) {
    // Selecting ends by clearing the picks; the mark leaves as it was, not emptied first.
    val selected = rememberWhile(selecting, picked)
    val animate = yomuAnimationsEnabled()
    val stack = YomuTheme.stack
    val fill by animateColorAsState(
        targetValue = if (selected) stack.ink else Color.Black.copy(alpha = 0.25f),
        animationSpec = if (animate) MaterialTheme.motionScheme.fastEffectsSpec() else snap(),
        label = "selectionMarkFill",
    )
    AnimatedVisibility(
        visible = selecting,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = 4.dp, y = (-4).dp),
        enter = if (animate) fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) else EnterTransition.None,
        exit = if (animate) fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) else ExitTransition.None,
    ) {
        val size = if (small) 20.dp else 26.dp
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .drawBehind { drawRect(fill) }
                .border(1.5.dp, if (selected) stack.desk else Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = StackIcons.Check,
                    contentDescription = null,
                    tint = stack.onInk,
                    modifier = Modifier.size(if (small) 14.dp else 16.dp),
                )
            }
        }
    }
}

/**
 * A book's cover at 2:3. Without an extracted cover it is a plain block in the book's own colour
 * with its title and author set on it (no drawn ornament).
 */
@Composable
internal fun BookCoverImage(
    book: LibraryBook,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = YomuShapeTokens.cover,
    // Thumbnails are too small to set a title on; they show the colour alone.
    showTitle: Boolean = true,
    // False where the surrounding card already names the book to accessibility.
    described: Boolean = true,
) {
    Box(
        modifier = modifier
            .aspectRatio(YomuBookCoverAspectRatio)
            .clip(shape)
            .background(book.coverColors.firstOrNull() ?: YomuTheme.stack.raised),
    ) {
        if (book.coverImagePath != null) {
            // Decoded at one fixed size (not the layout's), so a cell growing or shrinking — a
            // book pane opening beside the library — never re-requests or re-decodes its cover.
            val context = LocalPlatformContext.current
            val decode = with(LocalDensity.current) { CoverDecodeWidth.roundToPx() }
            val request = remember(book.coverImagePath, decode) {
                ImageRequest.Builder(context)
                    .data(File(book.coverImagePath))
                    .size(decode, (decode / YomuBookCoverAspectRatio).toInt())
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = book.title.takeIf { described },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (showTitle) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(YomuTheme.space.xs),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = book.shortTitle,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (book.authorLastName.isNotEmpty()) {
                    Text(
                        text = book.authorLastName,
                        color = Color.White.copy(alpha = 0.72f),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Selected covers settle smaller on the fast spatial spring. */
@Composable
private fun rememberCoverScale(selected: Boolean): State<Float> = animateFloatAsState(
    targetValue = if (selected) 0.88f else 1f,
    animationSpec = if (yomuAnimationsEnabled()) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
    label = "coverScale",
)

/** The width every library cover decodes at: about the largest one is drawn (the phone's two columns). */
private val CoverDecodeWidth = 200.dp
