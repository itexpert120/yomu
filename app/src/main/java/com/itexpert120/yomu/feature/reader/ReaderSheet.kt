package com.itexpert120.yomu.feature.reader

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.itexpert120.yomu.core.designsystem.BackFinger
import com.itexpert120.yomu.core.designsystem.BackSpring
import com.itexpert120.yomu.core.designsystem.LocalYomuSheetBottomInset
import com.itexpert120.yomu.core.designsystem.LocalYomuSheetMotion
import com.itexpert120.yomu.core.designsystem.YomuBottomSheet
import com.itexpert120.yomu.core.designsystem.YomuSheetDisc
import com.itexpert120.yomu.core.designsystem.YomuSheetHeader
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.backReleaseVelocity
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.designsystem.yomuScrollEdgeRule
import com.itexpert120.yomu.core.designsystem.yomuSheetHeight
import com.itexpert120.yomu.core.model.CustomReaderTheme
import com.itexpert120.yomu.core.model.ReaderSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor

/**
 * The Display sheet: the shared [ReaderDisplayMenu] with the reader's own light controls. Its first
 * level is text size, page layout, brightness and the page theme; "Customise" is a second page of the
 * same sheet, with a way back, and opens the fonts, page and screen settings as a third. Each page's
 * title row stays put while the page scrolls under it.
 */
@Composable
internal fun ReaderControlsSheet(
    visible: Boolean,
    state: ReaderUiState,
    onDismiss: () -> Unit,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onResetSettings: () -> Unit,
    onApplyCustomTheme: (CustomReaderTheme) -> Unit,
    onSaveTheme: (name: String) -> Unit,
    onDeleteTheme: (id: String) -> Unit,
    onOpenFontLibrary: () -> Unit,
    onGetScriptFont: () -> Unit,
    onPreviewBrightness: (Float) -> Unit,
    onCommitBrightness: (Float) -> Unit,
    onPreviewDim: (Float) -> Unit,
    onCommitDim: (Float) -> Unit,
) {
    YomuBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        scrollable = false,
        showScrollEdgeShadow = false,
        horizontalContentPadding = 0.dp,
        // The page isn't dimmed, so every change shows on it as it is made.
        dim = false,
    ) { dismiss ->
        ReaderControlsSheetContent(
            state = state,
            dismiss = dismiss,
            onUpdateSettings = onUpdateSettings,
            onResetSettings = onResetSettings,
            onApplyCustomTheme = onApplyCustomTheme,
            onSaveTheme = onSaveTheme,
            onDeleteTheme = onDeleteTheme,
            onOpenFontLibrary = onOpenFontLibrary,
            onGetScriptFont = onGetScriptFont,
            onPreviewBrightness = onPreviewBrightness,
            onCommitBrightness = onCommitBrightness,
            onPreviewDim = onPreviewDim,
            onCommitDim = onCommitDim,
        )
    }
}

/** The reading settings sheet's body, separate from its sheet so it can be previewed. */
@Composable
internal fun ReaderControlsSheetContent(
    state: ReaderUiState,
    dismiss: () -> Unit,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onResetSettings: () -> Unit,
    onApplyCustomTheme: (CustomReaderTheme) -> Unit,
    onSaveTheme: (name: String) -> Unit,
    onDeleteTheme: (id: String) -> Unit,
    onOpenFontLibrary: () -> Unit,
    onGetScriptFont: () -> Unit,
    onPreviewBrightness: (Float) -> Unit,
    onCommitBrightness: (Float) -> Unit,
    onPreviewDim: (Float) -> Unit,
    onCommitDim: (Float) -> Unit,
    // Previews open a further page.
    initialPath: List<ReaderDisplayPage> = listOf(ReaderDisplayPage.Main),
) {
    val s = state.experience.settings
    val gutter = YomuTheme.space.lg
    // The pages from the first to the one on show; back leaves the last.
    var path by rememberSaveable { mutableStateOf(initialPath) }
    val nested = path.size > 1
    // The first page fits its resting height; the others may have been drawn taller.
    val sheet = LocalYomuSheetMotion.current
    LaunchedEffect(nested) { if (!nested) sheet?.takeIf { it.tall }?.settle() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .yomuSheetHeight(fill = false),
    ) {
        ReaderSheetPages(path = path, likely = LikelyDisplayPages, onBack = { path = path.dropLast(1) }, modifier = Modifier.weight(1f, fill = false)) { shown, scroll ->
            // The title is part of its page, and moves with it.
            YomuSheetHeader(
                title = shown.title,
                onClose = dismiss,
                leading = if (shown == ReaderDisplayPage.Main) {
                    null
                } else {
                    {
                        YomuSheetDisc(StackIcons.ArrowBack, "Back", onClick = { if (path.size > 1) path = path.dropLast(1) })
                    }
                },
                modifier = Modifier.padding(horizontal = gutter),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .yomuScrollEdgeRule(top = scroll.canScrollBackward, bottom = scroll.canScrollForward)
                    .verticalScroll(scroll)
                    // Custom theme's palettes come and go; the sheet's height follows on the spring.
                    .animateContentSize(if (yomuAnimationsEnabled()) MaterialTheme.motionScheme.defaultSpatialSpec() else snap())
                    .padding(top = YomuTheme.space.sm, bottom = YomuTheme.space.xs + LocalYomuSheetBottomInset.current),
            ) {
                ReaderDisplayMenu(
                    page = shown,
                    onOpenPage = { path = path + it },
                    settings = s,
                    onUpdateSettings = onUpdateSettings,
                    customThemes = state.customThemes,
                    customFonts = state.installedFonts,
                    script = state.script,
                    onGetScriptFont = onGetScriptFont,
                    onApplyCustomTheme = onApplyCustomTheme,
                    onSaveTheme = {
                        onSaveTheme(it)
                        // To the themes, where the new one is.
                        path = path.take(1)
                    },
                    onDeleteTheme = {
                        it?.let(onDeleteTheme)
                        path = path.take(1)
                    },
                    onGetFonts = onOpenFontLibrary,
                    gutter = gutter,
                    brightness = { BrightnessControl(s, onUpdateSettings, onPreviewBrightness, onCommitBrightness) },
                    brightnessAuto = { BrightnessAutoButton(s, onUpdateSettings) },
                    extraDim = { ExtraDimControl(s.dimLevel, onPreviewDim, onCommitDim) },
                    onReset = onResetSettings,
                )
            }
        }
    }
}

/**
 * A sheet's pages, each over the one it opened from. The [likely] next ones are composed and
 * measured while the page before them rests, so going there only moves what is ready. One page fades
 * out, then the next fades in, both drifting the same short way on the sheet's plain colour, so their
 * words never lie over each other; back is the same in reverse, and a back gesture draws it with the
 * finger. One value, the depth, moves them and the sheet's height, read in layout and drawing. A
 * page out of sight isn't placed: nothing can touch or read it.
 */
@Composable
internal fun <P : Any> ReaderSheetPages(
    path: List<P>,
    // The page most likely shown at each depth, as deep as the sheet goes.
    likely: List<P>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(P, ScrollState) -> Unit,
) {
    val deepest = likely.lastIndex
    val depth = path.lastIndex
    val at = remember { Animatable(depth.toFloat()) }
    var composed by remember { mutableIntStateOf(depth) }
    // What was last at each depth: it stays while it leaves. Before that, the likeliest one, made ready.
    val shown = remember { likely.toMutableStateList() }
    path.forEachIndexed { index, page -> if (shown[index] != page) shown[index] = page }
    val scrolls = List(deepest + 1) { rememberScrollState() }
    // Each page's own height, set while it is measured; state, as a change inside a page the one before keeps tall is one only here.
    val heights = remember { likely.map { 0 }.toMutableStateList() }
    val animate = yomuAnimationsEnabled()
    LaunchedEffect(path) {
        val target = depth.toFloat()
        val deeper = target > at.value
        composed = maxOf(composed, depth)
        // What wasn't ready is built on the tap: let that frame pass before moving.
        if (deeper) withFrameNanos { }
        if (animate) at.animateTo(target, BackSpring, if (target > at.value) 4f else -backReleaseVelocity(0f)) else at.snapTo(target)
        // Each visit starts at the top; a page gone back to is where it was left.
        scrolls.drop(depth + 1).forEach { it.scrollTo(0) }
        if (depth < deepest) {
            // Once this page has come to rest.
            delay(PrepareNextMillis)
            composed = maxOf(composed, depth + 1)
        }
    }
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    PredictiveBackHandler(enabled = depth > 0) { events ->
        val finger = BackFinger(density)
        try {
            events.collect {
                finger.add(it)
                if (animate) at.snapTo(depth - finger.pull * BackPullShare)
            }
            onBack()
        } catch (e: CancellationException) {
            scope.launch { at.animateTo(depth.toFloat(), BackSpring) }
            throw e
        }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Layout(
        modifier = modifier.fillMaxWidth().clipToBounds(),
        content = {
            for (level in 0..composed) {
                Box(
                    Modifier
                        .graphicsLayer {
                            // How far this page is from being the one on show: under a deeper one, or still to come.
                            val away = at.value - level
                            val gone = abs(away).coerceAtMost(1f)
                            translationX = -PageDrift.toPx() * away.coerceIn(-1f, 1f) * if (rtl) -1f else 1f
                            alpha = (1f - gone / PageFadeShare).coerceIn(0f, 1f)
                        }
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints.copy(minHeight = 0))
                            heights[level] = placeable.height
                            layout(placeable.width, maxOf(placeable.height, constraints.minHeight)) { placeable.place(0, 0) }
                        },
                ) { key(shown[level]) { Column { content(shown[level], scrolls[level]) } } }
            }
        },
    ) { measurables, constraints ->
        var tallest = 0
        val pages = measurables.mapIndexed { level, it -> it.measure(constraints.copy(minHeight = tallest)).also { tallest = maxOf(tallest, heights[level]) } }
        val position = at.value.coerceIn(0f, deepest.toFloat())
        val under = floor(position).toInt().coerceAtMost(pages.lastIndex)
        val height = lerp(heights[under], heights[(under + 1).coerceAtMost(pages.lastIndex)], position - under)
        layout(constraints.maxWidth, height) {
            pages.forEachIndexed { level, it ->
                val covered = position - level
                if (covered > -1f && covered < 1f) it.place(0, 0)
            }
        }
    }
}

private val LikelyDisplayPages = listOf(ReaderDisplayPage.Main, ReaderDisplayPage.Customise, ReaderDisplayPage.Font)
private val PageDrift = 40.dp

/** Each page is gone just past half-way, so the two only meet when both are faint. */
private const val PageFadeShare = 0.55f

/** How much of the way back the finger draws before it lets go. */
private const val BackPullShare = 0.22f
private const val PrepareNextMillis = 700L

/** Brightness: a thick bar between a dim and a bright sun. Moving it takes over from the system. */
@Composable
private fun BrightnessControl(
    s: ReaderSettings,
    onUpdateSettings: (ReaderSettings) -> Unit,
    onPreviewBrightness: (Float) -> Unit,
    onCommitBrightness: (Float) -> Unit,
) {
    val stack = YomuTheme.stack
    val auto = s.useSystemBrightness
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(StackIcons.LightMode, contentDescription = null, tint = stack.muted, modifier = Modifier.size(16.dp))
        ReaderChromeSlider(
            fraction = s.brightness,
            onSeek = {
                if (auto) {
                    onUpdateSettings(s.copy(useSystemBrightness = false, brightness = it))
                } else {
                    onCommitBrightness(it)
                }
            },
            onDrag = onPreviewBrightness,
            fill = if (auto) stack.faint.copy(alpha = 0.45f) else stack.ink,
            track = stack.track,
            look = ReaderSliderLook.Bar,
            contentDescription = "Brightness",
            stateDescription = if (auto) "Follows the system" else s.brightness.asPercent(),
            modifier = Modifier.weight(1f),
        )
        Icon(StackIcons.LightMode, contentDescription = null, tint = stack.muted, modifier = Modifier.size(24.dp))
    }
}

/** The button beside the text size: brightness follows the system while it is on. */
@Composable
private fun BrightnessAutoButton(s: ReaderSettings, onUpdateSettings: (ReaderSettings) -> Unit) {
    ReaderRoundButton(
        icon = if (s.useSystemBrightness) StackIcons.BrightnessAuto else StackIcons.LightMode,
        description = "Automatic brightness",
        onClick = { onUpdateSettings(s.copy(useSystemBrightness = !s.useSystemBrightness)) },
        state = if (s.useSystemBrightness) "On" else "Off",
        role = Role.Switch,
    )
}

/** Extra dim below the device's lowest brightness; "Off" at none. */
@Composable
private fun ExtraDimControl(level: Float, onPreviewDim: (Float) -> Unit, onCommitDim: (Float) -> Unit) {
    ReaderSliderRow(
        label = "Extra dim",
        value = if (level > 0f) level.asPercent() else "Off",
        fraction = level,
        onSeek = onCommitDim,
        onDrag = onPreviewDim,
    )
}
