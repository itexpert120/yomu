@file:OptIn(ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuChromeEnter
import com.itexpert120.yomu.core.designsystem.yomuChromeExit
import com.itexpert120.yomu.core.designsystem.yomuPopupEnter
import com.itexpert120.yomu.core.designsystem.yomuPopupExit
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.ReaderLayout
import com.itexpert120.yomu.core.reader.ReaderTocItem
import kotlin.math.ceil

/*
 * What the reader draws over a book, in the page's own colours (ReaderPageColors): the chapter's name
 * and the page number in the margins, as a printed book has them; two discs after a tap, close at the
 * top and the menu at the bottom, by the thumb; and the menu itself, a small card in that corner.
 */

/** Where the margin words sit for this window, and what they leave the text. */
@Immutable
internal data class ReaderMargins(
    /** The top of the chapter's name, and of the line of the discs around it. */
    val titleTop: Dp,
    /** The page number's distance from the bottom edge. */
    val numberBottom: Dp,
    /** Kept clear above and below the text of a paged book. */
    val textTop: Dp,
    val textBottom: Dp,
)

@Composable
internal fun rememberReaderMargins(): ReaderMargins {
    val top = WindowInsets.displayCutout.union(WindowInsets.statusBarsIgnoringVisibility).asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    // A tall status area (a camera in it) already sets the name well down the screen.
    val titleTop = top + if (top >= 40.dp) 2.dp else 10.dp
    val numberBottom = maxOf(bottom, 16.dp) + 4.dp
    return ReaderMargins(
        titleTop = titleTop,
        numberBottom = numberBottom,
        // The page adds 16dp of its own at both ends.
        textTop = titleTop + MarginLine + 4.dp,
        textBottom = numberBottom + MarginLine,
    )
}

private val MarginLine = 16.dp

// The discs lie either side of the words.
private val MarginSideRoom = 72.dp

/** Words in a margin, and what they tell: new words of the same [kind] (a turned page's) are simply set, another kind fades in. */
@Immutable
internal data class MarginWords(val text: String?, val kind: String)

/** The words in the top and bottom margins. A spread's two page numbers each stand under their page. */
@Composable
internal fun BoxScope.ReaderMarginText(
    top: MarginWords,
    bottom: MarginWords,
    margins: ReaderMargins,
    /** Over a scrolling page there is no margin: the page fades into its own colour behind the words. */
    washed: Boolean = false,
    below: Dp = 0.dp,
    topMotion: Modifier = Modifier,
    bottomMotion: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    val style = StackType.Value.copy(fontSize = 13.sp, lineHeight = 16.sp, fontFeatureSettings = "tnum")
    if (washed) {
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(margins.textTop + MarginWash).pageWash(stack.desk, solid = margins.textTop, fromTop = true))
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(margins.textBottom + below + MarginWash)
                .pageWash(stack.desk, solid = margins.textBottom + below, fromTop = false),
        )
    }
    MarginSwap(top, Modifier.align(Alignment.TopCenter).then(topMotion).padding(top = margins.titleTop).padding(horizontal = MarginSideRoom)) { text ->
        Text(
            text = text,
            color = stack.muted,
            style = style,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
        )
    }
    MarginSwap(bottom, Modifier.align(Alignment.BottomCenter).then(bottomMotion).padding(bottom = margins.numberBottom + below)) { text ->
        val pages = text.split('–')
        Row(Modifier.padding(horizontal = if (pages.size == 2) 0.dp else MarginSideRoom).fillMaxWidth()) {
            pages.forEach { page ->
                Text(
                    text = page,
                    color = stack.muted,
                    style = style,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun MarginSwap(words: MarginWords, modifier: Modifier, content: @Composable (String) -> Unit) {
    val enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec())
    val exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
    AnimatedContent(
        targetState = words,
        modifier = modifier.fillMaxWidth().heightIn(min = MarginLine),
        contentKey = { it.kind to it.text.isNullOrBlank() },
        transitionSpec = { enter togetherWith exit using null },
        label = "marginWords",
    ) { shown -> if (!shown.text.isNullOrBlank()) content(shown.text) }
}

/** How far past the margin's words the page takes to come back. */
private val MarginWash = 56.dp

/**
 * The page's own [color] over the page: whole behind the margin's words ([solid] from the edge), then
 * eased away on a smooth curve, so no line shows where it begins or ends.
 */
private fun Modifier.pageWash(color: Color, solid: Dp, fromTop: Boolean): Modifier = drawWithCache {
    val hold = (solid.toPx() / size.height).coerceIn(0f, 1f)
    val stops = Array(WashSteps + 1) { step ->
        val t = step / WashSteps.toFloat()
        val at = hold * WashHold + (1f - hold * WashHold) * t
        // Smootherstep: flat at both ends.
        val eased = t * t * t * (t * (t * 6f - 15f) + 10f)
        at to color.copy(alpha = color.alpha * WashStrength * (1f - eased))
    }
    val brush = if (fromTop) {
        Brush.verticalGradient(*stops, startY = 0f, endY = size.height)
    } else {
        Brush.verticalGradient(*stops, startY = size.height, endY = 0f)
    }
    onDrawBehind { drawRect(brush) }
}

private const val WashSteps = 12
private const val WashHold = 0.8f
private const val WashStrength = 0.97f

/** A page that is kept carries a small mark in its corner. */
@Composable
internal fun BoxScope.ReaderBookmarkMark(shown: Boolean, margins: ReaderMargins) {
    AnimatedVisibility(
        visible = shown,
        enter = fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        modifier = Modifier.align(Alignment.TopStart).padding(start = 22.dp, top = margins.titleTop - 3.dp),
    ) {
        Icon(StackIcons.BookmarkFilled, contentDescription = "Bookmarked", tint = YomuTheme.stack.muted, modifier = Modifier.size(22.dp))
    }
}

/** What the menu shows and does. */
internal class ReaderMenuActions(
    val onContents: () -> Unit,
    val onSearch: () -> Unit,
    val onDisplay: () -> Unit,
    val onToggleBookmark: () -> Unit,
)

/** After a tap: close at the top, the menu at the bottom; [menuOpen] puts the menu in its disc's place. */
@Composable
internal fun BoxScope.ReaderControls(
    visible: Boolean,
    menuOpen: Boolean,
    margins: ReaderMargins,
    place: String?,
    bookmarked: Boolean,
    onClose: () -> Unit,
    onOpenMenu: () -> Unit,
    actions: ReaderMenuActions,
) {
    // Each comes in from its own edge; the menu's disc only fades where its card takes over.
    val fade = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
    // Centred on the line of the margin's words.
    val discShift = 24.dp - MarginLine / 2
    AnimatedVisibility(
        visible = visible,
        enter = yomuChromeEnter(fromBottom = false),
        exit = yomuChromeExit(toBottom = false),
        modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp).offset(y = (margins.titleTop - discShift).coerceAtLeast(0.dp)),
    ) {
        ReaderDisc(StackIcons.Close, "Close book", onClose)
    }
    AnimatedVisibility(
        visible = visible && !menuOpen,
        enter = yomuChromeEnter(),
        exit = if (visible) fade else yomuChromeExit(),
        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = (margins.numberBottom - discShift).coerceAtLeast(0.dp)),
    ) {
        ReaderDisc(StackIcons.Toc, "Menu", onOpenMenu)
    }
    AnimatedVisibility(
        visible = visible && menuOpen,
        enter = yomuPopupEnter(TransformOrigin(1f, 1f)),
        exit = yomuPopupExit(TransformOrigin(1f, 1f)),
        modifier = Modifier.align(Alignment.BottomEnd),
    ) {
        ReaderMenuCard(
            place = place,
            bookmarked = bookmarked,
            actions = actions,
            modifier = Modifier.padding(start = 24.dp, top = 40.dp, end = 16.dp, bottom = margins.numberBottom),
        )
    }
}

/** A 40dp disc in a 48dp target. */
@Composable
internal fun ReaderDisc(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    Box(
        modifier = modifier
            .size(48.dp)
            .padding(4.dp)
            .clip(CircleShape)
            .background(stack.raised)
            .yomuPressable(onClick = onClick, shape = CircleShape)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = stack.ink, modifier = Modifier.size(21.dp))
    }
}

/** Contents, Search, Display, Bookmark: the four things a reader stops for. */
@Composable
internal fun ReaderMenuCard(
    place: String?,
    bookmarked: Boolean,
    actions: ReaderMenuActions,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    Column(
        modifier = modifier
            .width(236.dp)
            .readerFloatingCard(ReaderMenuShape)
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(6.dp),
    ) {
        ReaderMenuRow("Contents", actions.onContents, detail = place) {
            Icon(StackIcons.Toc, contentDescription = null, tint = stack.ink, modifier = Modifier.size(24.dp))
        }
        ReaderMenuRow("Search", actions.onSearch) {
            Icon(StackIcons.Search, contentDescription = null, tint = stack.ink, modifier = Modifier.size(24.dp))
        }
        ReaderMenuRow("Display", actions.onDisplay) {
            Text("Aa", color = stack.ink, style = StackType.Row.copy(fontWeight = FontWeight.SemiBold))
        }
        ReaderMenuRow(if (bookmarked) "Bookmarked" else "Bookmark", actions.onToggleBookmark, on = bookmarked) {
            Icon(
                if (bookmarked) StackIcons.BookmarkFilled else StackIcons.Bookmark,
                contentDescription = null,
                tint = stack.ink,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

private val ReaderMenuShape = RoundedCornerShape(26.dp)
private val ReaderMenuRowShape = RoundedCornerShape(20.dp)

@Composable
private fun ReaderMenuRow(label: String, onClick: () -> Unit, detail: String? = null, on: Boolean? = null, mark: @Composable () -> Unit) {
    val stack = YomuTheme.stack
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(ReaderMenuRowShape)
            .yomuPressable(onClick = onClick, shape = ReaderMenuRowShape, pressedScale = 1f)
            .semantics(mergeDescendants = true) { if (on != null) stateDescription = if (on) "On" else "Off" }
            .padding(start = 18.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = stack.ink, style = StackType.Row.copy(fontWeight = FontWeight.Medium), maxLines = 1)
        if (detail != null) Text(detail, color = stack.muted, style = StackType.Row, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { mark() }
    }
}

/** The surface of what floats over the page: the sheet's colour, a hairline and one soft shadow. */
@Composable
internal fun Modifier.readerFloatingCard(shape: androidx.compose.ui.graphics.Shape): Modifier {
    val stack = YomuTheme.stack
    return this
        .dropShadow(shape, Shadow(radius = 28.dp, spread = (-4).dp, offset = DpOffset(0.dp, 10.dp), color = Color.Black.copy(alpha = if (stack.isDark) 0.5f else 0.2f)))
        .clip(shape)
        .background(stack.elevated)
        .border(1.dp, stack.rule, shape)
}

/** "3 pages left in chapter" (paged) or "12% of chapter left" (scroll); null while unknown. */
internal fun chapterRemainingLabel(layout: ReaderLayout, pagesLeft: Int?, chapterProgression: Double): String? = when (layout) {
    ReaderLayout.Paged -> pagesLeft?.let {
        when (it) {
            0 -> "Last page of chapter"
            1 -> "1 page left in chapter"
            else -> "$it pages left in chapter"
        }
    }

    ReaderLayout.Scroll -> "${chapterPercentLeft(chapterProgression)}% of chapter left"
}

internal fun chapterPercentLeft(chapterProgression: Double): Int = ceil((1.0 - chapterProgression.coerceIn(0.0, 1.0)) * 100.0).toInt().coerceIn(0, 100)

/**
 * The bottom margin's words. Reading: the page. After a tap, out of how many ("27 of 194"). Only
 * while a book's length isn't known yet, how far into it the page is.
 */
internal fun marginPageLabel(pageLabel: String?, lastPage: String?, progressPercent: Int?, tapped: Boolean): String? {
    val page = pageLabel?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        page == null -> progressPercent?.let { "$it%" }
        tapped && lastPage != null -> "${page.replace("–", " and ")} of $lastPage"
        else -> page
    }
}

/** The chapters a reader can land on: TOC entries with a target. */
internal fun List<ReaderTocItem>.readerChapters(): List<ReaderTocItem> = filter { it.locatorJson != null }

/** The chapter being read: an exact section match first, else the first entry in its resource. */
internal fun List<ReaderTocItem>.currentChapterIndex(currentHref: String?): Int {
    val exact = indexOfFirst { it.id == currentHref }
    return if (exact >= 0) exact else indexOfFirst { it.resourceHref == currentHref }.coerceAtLeast(0)
}
