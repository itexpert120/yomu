package com.itexpert120.yomu.feature.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuPressable

/**
 * "Back to page 101" after a jump, in the bottom margin. The whole capsule goes back; reading on for
 * a few pages, or pushing it down, puts it away.
 */
@Composable
internal fun ReaderJumpBackNotice(label: String?, onClick: () -> Unit, onDismiss: () -> Unit) {
    ReaderFloatingNotice(value = label, onSwipeAway = onDismiss) { shown ->
        val stack = YomuTheme.stack
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .readerFloatingCard(CircleShape)
                .yomuPressable(onClick = onClick, shape = CircleShape)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .padding(start = 16.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(StackIcons.ArrowBack, contentDescription = null, tint = stack.ink, modifier = Modifier.size(20.dp))
            Text(shown, color = stack.ink, style = StackType.Body.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
