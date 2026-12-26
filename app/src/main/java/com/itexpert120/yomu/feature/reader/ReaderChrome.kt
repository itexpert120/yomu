package com.itexpert120.yomu.feature.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuWidthClass
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuChromeEnter
import com.itexpert120.yomu.core.designsystem.yomuChromeExit
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.ReaderLayout
import com.itexpert120.yomu.core.reader.ReaderTocItem
import kotlinx.coroutines.delay
import kotlin.math.ceil

/**
 * Stack's reader top bar, in the sheet colour, on a hairline rule: back · titles · bookmark. On a
 * phone the titles are the chapter's label over its name ("Chapter VII" / "The Piper at the Gates
 * of Dawn"); on a wide window, where the bar spans a spread, the book over the whole chapter title.
 * Its full measured height (status area included) is reported for the page inset.
 */
@Composable
internal fun ReaderTopBar(
    chapter: String,
    colors: ReaderChromeColors,
    isBookmarked: Boolean,
    onBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    onContentHeight: (Int) -> Unit,
    modifier: Modifier = Modifier,
    bookTitle: String? = null,
    // Over a full-screen page (immersive): no bar, only the controls floating above the text.
    floating: Boolean = false,
) {
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val wide = YomuWidthClass.fromWidth(windowWidth).isWide
    // One quiet line: the chapter as the book names it ("Chapter I. Down the Rabbit-Hole").
    val title = chapter.ifBlank { bookTitle?.takeIf { it.isNotBlank() } ?: "Reading" }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { onContentHeight(it.height) }
            // The page's own colour, with no line under it: the bar is part of the page, not a band
            // over it.
            .background(
                if (floating) {
                    // A soft wash, so the status icons and buttons stay legible over text.
                    Brush.verticalGradient(0f to colors.page, 0.8f to colors.page.copy(alpha = 0.95f), 1f to colors.page.copy(alpha = 0f))
                } else {
                    SolidColor(colors.page)
                },
            ),
    ) {
        // The navigator draws edge-to-edge: keep the cutout/status area solid bar colour.
        Spacer(
            Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.displayCutout.union(WindowInsets.statusBarsIgnoringVisibility)),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(ReaderTopBarHeight)
                .padding(
                    horizontal = if (wide) {
                        16.dp
                    } else if (floating) {
                        12.dp
                    } else {
                        6.dp
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                colors = IconButtonDefaults.iconButtonColors(contentColor = colors.ink),
                modifier = Modifier.size(48.dp).then(if (floating) Modifier.floatingDisc(colors) else Modifier),
            ) {
                Icon(StackIcons.ArrowBack, contentDescription = "Back")
            }
            if (floating) {
                // On its own pill, so it never runs into the text underneath.
                Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = title,
                        color = colors.muted,
                        style = StackType.Label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .floatingSurface(colors)
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .semantics { heading() },
                    )
                }
            } else {
                Text(
                    text = title,
                    color = colors.ink,
                    style = StackType.Heading,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                        .semantics { heading() },
                )
            }
            IconToggleButton(
                checked = isBookmarked,
                onCheckedChange = { onToggleBookmark() },
                colors = IconButtonDefaults.iconToggleButtonColors(
                    contentColor = colors.ink,
                    checkedContentColor = colors.ink,
                ),
                modifier = Modifier.size(48.dp).then(if (floating) Modifier.floatingDisc(colors) else Modifier),
            ) {
                Icon(
                    imageVector = if (isBookmarked) StackIcons.BookmarkFilled else StackIcons.Bookmark,
                    contentDescription = if (isBookmarked) "Remove bookmark" else "Add bookmark",
                )
            }
        }
    }
}

/** A floating control's own surface: a raised disc with a hairline, so it reads over text. */
private fun Modifier.floatingDisc(colors: ReaderChromeColors): Modifier = this
    .padding(2.dp)
    .floatingSurface(colors)

private fun Modifier.floatingSurface(colors: ReaderChromeColors): Modifier = this
    .clip(CircleShape)
    .background(lerp(colors.page, colors.ink, if (colors.isLight) 0.06f else 0.14f))
    .border(1.dp, colors.rule, CircleShape)

// One 56dp row below the status area, on phones and across a spread alike.
private val ReaderTopBarHeight = 56.dp

// The height over which the page fades out above the controls.
private val PanelFadeRoom = 56.dp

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

private fun chapterPercentLeft(chapterProgression: Double): Int = ceil((1.0 - chapterProgression.coerceIn(0.0, 1.0)) * 100.0).toInt().coerceIn(0, 100)

/**
 * The reader menu's controls: where you are in the chapter and the book, a position slider that
 * scrubs within the chapter, and the four reader actions. A card floating clear of the edges (max 640),
 * drawn in the page's colours.
 */
@Composable
internal fun BoxScope.ReaderControlsPanel(
    visible: Boolean,
    colors: ReaderChromeColors,
    remainingLabel: String?,
    progressPercent: Int?,
    chapterProgression: Double,
    onSeekChapter: (Double) -> Unit,
    onContents: () -> Unit,
    onSearch: () -> Unit,
    onMarks: () -> Unit,
    onDisplay: () -> Unit,
) {
    val windowWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val wide = YomuWidthClass.fromWidth(windowWidth).isWide
    val navInset = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        .asPaddingValues().calculateBottomPadding()
    AnimatedVisibility(
        visible = visible,
        enter = yomuChromeEnter(),
        exit = yomuChromeExit(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // No card: the page's own colour fades in under the controls, as under the top bar.
                .background(
                    Brush.verticalGradient(
                        0f to colors.page.copy(alpha = 0f),
                        // Solid by the caption, so no text shows between the controls.
                        0.24f to colors.page.copy(alpha = 0.98f),
                        1f to colors.page,
                    ),
                )
                .padding(top = PanelFadeRoom, bottom = navInset + if (wide) 20.dp else 8.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 28.dp)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    // Swallow taps so they never reach the page under the controls.
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                ReaderPositionControl(
                    colors = colors,
                    remainingLabel = remainingLabel,
                    progressPercent = progressPercent,
                    chapterProgression = chapterProgression,
                    onSeekChapter = onSeekChapter,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    ReaderPanelAction("Contents", onContents, colors) {
                        Icon(StackIcons.Toc, contentDescription = null, tint = colors.ink)
                    }
                    ReaderPanelAction("Search", onSearch, colors) {
                        Icon(StackIcons.Search, contentDescription = null, tint = colors.ink)
                    }
                    ReaderPanelAction("Bookmarks", onMarks, colors) {
                        Icon(StackIcons.Bookmarks, contentDescription = null, tint = colors.ink)
                    }
                    ReaderPanelAction("Display", onDisplay, colors) {
                        Text(
                            text = "Aa",
                            color = colors.ink,
                            style = StackType.Heading.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The caption row and position slider. The slider scrubs the chapter being read: the thumb shows
 * how far through it you are, dragging previews how much of it would be left, and releasing goes
 * there. Until the page reports the new place, the thumb stays where it was let go.
 */
@Composable
private fun ReaderPositionControl(
    colors: ReaderChromeColors,
    remainingLabel: String?,
    progressPercent: Int?,
    chapterProgression: Double,
    onSeekChapter: (Double) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var preview by remember { mutableStateOf<Float?>(null) }
    var seekTarget by remember { mutableStateOf<Float?>(null) }
    // The page has reported a new place: follow it again.
    LaunchedEffect(chapterProgression) { seekTarget = null }
    // A seek that lands where it started reports nothing new; don't hold the thumb for ever.
    LaunchedEffect(seekTarget) {
        if (seekTarget != null) {
            delay(SeekHoldMillis)
            seekTarget = null
        }
    }
    val previewFraction = preview
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = previewFraction?.let { "${chapterPercentLeft(it.toDouble())}% of chapter left" } ?: remainingLabel.orEmpty(),
            color = if (previewFraction != null) colors.ink else colors.muted,
            style = ReaderFigures,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = progressPercent?.let { "$it%" }.orEmpty(),
            color = colors.muted,
            style = ReaderFigures,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
    val shown = seekTarget ?: chapterProgression.toFloat().coerceIn(0f, 1f)
    ReaderChromeSlider(
        fraction = shown,
        fill = colors.ink,
        track = colors.track,
        contentDescription = "Position in chapter",
        stateDescription = "${100 - chapterPercentLeft(shown.toDouble())}% of chapter read",
        onDrag = { fraction ->
            val step = (fraction * SeekTicks).toInt()
            if (preview?.let { (it * SeekTicks).toInt() } != step) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
            preview = fraction
        },
        onDragEnd = { preview = null },
        onSeek = { fraction ->
            preview = null
            seekTarget = fraction
            onSeekChapter(fraction.toDouble())
        },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
    )
}

/** A tick each tenth of the chapter while scrubbing. */
private const val SeekTicks = 10

private const val SeekHoldMillis = 1_500L

/** A panel action: its icon alone on a floating disc, named for TalkBack. */
@Composable
private fun ReaderPanelAction(label: String, onClick: () -> Unit, colors: ReaderChromeColors, icon: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .floatingSurface(colors)
            .yomuPressable(onClick = onClick, shape = CircleShape)
            .semantics(mergeDescendants = true) { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

/** The chapters a reader can land on: TOC entries with a target. */
internal fun List<ReaderTocItem>.readerChapters(): List<ReaderTocItem> = filter { it.locatorJson != null }

/** The chapter being read: an exact section match first, else the first entry in its resource. */
internal fun List<ReaderTocItem>.currentChapterIndex(currentHref: String?): Int {
    val exact = indexOfFirst { it.id == currentHref }
    return if (exact >= 0) exact else indexOfFirst { it.resourceHref == currentHref }.coerceAtLeast(0)
}
