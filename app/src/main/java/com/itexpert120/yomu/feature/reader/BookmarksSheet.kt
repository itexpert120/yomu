package com.itexpert120.yomu.feature.reader

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.designsystem.icons.StackIcons
import com.itexpert120.yomu.core.designsystem.yomuUses24HourClock
import com.itexpert120.yomu.core.model.BookPages
import com.itexpert120.yomu.core.reader.ReaderBookmark

/**
 * A bookmark under its chapter heading: the passage it marks when the position carries one (else
 * where in the book it is), when it was made, delete on the trailing button.
 */
@Composable
internal fun BookmarkRow(
    bookmark: ReaderBookmark,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    // The book's length in pages; null for a book with printed page numbers of its own.
    pageCount: Int? = null,
) {
    val passage = remember(bookmark.locatorJson) { LocatorFacts.parse(bookmark.locatorJson)?.text }
    val place = bookmark.progression?.let { at ->
        if (pageCount != null) "Page ${BookPages.number(BookPages.at(at, pageCount))}" else "${(at * 100).toInt()}% of the book"
    }
    val hours24 = yomuUses24HourClock()
    // The position goes in the caption when the passage is the title, else it is the title.
    val caption = remember(passage, place, bookmark.createdAt, hours24) {
        listOfNotNull(place?.takeIf { passage != null }, readerTimestamp(bookmark.createdAt, hours24)).joinToString(" · ")
    }
    val stack = YomuTheme.stack
    ReaderBrowseRow(
        title = AnnotatedString(passage ?: place ?: "Bookmarked page"),
        caption = caption,
        onClick = onClick,
        titleMaxLines = 2,
        titleStyle = if (passage != null) {
            StackType.BodySmall.copy(fontFamily = rememberReadingSerif(), color = stack.body)
        } else {
            StackType.Body
        },
        leading = {
            Icon(StackIcons.BookmarkFilled, contentDescription = null, tint = stack.muted, modifier = Modifier.size(20.dp))
        },
        trailingIcon = StackIcons.Close,
        trailingDescription = "Delete bookmark",
        onTrailingClick = onDelete,
    )
}
