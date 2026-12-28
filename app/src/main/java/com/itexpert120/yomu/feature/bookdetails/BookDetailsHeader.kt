package com.itexpert120.yomu.feature.bookdetails

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBookCoverAspectRatio
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonSize
import com.itexpert120.yomu.core.designsystem.YomuProgressBar
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuOpeningCover
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.BookPages
import com.itexpert120.yomu.core.model.ShelfStatus
import java.io.File

/** Collapsed description lines before "More". */
private const val DescriptionLines = 4

/** The cover's width on the sheet: the largest thing on it. */
internal val BookCoverWidth = 188.dp

/**
 * The book at the top of its sheet: its cover, large and centred, on the cover's own colour
 * ([YomuCoverTheme]); the title and author; where you are in it and the way back in; then what it
 * is about.
 */
@Composable
internal fun BookSheetHeader(
    book: BookDetailsUi,
    toc: TocUiState,
    gutter: Dp,
    onCoverClick: () -> Unit,
    onRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = gutter), horizontalAlignment = Alignment.CenterHorizontally) {
        DetailCover(
            book,
            onClick = onCoverClick,
            modifier = Modifier
                .width(BookCoverWidth)
                .yomuOpeningCover(book.id) { DetailCover(book, onClick = {}, modifier = it) },
        )
        Text(
            text = book.title,
            style = StackType.Title,
            color = stack.ink,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 26.dp).widthIn(max = 420.dp).semantics { heading() },
        )
        listOfNotNull(book.author.takeIf { it.isNotBlank() }, book.series).forEach { line ->
            Text(
                text = line,
                style = StackType.Body,
                color = stack.muted,
                textAlign = TextAlign.Center,
                // The number is at the end of the series' line.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Column(Modifier.padding(top = 20.dp).widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            val chapter = toc.currentTitle?.takeIf { book.canResume }
            if (book.progress > 0f && book.progress < 1f) {
                YomuProgressBar(book.progress, Modifier.padding(bottom = 10.dp).clearAndSetSemantics { })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (chapter != null) Arrangement.spacedBy(16.dp) else Arrangement.Center) {
                if (chapter != null) {
                    Text(chapter, Modifier.weight(1f), color = stack.ink, style = StackType.Value, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(text = whereYouAre(book), style = StackType.Value, color = stack.muted)
            }
            YomuButton(
                text = readLabel(book),
                onClick = onRead,
                modifier = Modifier
                    .padding(top = 16.dp)
                    .fillMaxWidth()
                    .semantics { testTagsAsResourceId = true }
                    .testTag("book-details-read"),
            )
        }
        book.description?.takeIf { it.isNotBlank() }?.let { description ->
            BookDescription(description, modifier = Modifier.padding(top = 24.dp))
        }
    }
}

/** "149 of 480, 7 h left"; a shelf status set by hand says so instead of leaving a paused book as is. */
private fun whereYouAre(book: BookDetailsUi): String {
    val place = BookPages.place(book.progress.toDouble(), book.pageCount)
    return when {
        book.shelfStatus == ShelfStatus.OnHold || book.shelfStatus == ShelfStatus.Dropped -> "${book.shelfStatus.label}, $place"
        book.progress >= 1f || book.shelfStatus == ShelfStatus.Finished -> "Finished"
        book.progress <= 0f -> book.pageCount?.let { if (it == 1) "1 page" else "${BookPages.number(it)} pages" } ?: "New"
        else -> listOfNotNull(place, book.timeLeft).joinToString()
    }
}

internal fun readLabel(book: BookDetailsUi): String = when {
    book.canResume -> "Continue"
    book.progress >= 1f -> "Read again"
    else -> "Start reading"
}

/**
 * The description, four lines at most with a bold "More" at the end of the last one (as on the
 * board); "Less" ends the opened text. Where the text is cut is measured up front, so the first
 * frame already ends in "More".
 */
@Composable
private fun BookDescription(description: String, modifier: Modifier = Modifier) {
    val stack = YomuTheme.stack
    var expanded by remember(description) { mutableStateOf(false) }
    val animate = yomuAnimationsEnabled()
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    val style = StackType.Body
    val linkStyle = TextLinkStyles(SpanStyle(color = stack.ink, fontWeight = FontWeight.SemiBold))
    val toggle = LinkAnnotation.Clickable(tag = "more", styles = linkStyle) { expanded = !expanded }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val measurer = rememberTextMeasurer()
        val width = constraints.maxWidth
        // The collapsed text, cut so "… More" still ends the last line; null when it all fits.
        val collapsed = remember(description, width, style) {
            collapsedDescription(description, style, width, measurer)
        }
        val text = buildAnnotatedString {
            if (!expanded && collapsed != null) {
                append(collapsed)
                append("… ")
                withLink(toggle) { append("More") }
            } else {
                append(description)
                if (expanded && collapsed != null) {
                    append(" ")
                    withLink(toggle) { append("Less") }
                }
            }
        }
        Text(
            text = text,
            style = style,
            color = stack.muted,
            modifier = Modifier.animateContentSize(if (animate) spec else snap(), alignment = Alignment.TopStart),
        )
    }
}

private fun collapsedDescription(description: String, style: TextStyle, width: Int, measurer: TextMeasurer): String? {
    val constraints = Constraints(maxWidth = width)
    val full = measurer.measure(description, style, maxLines = DescriptionLines, constraints = constraints)
    if (!full.hasVisualOverflow) return null
    var end = full.getLineEnd(DescriptionLines - 1, visibleEnd = true)
    // Give back characters until "… More" fits on the last line.
    repeat(DescriptionFitAttempts) {
        val candidate = description.substring(0, end.coerceAtLeast(0)).trimEnd().trimEnd(',', ';', ':', '.', '—', '-').trimEnd()
        val probe = measurer.measure("$candidate… More", style, maxLines = DescriptionLines, constraints = constraints)
        if (!probe.hasVisualOverflow) return candidate
        end -= DescriptionFitStep
    }
    return description.substring(0, end.coerceAtLeast(0)).trimEnd()
}

private const val DescriptionFitAttempts = 8
private const val DescriptionFitStep = 4

/**
 * The cover at its own size with Stack's static shadow. A book without a cover image gets a
 * generated one: its own colours with the title on it.
 */
@Composable
internal fun DetailCover(
    book: BookDetailsUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clickable = book.coverImagePath != null
    Box(
        modifier = modifier
            .aspectRatio(YomuBookCoverAspectRatio)
            .then(if (clickable) Modifier.yomuPressable(onClick = onClick) else Modifier)
            .stackCoverShadow(YomuShapeTokens.cover)
            .clip(YomuShapeTokens.cover)
            .background(YomuTheme.stack.raised)
            .then(if (clickable) Modifier.semantics { contentDescription = "View cover" } else Modifier),
    ) {
        if (book.coverImagePath != null) {
            AsyncImage(
                model = File(book.coverImagePath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            GeneratedCover(book)
        }
    }
}

@Composable
private fun GeneratedCover(book: BookDetailsUi) {
    val colors = book.coverColors.ifEmpty { listOf(Color(0xFF23282D), Color(0xFF23282D)) }
    val backdrop = colors.last()
    val text = if (backdrop.luminance() > 0.5f) Color(0xFF16191C) else Color(0xFFEEF1F3)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(if (colors.size == 1) colors + colors else colors))
            .padding(horizontal = 12.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Generated cover" },
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = book.title,
            style = StackType.Heading.copy(fontSize = 17.sp, lineHeight = 19.sp),
            color = text,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
        )
        if (book.author.isNotBlank()) {
            Text(
                text = book.author,
                style = StackType.Caption.copy(fontSize = 11.sp, lineHeight = 14.sp),
                color = text.copy(alpha = 0.72f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Skeleton of the header while the book loads (usually skipped: the page opens from memory). */
@Composable
internal fun BookSheetSkeleton(gutter: Dp, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = gutter), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        SkeletonBlock(Modifier.width(BookCoverWidth).aspectRatio(YomuBookCoverAspectRatio), RoundedCornerShape(4.dp))
        Spacer(Modifier.height(6.dp))
        SkeletonBlock(Modifier.width(220.dp).height(24.dp))
        SkeletonBlock(Modifier.width(130.dp).height(15.dp))
        SkeletonBlock(Modifier.padding(top = 24.dp).widthIn(max = 360.dp).fillMaxWidth().height(52.dp), CircleShape)
    }
}

@Composable
private fun SkeletonBlock(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(6.dp)) {
    Box(modifier.clip(shape).background(YomuTheme.stack.raised))
}
