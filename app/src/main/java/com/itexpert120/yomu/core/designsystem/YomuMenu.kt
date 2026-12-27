package com.itexpert120.yomu.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.icons.StackIcons

/** The app's one popup menu: a rounded card by what opened it, at most five [YomuMenuItem] rows. */
@Composable
fun YomuMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
    content: @Composable ColumnScope.() -> Unit,
) {
    val stack = YomuTheme.stack
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = offset,
        shape = RoundedCornerShape(26.dp),
        containerColor = stack.menu,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, if (stack.isDark) stack.track else stack.rule),
        modifier = modifier.widthIn(min = 216.dp),
        content = content,
    )
}

/**
 * One row of a [YomuMenu]: a word, with its current [value], an [icon] or a check at the end.
 * [selected] is non-null in a menu of choices.
 */
@Composable
fun YomuMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    icon: ImageVector? = null,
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
