package com.itexpert120.yomu.feature.reader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable
import com.itexpert120.yomu.core.model.ReaderSettings
import kotlin.math.roundToInt

/**
 * Stack's reader chrome takes the page colour as its surface: every chrome colour is derived from
 * the reading theme, so Paper, Sepia, Night, Black and custom pages each get matching bars.
 */
@Immutable
internal data class ReaderChromeColors(
    /** The page, and the top bar / footer surface. */
    val page: Color,
    /** The controls panel: the page itself on light pages, one faint step up on dark ones. */
    val panel: Color,
    /** Titles, icons and the slider fill. */
    val ink: Color,
    /** Captions, inactive actions and footer text. */
    val muted: Color,
    /** The hairline under the top bar and above the panel. */
    val rule: Color,
    /** Slider track. */
    val track: Color,
    val isLight: Boolean,
)

internal fun ReaderSettings.chromeColors(): ReaderChromeColors {
    val colors = pageColors()
    return ReaderChromeColors(
        page = colors.desk,
        panel = colors.sheet,
        ink = colors.ink,
        muted = colors.muted,
        rule = colors.rule,
        track = colors.track,
        isLight = !colors.isDark,
    )
}

/** The default reading font, for reading-text previews in sheets (highlights, notes, search context). */
@Composable
internal fun rememberReadingSerif(): FontFamily {
    val assets = LocalContext.current.assets
    return remember(assets) {
        FontFamily(Font("fonts/Lora-Regular.ttf", assets), Font("fonts/Lora-Italic.ttf", assets, style = FontStyle.Italic))
    }
}

/** A sheet's section label: Stack's 13/600 muted, sentence case. */
@Composable
internal fun ReaderSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = YomuTheme.stack.muted,
        style = StackType.Label,
        modifier = modifier,
    )
}

/** A full-bleed 1dp rule. */
@Composable
internal fun ReaderRule(modifier: Modifier = Modifier, color: Color = YomuTheme.stack.rule) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/** How [ReaderChromeSlider] draws: Stack's bar handle, a round knob, a thick filled bar, or that bar over the page. */
internal enum class ReaderSliderLook { Handle, Knob, Bar, FloatingBar }

/**
 * Stack's slider in explicit colours (4dp track, ink fill, 6×24 handle), for chrome drawn in the
 * page's colours. The drag position is held here and read only while drawing; [onDrag] reports it
 * and [onSeek] fires once on release. With [holds], a finger resting on it starts a drag too, for a
 * slider nothing scrolls under. Accessible as an adjustable range.
 */
@Composable
internal fun ReaderChromeSlider(
    fraction: Float,
    onSeek: (Float) -> Unit,
    fill: Color,
    track: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
    stateDescription: String? = null,
    enabled: Boolean = true,
    onDrag: ((Float) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    look: ReaderSliderLook = ReaderSliderLook.Handle,
    holds: Boolean = false,
) {
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // Where along the track a touch at x is: it runs from the right under right-to-left.
    fun fractionAt(x: Float, width: Int) = (if (rtl) 1f - x / width else x / width).coerceIn(0f, 1f)
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(fraction) }
    // Where the slider stood when the finger took it.
    var dragOrigin by remember { mutableFloatStateOf(fraction) }
    val currentFraction by rememberUpdatedState(fraction)

    fun take(at: Float) {
        dragging = true
        dragOrigin = currentFraction.coerceIn(0f, 1f)
        dragFraction = at
        currentOnDrag?.invoke(at)
    }

    fun move(change: PointerInputChange, amount: Float, width: Int) {
        change.consume()
        dragFraction = (dragFraction + (if (rtl) -amount else amount) / width).coerceIn(0f, 1f)
        currentOnDrag?.invoke(dragFraction)
    }

    fun letGo(seek: Boolean) {
        dragging = false
        if (seek) currentOnSeek(dragFraction)
        currentOnDragEnd?.invoke()
    }
    // The bar swells under the finger.
    val held = animateFloatAsState(if (dragging) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "sliderHeld")
    val shown = { if (dragging) dragFraction else fraction.coerceIn(0f, 1f) }
    Box(
        modifier = modifier
            // The minimum touch target; the track and handle are drawn in its middle.
            .height(48.dp)
            .semantics {
                this.contentDescription = contentDescription
                stateDescription?.let { this.stateDescription = it }
                progressBarRangeInfo = ProgressBarRangeInfo(fraction.coerceIn(0f, 1f), 0f..1f)
                if (enabled) {
                    setProgress { value ->
                        currentOnSeek(value.coerceIn(0f, 1f))
                        true
                    }
                }
            }
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(rtl, holds) {
                            if (holds) {
                                detectHeldDrag(
                                    onTap = { currentOnSeek(fractionAt(it, size.width)) },
                                    onStart = { take(fractionAt(it, size.width)) },
                                    onMove = { change, amount -> move(change, amount, size.width) },
                                    onEnd = ::letGo,
                                )
                                return@pointerInput
                            }
                            detectTapGestures { offset ->
                                currentOnSeek(fractionAt(offset.x, size.width))
                            }
                        }
                        .pointerInput(rtl, holds) {
                            if (holds) return@pointerInput
                            detectHorizontalDragGestures(
                                onDragStart = { offset -> take(fractionAt(offset.x, size.width)) },
                                onDragEnd = { letGo(seek = true) },
                                onDragCancel = { letGo(seek = false) },
                            ) { change, amount -> move(change, amount, size.width) }
                        }
                } else {
                    Modifier
                },
            )
            .drawBehind {
                if (look == ReaderSliderLook.Bar || look == ReaderSliderLook.FloatingBar) {
                    val height = (10f + 6f * held.value).dp.toPx()
                    if (look == ReaderSliderLook.FloatingBar) drawBarShadow(height)
                    drawBar(shown(), rtl, height, fill, track)
                    if (holds && held.value > 0f) drawOrigin(dragOrigin, shown(), rtl, height, fill, track, held.value.coerceIn(0f, 1f))
                    return@drawBehind
                }
                if (look == ReaderSliderLook.Knob) {
                    drawKnob(shown(), rtl, fill, track)
                    return@drawBehind
                }
                val trackHeight = 4.dp.toPx()
                val handleWidth = 6.dp.toPx()
                val handleHeight = 24.dp.toPx()
                val y = size.height / 2
                val x = (if (rtl) 1f - shown() else shown()) * size.width
                drawRoundRect(track, Offset(0f, y - trackHeight / 2), Size(size.width, trackHeight), CornerRadius(trackHeight / 2))
                val filledFrom = if (rtl) x else 0f
                val filled = if (rtl) size.width - x else x
                drawRoundRect(fill, Offset(filledFrom, y - trackHeight / 2), Size(filled, trackHeight), CornerRadius(trackHeight / 2))
                drawRoundRect(
                    fill,
                    Offset((x - handleWidth / 2).coerceIn(0f, size.width - handleWidth), y - handleHeight / 2),
                    Size(handleWidth, handleHeight),
                    CornerRadius(handleWidth / 2),
                )
            },
    )
}

/** A capsule filled from its start, with no handle; the fill is cut by the capsule's own ends. */
private fun DrawScope.drawBar(fraction: Float, rtl: Boolean, height: Float, fill: Color, track: Color) {
    val top = (size.height - height) / 2
    val capsule = Path().apply { addRoundRect(RoundRect(0f, top, size.width, top + height, CornerRadius(height / 2))) }
    val filled = size.width * fraction
    clipPath(capsule) {
        drawRect(track, Offset(0f, top), Size(size.width, height))
        drawRect(fill, Offset(if (rtl) size.width - filled else 0f, top), Size(filled, height))
    }
}

/** A notch in the bar at [origin], where the finger took it, in the colour that shows there. */
private fun DrawScope.drawOrigin(origin: Float, fraction: Float, rtl: Boolean, height: Float, fill: Color, track: Color, alpha: Float) {
    val width = 3.dp.toPx()
    val tall = height * 0.5f
    val x = ((if (rtl) 1f - origin else origin) * size.width).coerceIn(height / 2, size.width - height / 2)
    drawRoundRect(if (origin < fraction) track else fill, Offset(x - width / 2, (size.height - tall) / 2), Size(width, tall), CornerRadius(width / 2), alpha = alpha)
}

private const val SliderHoldMillis = 180L

private class Slop(val change: PointerInputChange?)

/** A drag along the slider that a finger resting on it starts as well as one moving; anything shorter is a tap. */
private suspend fun PointerInputScope.detectHeldDrag(
    onTap: (x: Float) -> Unit,
    onStart: (x: Float) -> Unit,
    onMove: (PointerInputChange, Float) -> Unit,
    onEnd: (seek: Boolean) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    // Null once the finger has rested.
    val slop = withTimeoutOrNull(SliderHoldMillis) { Slop(awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }) }
    if (slop != null && slop.change == null) {
        val up = currentEvent.changes.firstOrNull { it.id == down.id }
        if (up != null && up.changedToUp()) {
            up.consume()
            onTap(up.position.x)
        }
        return@awaitEachGesture
    }
    var done = false
    try {
        onStart((slop?.change ?: down).position.x)
        val lifted = horizontalDrag(down.id) { onMove(it, it.positionChange().x) }
        done = true
        onEnd(lifted)
    } finally {
        if (!done) onEnd(false)
    }
}

/** Just enough to lift the bar off the page: two rings, so it costs no blur. */
private fun DrawScope.drawBarShadow(height: Float) {
    for ((spread, alpha) in listOf(1.5.dp to 0.04f, 0.5.dp to 0.08f)) {
        val s = spread.toPx()
        val tall = height + s * 2
        drawRoundRect(Color.Black, Offset(-s, (size.height - tall) / 2 + s), Size(size.width + s * 2, tall), CornerRadius(tall / 2), alpha = alpha)
    }
}

/** A thin track and a white knob that stays inside its ends. */
private fun DrawScope.drawKnob(fraction: Float, rtl: Boolean, fill: Color, track: Color) {
    val height = 4.dp.toPx()
    val radius = 12.dp.toPx()
    val y = size.height / 2
    val along = radius + (size.width - radius * 2) * fraction
    val x = if (rtl) size.width - along else along
    val round = CornerRadius(height / 2)
    drawRoundRect(track, Offset(0f, y - height / 2), Size(size.width, height), round)
    drawRoundRect(fill, Offset(if (rtl) x else 0f, y - height / 2), Size(along, height), round)
    // A soft static shadow: two rings, so it costs no blur.
    drawCircle(Color.Black, radius + 1.5.dp.toPx(), Offset(x, y + 1.dp.toPx()), alpha = 0.05f)
    drawCircle(Color.Black, radius + 0.5.dp.toPx(), Offset(x, y + 0.5.dp.toPx()), alpha = 0.12f)
    drawCircle(Color.White, radius, Offset(x, y))
}

/** A 2dp indeterminate line — Stack's only loading indicator besides skeletons. */
@Composable
internal fun ReaderLoadingLine(color: Color, track: Color, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        modifier = modifier.height(2.dp),
        color = color,
        trackColor = track,
        strokeCap = StrokeCap.Round,
        gapSize = 0.dp,
    )
}

/** Stack's pill buttons, in explicit colours so they also work on a reading-theme page. */
internal enum class ReaderPillStyle { Primary, Secondary }

@Composable
internal fun ReaderPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: ReaderPillStyle = ReaderPillStyle.Primary,
    icon: ImageVector? = null,
    ink: Color = YomuTheme.stack.ink,
    surface: Color = YomuTheme.stack.sheet,
    border: Color = YomuTheme.stack.track,
    height: Dp = 48.dp,
    enabled: Boolean = true,
) {
    val primary = style == ReaderPillStyle.Primary
    val container = if (primary) ink else surface
    val content = if (primary) surface else ink
    Row(
        modifier = modifier
            .heightIn(min = height)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .clip(CircleShape)
            .yomuPressable(onClick = onClick, enabled = enabled, shape = CircleShape, pressColor = content)
            .background(container)
            .then(if (primary) Modifier else Modifier.border(BorderStroke(1.5.dp, border), CircleShape))
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        Text(text = text, color = content, style = StackType.Heading, maxLines = 1)
    }
}

/** A dashed outline (Stack's "add" and "custom" affordances), drawn behind the content. */
internal fun Modifier.readerDashedBorder(color: Color, radius: Dp, width: Dp = 1.5.dp): Modifier = drawBehind {
    val stroke = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}

/**
 * Stack's choice chip: 36 tall, a 1.5dp track outline on the sheet, filled ink with on-ink text when
 * [selected] (with a check when [showCheck]). [role] sets whether it reads as a toggle or a radio.
 */
@Composable
internal fun ReaderChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.Checkbox,
    showCheck: Boolean = false,
    leadingIcon: ImageVector? = null,
    dashed: Boolean = false,
    labelStyle: TextStyle = StackType.Label,
) {
    val stack = YomuTheme.stack
    val content = if (selected) stack.onInk else stack.body
    val icon = if (selected && showCheck) StackIcons.Check else leadingIcon
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .clip(CircleShape)
            .background(if (selected) stack.ink else stack.sheet)
            .then(
                when {
                    selected -> Modifier
                    dashed -> Modifier.readerDashedBorder(stack.track, 18.dp)
                    else -> Modifier.border(1.5.dp, stack.track, CircleShape)
                },
            )
            .then(
                if (role == Role.Checkbox) {
                    Modifier.toggleable(value = selected, enabled = enabled, role = role, onValueChange = { onClick() })
                } else {
                    Modifier.selectable(selected = selected, enabled = enabled, role = role, onClick = onClick)
                },
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Text(text = label, color = content, style = labelStyle, maxLines = 1)
    }
}

/** Percent text helper. */
internal fun Float.asPercent(): String = "${(this * 100).roundToInt()}%"
