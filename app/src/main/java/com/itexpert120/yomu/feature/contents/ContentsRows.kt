package com.itexpert120.yomu.feature.contents

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuAnimationsEnabled
import com.itexpert120.yomu.core.model.BookPages

/*
 * The pieces of a contents row, shared by Book Details and the reader's Contents so a book's contents
 * look the same in both: a printed contents page, with the chapter's number, its name and the page it
 * starts on. Chapters under a volume are not indented; the volume's own heading sets them apart.
 */

private val Figures = StackType.Body.copy(fontFeatureSettings = "tnum")

/** The chapter's number, in a column the names line up after. */
@Composable
fun ContentsNumber(number: String, current: Boolean = false) {
    Text(
        text = number,
        style = if (current) Figures.copy(fontWeight = FontWeight.Bold) else Figures,
        color = if (current) YomuTheme.stack.ink else YomuTheme.stack.muted,
        maxLines = 1,
        modifier = Modifier.widthIn(min = 32.dp),
    )
}

/** The row's end: a check once the chapter is read, else the page it starts on. */
@Composable
fun ContentsEnd(read: Boolean, current: Boolean, page: Int?) {
    val stack = YomuTheme.stack
    when {
        read && !current -> Icon(StackIcons.Check, contentDescription = null, tint = stack.muted, modifier = Modifier.size(18.dp))

        page != null -> Text(
            text = BookPages.number(page),
            style = if (current) Figures.copy(fontWeight = FontWeight.Bold) else Figures,
            color = if (current) stack.ink else stack.muted,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/** A volume's heading: its name as the title it is, then its number and how much of it is read. */
@Composable
fun RowScope.ContentsVolumeTitle(title: String, chapters: Int, read: Int, here: Boolean) {
    val stack = YomuTheme.stack
    val parts = volumeTitle(title)
    Column(Modifier.weight(1f).padding(top = 14.dp, bottom = 14.dp, end = 12.dp)) {
        Text(parts.name, style = StackType.Section, color = stack.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val line = listOfNotNull(parts.label, volumeTally(chapters, read), if (here) "you’re here" else null).joinToString()
        if (line.isNotEmpty()) {
            Text(line, style = StackType.Value, color = stack.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** "218 chapters", "14 of 218 read", "all 218 read"; null for a volume with no chapters listed. */
internal fun volumeTally(chapters: Int, read: Int): String? = when {
    chapters == 0 -> null
    read >= chapters -> if (chapters == 1) "read" else "all $chapters read"
    read > 0 -> "$read of $chapters read"
    chapters == 1 -> "1 chapter"
    else -> "$chapters chapters"
}

/** Points down on a closed volume and up on an open one; turned while drawing. */
@Composable
fun ContentsChevron(expanded: Boolean) {
    val turn = animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (yomuAnimationsEnabled()) MaterialTheme.motionScheme.defaultSpatialSpec() else snap(),
        label = "volumeChevron",
    )
    Icon(
        imageVector = StackIcons.KeyboardArrowDown,
        contentDescription = null,
        tint = YomuTheme.stack.muted,
        modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = turn.value },
    )
}
