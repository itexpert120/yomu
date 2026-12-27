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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.ShelfStatus
import com.itexpert120.yomu.feature.library.chapterLabel
import java.io.File

/** Collapsed description lines before "More". */
private const val DescriptionLines = 4

/** The cover's width on the sheet, beside the text and over it. */
internal val BookCoverWidth = 124.dp
internal val BookCoverWidthStacked = 148.dp
internal val BookCoverGap = 22.dp

/**
 * The book at the top of its sheet, as Home shows it: the cover beside the title, author, where you
 * are in it and the way back in; then what it is about. [stacked] puts the cover above the text,
 * for narrow panes and large text.
 */
@Composable
internal fun BookSheetHeader(
    book: BookDetailsUi,
    toc: TocUiState,
    gutter: Dp,
    stacked: Boolean,
    onCoverClick: () -> Unit,
    onRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = gutter)) {
        if (stacked) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                DetailCover(book, onClick = onCoverClick, modifier = Modifier.width(BookCoverWidthStacked))
                Spacer(Modifier.height(20.dp))
                BookSummary(book, toc, centered = true, onRead = onRead)
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DetailCover(book, onClick = onCoverClick, modifier = Modifier.width(BookCoverWidth))
                Column(Modifier.weight(1f).padding(start = BookCoverGap)) {
                    BookSummary(book, toc, centered = false, onRead = onRead)
                }
            }
        }
        book.description?.takeIf { it.isNotBlank() }?.let { description ->
            BookDescription(description, modifier = Modifier.padding(top = 20.dp))
        }
    }
}

@Composable
private fun ColumnScope.BookSummary(book: BookDetailsUi, toc: TocUiState, centered: Boolean, onRead: () -> Unit) {
    val stack = YomuTheme.stack
    val align = if (centered) TextAlign.Center else TextAlign.Start
    Text(
        text = book.title,
        style = StackType.Section,
        color = stack.ink,
        textAlign = align,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { heading() },
    )
    listOfNotNull(book.author.takeIf { it.isNotBlank() }, book.series).forEach { line ->
        Text(
            text = line,
            style = StackType.Body,
            color = stack.muted,
            textAlign = align,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
    val chapter = toc.currentTitle?.takeIf { book.canResume }
    if (chapter != null) {
        Text(
            text = chapterLabel(chapter),
            style = StackType.Body,
            color = stack.ink,
            textAlign = align,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    Text(
        text = whereYouAre(book),
        style = StackType.Body,
        color = stack.muted,
        textAlign = align,
        modifier = Modifier.padding(top = if (chapter == null) 12.dp else 0.dp),
    )
    YomuButton(
        text = readLabel(book),
        onClick = onRead,
        size = YomuButtonSize.InRow,
        modifier = Modifier
            .padding(top = 16.dp)
            .widthIn(max = 220.dp)
            .fillMaxWidth()
            .semantics { testTagsAsResourceId = true }
            .testTag("book-details-read"),
    )
}

/** "34%, 7 h left"; a shelf status set by hand says so instead of leaving a paused book as is. */
private fun whereYouAre(book: BookDetailsUi): String {
    val percent = "${(book.progress.coerceIn(0f, 1f) * 100).toInt()}%"
    return when {
        book.shelfStatus == ShelfStatus.OnHold || book.shelfStatus == ShelfStatus.Dropped -> "${book.shelfStatus.label}, $percent"
        book.progress >= 1f || book.shelfStatus == ShelfStatus.Finished -> "Finished"
        book.progress <= 0f -> "New"
        else -> listOfNotNull(percent, book.timeLeft).joinToString()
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
    Row(modifier = modifier.fillMaxWidth().padding(horizontal = gutter), verticalAlignment = Alignment.CenterVertically) {
        SkeletonBlock(Modifier.width(BookCoverWidth).aspectRatio(YomuBookCoverAspectRatio), RoundedCornerShape(4.dp))
        Column(Modifier.padding(start = BookCoverGap), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SkeletonBlock(Modifier.width(170.dp).height(20.dp))
            SkeletonBlock(Modifier.width(110.dp).height(14.dp))
            Spacer(Modifier.height(12.dp))
            SkeletonBlock(Modifier.width(180.dp).height(52.dp), CircleShape)
        }
    }
}

@Composable
private fun SkeletonBlock(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(6.dp)) {
    Box(modifier.clip(shape).background(YomuTheme.stack.raised))
}

/** True when the cover and title should stack: [textWidth] (beside the cover) is too narrow, or text is large. */
@Composable
internal fun headerStacked(textWidth: Dp): Boolean = textWidth < 150.dp || LocalDensity.current.fontScale > 1.3f
