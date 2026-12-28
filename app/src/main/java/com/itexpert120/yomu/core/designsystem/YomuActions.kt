package com.itexpert120.yomu.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.icons.StackIcons

/**
 * A labelled icon action (reader chrome, compact toolbars): the icon over a 12/600 label, in
 * [contentColor] (ink by default). [containerColor] sets it on a pill of that colour.
 */
@Composable
fun YomuLabeledIconAction(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    contentColor: Color = YomuTheme.stack.ink,
    containerColor: Color? = null,
) {
    val shape = if (containerColor != null) RoundedCornerShape(16.dp) else CircleShape
    Column(
        modifier = modifier
            .widthIn(min = 64.dp)
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .yomuPressable(onClick = onClick, enabled = enabled, role = Role.Button, shape = shape)
            .semantics(mergeDescendants = true) {
                this.contentDescription = label
                this.selected = selected
            }
            .then(if (containerColor != null) Modifier.background(containerColor) else Modifier)
            .padding(horizontal = 8.dp, vertical = if (containerColor != null) 10.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(24.dp))
        Text(text = label, color = contentColor, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/** Material navigation container with Yomu surface roles and selection semantics. */
@Composable
fun YomuNavigationBar(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val stackRule = YomuTheme.stack.rule
    // The page's own colour under a hairline; no tonal container.
    ShortNavigationBar(
        windowInsets = yomuStableSystemBarInsets().only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        modifier = modifier.drawBehind {
            drawLine(stackRule, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
        },
        containerColor = MaterialTheme.colorScheme.background,
        content = content,
    )
}

@Composable
fun YomuNavigationBarItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    selectedIcon: ImageVector = icon,
) {
    val stack = YomuTheme.stack
    CompositionLocalProvider(LocalRippleConfiguration provides QuietPress) {
        ShortNavigationBarItem(
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            icon = { Icon(if (selected) selectedIcon else icon, contentDescription = null) },
            label = { YomuNavigationLabel(label) },
            // Active is ink with the filled icon; there is no indicator.
            colors = ShortNavigationBarItemDefaults.colors(
                selectedIconColor = stack.ink,
                selectedTextColorTopIconPosition = stack.ink,
                selectedTextColorStartIconPosition = stack.ink,
                selectedIndicatorColor = Color.Transparent,
                unselectedIconColor = stack.muted,
                unselectedTextColor = stack.muted,
            ),
        )
    }
}

// The icon filling in answers a tap; only keyboard focus and a mouse's hover show Material's tint.
private val QuietPress = RippleConfiguration(rippleAlpha = RippleAlpha(draggedAlpha = 0f, focusedAlpha = 0.1f, hoveredAlpha = 0.08f, pressedAlpha = 0f))

@Composable
private fun YomuNavigationLabel(label: String) {
    Text(text = label, style = StackType.Value.copy(fontWeight = FontWeight.Medium))
}

/** Small selected-state indicator for custom option rows that are not Material list items. */
@Composable
fun YomuSelectionMark(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    if (selected) {
        Icon(
            imageVector = StackIcons.Check,
            contentDescription = null,
            modifier = modifier,
        )
    }
}

/** One labelled action in a [YomuFloatingToolbar]. */
data class YomuToolbarAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val selected: Boolean = false,
)

/**
 * Stack's floating toolbar for selection and contextual actions: an ink pill floating above the
 * gesture area, each action an on-ink icon + 13/600 label (48dp tall). It replaces the nav bar while
 * a temporary mode (selection) is active. [vibrant] is kept for source compatibility; surfaces
 * themed by something other than the app (the reader page) pass their own colours.
 */
@Composable
fun YomuFloatingToolbar(
    actions: List<YomuToolbarAction>,
    modifier: Modifier = Modifier,
    vibrant: Boolean = false,
    containerColor: Color? = null,
    contentColor: Color? = null,
) {
    val stack = YomuTheme.stack
    val container = containerColor ?: stack.ink
    val content = contentColor ?: stack.onInk
    val labels = actions.map { it.label }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // Beside its icon while there is room; on a narrow phone each label goes under it.
        val room = maxWidth - ToolbarPadding * 2 - ToolbarGap * (actions.size - 1)
        val beside = rememberLabelFit(labels, StackType.Label, room - (ToolbarIcon + 8.dp + 28.dp) * actions.size, gap = 0.dp, minGap = 0.dp, minScale = 1f).fits
        val under = rememberLabelFit(labels, StackType.Label, room - 24.dp * actions.size, gap = 0.dp, minGap = 0.dp)
        val labelStyle = if (beside) StackType.Label else StackType.Label.fitted(under, LocalDensity.current)
        val shape = if (beside) CircleShape else RoundedCornerShape(24.dp)
        val actionShape = if (beside) CircleShape else RoundedCornerShape(18.dp)
        Row(
            modifier = Modifier
                .dropShadow(shape, ToolbarShadow)
                .clip(shape)
                .background(container)
                .padding(ToolbarPadding),
            horizontalArrangement = Arrangement.spacedBy(ToolbarGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEach { action ->
                val button = Modifier
                    .heightIn(min = 48.dp)
                    .alpha(if (action.enabled) 1f else 0.4f)
                    .clip(actionShape)
                    .yomuPressable(onClick = action.onClick, enabled = action.enabled, role = Role.Button, shape = actionShape)
                    .semantics { this.selected = action.selected }
                    .then(if (action.selected) Modifier.background(content.copy(alpha = 0.14f)) else Modifier)
                val parts = @Composable {
                    Icon(action.icon, contentDescription = null, tint = content, modifier = Modifier.size(ToolbarIcon))
                    Text(action.label, style = labelStyle, color = content, maxLines = 1, softWrap = false)
                }
                if (beside) {
                    Row(button.padding(horizontal = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { parts() }
                } else {
                    Column(button.padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { parts() }
                }
            }
        }
    }
}

private val ToolbarPadding = 6.dp
private val ToolbarGap = 2.dp
private val ToolbarIcon = 20.dp

private val ToolbarShadow = Shadow(radius = 24.dp, spread = (-10).dp, offset = DpOffset(0.dp, 8.dp), color = Color(0xFF16191C).copy(alpha = 0.45f))
