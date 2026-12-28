package com.itexpert120.yomu.core.designsystem

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.itexpert120.yomu.core.designsystem.icons.StackIcons

/**
 * The app's one popup menu: a rounded card by what opened it, at most five [YomuMenuItem] rows. It
 * grows out of the corner nearest what opened it as it fades in, and fades back a little towards it,
 * as one picture (both read while drawing).
 */
@Composable
fun YomuMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shown = remember { Animatable(0f) }
    var present by remember { mutableStateOf(false) }
    if (expanded) present = true
    LaunchedEffect(expanded) {
        val target = if (expanded) 1f else 0f
        if (yomuAnimationsEnabled()) shown.animateTo(target, YomuMotion.glide(if (expanded) MenuOpenStiffness else MenuCloseStiffness, 0.001f)) else shown.snapTo(target)
        if (!expanded) present = false
    }
    if (!present) return
    val density = LocalDensity.current
    val origin = remember { mutableStateOf(TransformOrigin(1f, 0f)) }
    val place = remember(density, offset) { MenuPlace(density, offset) { origin.value = it } }
    val stack = YomuTheme.stack
    Popup(popupPositionProvider = place, onDismissRequest = onDismiss, properties = PopupProperties(focusable = expanded)) {
        Box(
            Modifier
                // Room for the shadow; a tap there is a tap outside.
                .pointerInput(Unit) { detectTapGestures { onDismiss() } }
                .padding(MenuShadowRoom)
                .graphicsLayer {
                    val at = shown.value
                    // On its way out it only sinks back a little.
                    val from = if (expanded) 0.72f else 0.94f
                    val scale = lerp(from, 1f, at)
                    scaleX = scale
                    scaleY = scale
                    alpha = if (expanded) (at / 0.55f).coerceIn(0f, 1f) else at
                    transformOrigin = origin.value
                    // The shadow and the rows fade as one, and clear of the layer's own edge.
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .yomuStretchShadow(MenuCorner, if (stack.isDark) MenuShadowDark else MenuShadow)
                .clip(MenuShape)
                .background(stack.menu)
                .border(1.dp, if (stack.isDark) stack.track else stack.rule, MenuShape)
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            Column(
                modifier = modifier
                    // A page of the menu that is longer or shorter glides to its height.
                    .animateContentSize(YomuMotion.glide(MenuOpenStiffness))
                    .width(IntrinsicSize.Max)
                    .widthIn(min = 216.dp, max = 300.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                content = content,
            )
        }
    }
}

private const val MenuOpenStiffness = 600f
private const val MenuCloseStiffness = 1400f
private val MenuCorner = 26.dp
private val MenuShape = RoundedCornerShape(MenuCorner)
private val MenuShadowRoom = 28.dp
private val MenuShadow = Shadow(radius = 24.dp, color = Color.Black.copy(alpha = 0.14f), offset = DpOffset(0.dp, 6.dp))
private val MenuShadowDark = Shadow(radius = 24.dp, color = Color.Black.copy(alpha = 0.4f), offset = DpOffset(0.dp, 6.dp))

/** Under what opened it, along the edge that is nearer the window's; over it, or as low as fits, when there is no room. */
private class MenuPlace(private val density: Density, private val offset: DpOffset, private val onOrigin: (TransformOrigin) -> Unit) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset = with(density) {
        val room = MenuShadowRoom.roundToPx()
        val width = popupContentSize.width - room * 2
        val height = popupContentSize.height - room * 2
        val side = 8.dp.roundToPx()
        val edge = 48.dp.roundToPx()
        val gap = 4.dp.roundToPx() + offset.y.roundToPx()
        val atEnd = anchorBounds.center.x > windowSize.width / 2
        val x = (if (atEnd) anchorBounds.right - width else anchorBounds.left + offset.x.roundToPx())
            .coerceIn(side, (windowSize.width - width - side).coerceAtLeast(side))
        val lowest = (windowSize.height - edge - height).coerceAtLeast(edge)
        val under = anchorBounds.bottom + gap
        val over = anchorBounds.top - gap - height
        val y = if (under <= lowest) {
            under
        } else if (over >= edge) {
            over
        } else {
            lowest
        }
        onOrigin(TransformOrigin(if (atEnd) 1f else 0f, if (under <= lowest) 0f else 1f))
        IntOffset(x - room, y - room)
    }
}

/**
 * One row of a [YomuMenu]: a word, with its current [value], an [icon] or a check at the end.
 * [selected] is non-null in a menu of choices, where [leading] pictures the choice.
 */
@Composable
fun YomuMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    icon: ImageVector? = null,
    leading: ImageVector? = null,
    selected: Boolean? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    // For a choice shown as what it is, such as a font's name in its own face.
    textStyle: TextStyle? = null,
) {
    val stack = YomuTheme.stack
    val shape = RoundedCornerShape(20.dp)
    val ink = when {
        !enabled -> stack.faint
        danger -> stack.danger
        else -> stack.ink
    }
    Row(
        modifier = modifier
            .padding(horizontal = 6.dp)
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .yomuPressable(
                onClick = onClick,
                enabled = enabled,
                role = if (selected != null) Role.RadioButton else Role.Button,
                pressedScale = 1f,
                shape = shape,
                pressOutset = 0.dp,
            )
            .semantics(mergeDescendants = true) { if (selected != null) this.selected = selected }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (leading != null) Icon(leading, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
        Text(
            text = text,
            color = ink,
            style = textStyle ?: StackType.Body.copy(fontWeight = if (selected == true) FontWeight.SemiBold else FontWeight.Medium),
            modifier = Modifier.weight(1f),
        )
        if (value != null) Text(value, color = stack.muted, style = StackType.Body)
        when {
            selected == true -> Icon(StackIcons.Check, contentDescription = null, tint = stack.ink, modifier = Modifier.size(20.dp))
            icon != null -> Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        }
    }
}
