package com.itexpert120.yomu.feature.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuBackPreviewHandler
import com.itexpert120.yomu.core.designsystem.YomuBookCoverAspectRatio
import com.itexpert120.yomu.core.designsystem.YomuCoverTheme
import com.itexpert120.yomu.core.designsystem.YomuDesignTheme
import com.itexpert120.yomu.core.designsystem.YomuIconButton
import com.itexpert120.yomu.core.designsystem.YomuMenu
import com.itexpert120.yomu.core.designsystem.YomuMenuItem
import com.itexpert120.yomu.core.designsystem.YomuShapeTokens
import com.itexpert120.yomu.core.designsystem.YomuSlider
import com.itexpert120.yomu.core.designsystem.YomuSurfaceTheme
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.rememberYomuBackPreviewState
import com.itexpert120.yomu.core.designsystem.stackCoverShadow
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuBackPreview
import com.itexpert120.yomu.core.designsystem.yomuPressable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

/** The colour under the player for a book without a cover. */
private val NoCoverTone = Color(0xFF5A625E)

/**
 * The read-aloud player over the whole screen, in the cover's colour. It comes up from the bottom,
 * and goes back down with a swipe, its arrow or a back; the voice reads on.
 */
@Composable
internal fun ReadAloudPlayerScreen(
    visible: Boolean,
    sheetVisible: Boolean,
    state: ReadAloudUi,
    title: String,
    coverPath: String?,
    coverTone: Int?,
    onCommand: (ReadAloudCommand) -> Unit,
) {
    val shown = remember { MutableTransitionState(false) }
    shown.targetState = visible
    if (!shown.currentState && !shown.targetState && shown.isIdle) return
    // What was read last stays while the player leaves.
    var last by remember { mutableStateOf(state) }
    if (state.active) last = state
    val close = { onCommand(ReadAloudCommand.ClosePlayer) }
    val animate = yomuAnimationsEnabled()
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            window.setDimAmount(0f)
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        val back = rememberYomuBackPreviewState()
        YomuBackPreviewHandler(back, onBack = close)
        val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
        val pulled = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val far = with(LocalDensity.current) { 140.dp.toPx() }
        val fling = with(LocalDensity.current) { 900.dp.toPx() }
        AnimatedVisibility(
            visibleState = shown,
            enter = if (animate) slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } else EnterTransition.None,
            exit = if (animate) slideOutVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } else ExitTransition.None,
        ) {
            YomuCoverTheme(coverTone?.let(::Color) ?: NoCoverTone) {
                ReadAloudPlayerPage(
                    state = last,
                    title = title,
                    coverPath = coverPath,
                    onCommand = onCommand,
                    modifier = Modifier
                        .graphicsLayer { translationY = pulled.value }
                        .yomuBackPreview(back)
                        .draggable(
                            state = rememberDraggableState { delta -> scope.launch { pulled.snapTo((pulled.value + delta).coerceAtLeast(0f)) } },
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity ->
                                if (pulled.value > far || velocity > fling) close() else pulled.animateTo(0f, spatial, velocity)
                            },
                        ),
                )
                val stack = YomuTheme.stack
                YomuSurfaceTheme(remember(stack) { stack.copy(elevated = stack.raised, raised = stack.lifted, lifted = stack.track) }) {
                    ReadAloudSheet(visible = sheetVisible, state = last, onCommand = onCommand)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadAloudPlayerPage(
    state: ReadAloudUi,
    title: String,
    coverPath: String?,
    onCommand: (ReadAloudCommand) -> Unit,
    modifier: Modifier = Modifier,
    textFirst: Boolean = false,
) {
    var asText by rememberSaveable { mutableStateOf(textFirst) }
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(YomuTheme.stack.sheet)
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility.union(WindowInsets.navigationBarsIgnoringVisibility).union(WindowInsets.displayCutout)),
    ) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                PlayerStage(state, title, coverPath, asText, onCommand, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight().widthIn(max = 480.dp)) {
                    PlayerTop(title, onCommand)
                    Spacer(Modifier.weight(1f))
                    PlayerControls(state, title, asText, { asText = !asText }, onCommand)
                    Spacer(Modifier.weight(1f))
                }
            }
        } else {
            Column(
                Modifier.align(Alignment.Center).fillMaxHeight().widthIn(max = 560.dp).padding(horizontal = 24.dp).padding(bottom = 8.dp),
            ) {
                PlayerTop(title, onCommand)
                PlayerStage(state, title, coverPath, asText, onCommand, Modifier.weight(1f).fillMaxWidth().padding(vertical = 20.dp))
                PlayerControls(state, title, asText, { asText = !asText }, onCommand)
            }
        }
    }
}

@Composable
private fun PlayerTop(title: String, onCommand: (ReadAloudCommand) -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        // Its icon, not its touch area, stands on the margin.
        YomuIconButton(
            icon = StackIcons.KeyboardArrowDown,
            contentDescription = "Close player",
            onClick = { onCommand(ReadAloudCommand.ClosePlayer) },
            tint = YomuTheme.stack.ink,
            modifier = Modifier.graphicsLayer { translationX = -12.dp.toPx() },
        )
        Text(
            title,
            color = YomuTheme.stack.ink,
            style = StackType.Label,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.size(48.dp))
    }
}

/** The cover, or the chapter's own words. */
@Composable
private fun PlayerStage(
    state: ReadAloudUi,
    title: String,
    coverPath: String?,
    asText: Boolean,
    onCommand: (ReadAloudCommand) -> Unit,
    modifier: Modifier,
) {
    Crossfade(asText && state.chapter != null, modifier, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(), label = "playerStage") { text ->
        val chapter = state.chapter
        if (text && chapter != null) {
            SpokenText(chapter, state.sentence, onCommand)
        } else {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val width = minOf(maxWidth * 0.86f, maxHeight * YomuBookCoverAspectRatio, 340.dp)
                Box(
                    Modifier.size(width, width / YomuBookCoverAspectRatio).stackCoverShadow().clip(YomuShapeTokens.cover).background(YomuTheme.stack.raised),
                    contentAlignment = Alignment.Center,
                ) {
                    if (coverPath != null) {
                        AsyncImage(File(coverPath), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Text(title, color = YomuTheme.stack.ink, style = StackType.Section, textAlign = TextAlign.Center, modifier = Modifier.padding(20.dp))
                    }
                }
            }
        }
    }
}

/** The chapter as it is spoken: the sentence being read is bright and stays near the top; a tap reads on from another. */
@Composable
private fun SpokenText(chapter: SpokenChapter, sentence: Int, onCommand: (ReadAloudCommand) -> Unit) = key(chapter) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = sentence)
    val dragged by list.interactionSource.collectIsDraggedAsState()
    // Scrolled away by hand, it waits a moment before going back to the voice.
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(dragged) {
        if (dragged) {
            held = true
        } else if (held) {
            delay(4_000)
            held = false
        }
    }
    LaunchedEffect(sentence, held) { if (!held) list.animateScrollToItem(sentence) }
    val stack = YomuTheme.stack
    val fade = 40.dp
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(top = 72.dp, bottom = 160.dp),
        modifier = Modifier.fillMaxSize().drawWithContent {
            drawContent()
            val h = fade.toPx()
            val clear = stack.sheet.copy(alpha = 0f)
            drawRect(Brush.verticalGradient(listOf(stack.sheet, clear), 0f, h), size = Size(size.width, h))
            drawRect(
                Brush.verticalGradient(listOf(clear, stack.sheet), size.height - h, size.height),
                topLeft = Offset(0f, size.height - h),
                size = Size(size.width, h),
            )
        },
    ) {
        itemsIndexed(chapter.sentences) { index, text ->
            val now = index == sentence
            val color by animateColorAsState(
                if (now) stack.ink else stack.ink.copy(alpha = 0.6f),
                MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "sentence",
            )
            Text(
                text,
                color = color,
                style = StackType.Section.copy(lineHeight = 30.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .yomuPressable(
                        onClick = { onCommand(ReadAloudCommand.JumpTo(chapter.key, index)) },
                        pressedScale = 1f,
                        shape = RoundedCornerShape(12.dp),
                    )
                    .semantics { selected = now }
                    .padding(vertical = 7.dp),
            )
        }
    }
}

@Composable
private fun PlayerControls(state: ReadAloudUi, title: String, asText: Boolean, onToggleText: () -> Unit, onCommand: (ReadAloudCommand) -> Unit) {
    val stack = YomuTheme.stack
    Column {
        Text(
            state.chapter?.title ?: title,
            color = stack.ink,
            style = StackType.Section,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        ChapterSlider(state, onCommand)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Transport("Previous chapter", StackIcons.SkipPreviousFilled, 30.dp) { onCommand(ReadAloudCommand.PreviousChapter) }
            Transport("Previous sentence", StackIcons.FastRewindFilled, 34.dp) { onCommand(ReadAloudCommand.Previous) }
            Box(
                Modifier
                    .size(72.dp)
                    .yomuPressable(onClick = { onCommand(ReadAloudCommand.PlayPause) }, shape = CircleShape, pressColor = stack.onInk)
                    .clip(CircleShape)
                    .background(stack.ink)
                    .semantics { contentDescription = if (state.playing) "Pause" else "Play" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (state.playing) StackIcons.PauseFilled else StackIcons.PlayArrowFilled, null, Modifier.size(40.dp), tint = stack.onInk)
            }
            Transport("Next sentence", StackIcons.FastForwardFilled, 34.dp) { onCommand(ReadAloudCommand.Next) }
            Transport("Next chapter", StackIcons.SkipNextFilled, 30.dp) { onCommand(ReadAloudCommand.NextChapter) }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            PlayerOption("Speed and voice, ${rateLabel(state.rate)}", { onCommand(ReadAloudCommand.OpenOptions) }) {
                Text(rateLabel(state.rate), color = stack.ink, style = StackType.ButtonSmall)
            }
            SleepOptionButton(state.sleep, onCommand)
            PlayerOption(if (asText) "Show the cover" else "Show the text", onToggleText, on = asText) {
                Icon(StackIcons.Notes, contentDescription = null, tint = stack.ink, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** Through the chapter by its characters; let go, the voice reads on from there. */
@Composable
private fun ChapterSlider(state: ReadAloudUi, onCommand: (ReadAloudCommand) -> Unit) {
    val chapter = state.chapter
    val at = chapter?.startOf(state.sentence) ?: 0f
    var held by remember(chapter) { mutableStateOf<Float?>(null) }
    var sent by remember(chapter) { mutableFloatStateOf(-1f) }
    // The place let go at stays until the voice is there.
    LaunchedEffect(at) { if (sent >= 0f) held = null }
    val shown = held ?: at
    val left = chapter?.minutes(1f - shown, state.rate)
    val leftWords = if (left == null) {
        ""
    } else if (left < 1) {
        "Under a minute left"
    } else {
        "$left min left"
    }
    YomuSlider(
        value = shown,
        onValueChange = {
            sent = -1f
            held = it
        },
        onValueChangeFinished = {
            val to = held
            if (chapter != null && to != null) {
                val sentence = chapter.sentenceAt(to)
                if (sentence == state.sentence) held = null else sent = to
                onCommand(ReadAloudCommand.JumpTo(chapter.key, sentence))
            }
        },
        enabled = chapter != null,
        modifier = Modifier.semantics {
            contentDescription = "Place in chapter"
            stateDescription = leftWords
        },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("${(shown * 100).roundToInt()}%", color = YomuTheme.stack.muted, style = StackType.Value)
        Text(leftWords, color = YomuTheme.stack.muted, style = StackType.Value)
    }
}

@Composable
private fun Transport(description: String, icon: ImageVector, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).yomuPressable(onClick = onClick, shape = CircleShape).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = YomuTheme.stack.ink, modifier = Modifier.size(size)) }
}

@Composable
private fun SleepOptionButton(sleep: SleepOption, onCommand: (ReadAloudCommand) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val on = sleep != SleepOption.Off
    Box {
        PlayerOption("Stop after, ${sleep.label}", { open = true }, on = on) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(StackIcons.Bedtime, contentDescription = null, tint = YomuTheme.stack.ink, modifier = Modifier.size(24.dp))
                if (on) Text(sleep.label, color = YomuTheme.stack.ink, style = StackType.ButtonSmall)
            }
        }
        YomuMenu(expanded = open, onDismiss = { open = false }) {
            SleepOption.entries.forEach { option ->
                YomuMenuItem(
                    text = option.menuLabel,
                    onClick = {
                        open = false
                        onCommand(ReadAloudCommand.SetSleep(option))
                    },
                    selected = option == sleep,
                )
            }
        }
    }
}

private val SleepOption.menuLabel: String
    get() = when (this) {
        SleepOption.Off -> "Don’t stop"
        SleepOption.Chapter -> "After this chapter"
        else -> "After $label"
    }

@Composable
private fun PlayerOption(description: String, onClick: () -> Unit, on: Boolean = false, content: @Composable () -> Unit) {
    val stack = YomuTheme.stack
    Box(
        Modifier
            .height(48.dp)
            .widthIn(min = 56.dp)
            .yomuPressable(onClick = onClick, shape = CircleShape)
            .clip(CircleShape)
            .background(if (on) stack.raised else Color.Transparent)
            .semantics { contentDescription = description }
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun PlayerPreview() = PlayerPreview(textFirst = false)

@Preview(widthDp = 360, heightDp = 780, fontScale = 1.3f)
@Composable
private fun PlayerTextPreview() = PlayerPreview(textFirst = true)

@Preview(widthDp = 780, heightDp = 360)
@Composable
private fun PlayerLandscapePreview() = PlayerPreview(textFirst = false)

@Composable
private fun PlayerPreview(textFirst: Boolean) = YomuDesignTheme {
    YomuCoverTheme(Color(0xFF7A3B2A)) {
        ReadAloudPlayerPage(
            state = ReadAloudUi(
                active = true,
                playing = true,
                sleep = SleepOption.Half,
                chapter = SpokenChapter(
                    "1",
                    "Chapter I",
                    listOf("The old woman paused, as though hesitating.", "“Step in, my good sir.”", "The little room was brightly lighted up at that moment by the setting sun."),
                ),
                sentence = 1,
            ),
            title = "Crime and Punishment",
            coverPath = null,
            onCommand = {},
            textFirst = textFirst,
        )
    }
}
