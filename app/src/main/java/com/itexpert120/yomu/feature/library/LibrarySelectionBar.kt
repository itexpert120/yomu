@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.itexpert120.yomu.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonEmphasis
import com.itexpert120.yomu.core.designsystem.YomuIconButton
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable

/** [value] while [active], then the last it had: what is fading out keeps saying what it said. */
@Composable
internal fun <T> rememberWhile(active: Boolean, value: T): T {
    val last = remember { mutableListOf(value) }
    if (active) last[0] = value
    return last[0]
}

/** Height the selection bar takes above the gesture area, so the grid can scroll clear of it. */
internal val SelectionBarHeight = 64.dp

/** While books are being picked: how many, close, and all or none. It takes the title row's place. */
@Composable
internal fun LibrarySelectionHeader(
    selectedCount: Int,
    allSelected: Boolean,
    onExitSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    gutter: Dp,
    modifier: Modifier = Modifier,
    // How much of its end a floating pane covers.
    room: Dp = 0.dp,
) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(stack.desk)
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .height(72.dp)
            .padding(start = gutter - 12.dp, end = room + gutter - 12.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        YomuIconButton(StackIcons.Close, contentDescription = "Stop selecting", onClick = onExitSelection, tint = stack.ink)
        Text(
            text = if (selectedCount == 0) "Select books" else "$selectedCount selected",
            style = StackType.SheetTitle,
            color = stack.ink,
            maxLines = 1,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        YomuButton(
            text = if (allSelected) "Select none" else "Select all",
            onClick = if (allSelected) onDeselectAll else onSelectAll,
            emphasis = YomuButtonEmphasis.Ghost,
        )
    }
}

/** What to do with the picked books. It stands where the navigation bar was, and looks like it. */
@Composable
internal fun LibrarySelectionBar(
    enabled: Boolean,
    onOrganize: () -> Unit,
    onMarkFinished: () -> Unit,
    onMarkUnread: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stack = YomuTheme.stack
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(stack.desk)
            .drawBehind { drawLine(stack.rule, Offset.Zero, Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .height(SelectionBarHeight)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarAction(StackIcons.LibraryAdd, "Collection", enabled, onOrganize)
        BarAction(StackIcons.DoneAll, "Finished", enabled, onMarkFinished)
        BarAction(StackIcons.RemoveDone, "Not read", enabled, onMarkUnread)
        BarAction(StackIcons.Delete, "Remove", enabled, onRemove)
    }
}

@Composable
private fun RowScope.BarAction(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val stack = YomuTheme.stack
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .weight(1f, fill = false)
            .widthIn(max = 160.dp)
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(vertical = 4.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .yomuPressable(onClick = onClick, enabled = enabled, role = Role.Button, shape = shape, pressOutset = 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = stack.ink)
        Text(text = label, style = StackType.Value, color = stack.ink, maxLines = 1)
    }
}
