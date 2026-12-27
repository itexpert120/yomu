package com.itexpert120.yomu.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.itexpert120.yomu.core.designsystem.StackType
import com.itexpert120.yomu.core.designsystem.YomuButton
import com.itexpert120.yomu.core.designsystem.YomuButtonEmphasis
import com.itexpert120.yomu.core.designsystem.YomuSkeletonCover
import com.itexpert120.yomu.core.designsystem.YomuTheme
import com.itexpert120.yomu.core.model.ShelfStatus
import com.itexpert120.yomu.data.collections.LibraryTab

/** A page with nothing on it yet: a few words, and at most one or two things to do about it. */
@Composable
internal fun LibraryMessage(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actions: (@Composable () -> Unit)? = null,
) {
    val stack = YomuTheme.stack
    Column(
        modifier = modifier.padding(horizontal = 40.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = title, style = StackType.Section, color = stack.ink, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(
            text = body,
            style = StackType.Body,
            color = stack.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp).padding(top = 4.dp),
        )
        if (actions != null) {
            Column(
                modifier = Modifier.padding(top = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { actions() }
        }
    }
}

/** The first run: there are no books, and one thing to do. */
@Composable
internal fun EmptyLibrary(onImport: () -> Unit, onHaveSyncWords: (() -> Unit)?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        LibraryMessage(
            title = "No books yet",
            body = "Open Reader reads EPUB files from this device.",
            actions = {
                YomuButton(text = "Import books", onClick = onImport)
                if (onHaveSyncWords != null) {
                    YomuButton(text = "I have sync words", onClick = onHaveSyncWords, emphasis = YomuButtonEmphasis.Ghost)
                }
            },
        )
    }
}

/** A collection with nothing in it: how books get there. */
@Composable
internal fun EmptyShelf(tab: LibraryTab?, modifier: Modifier = Modifier) {
    val (title, body) = when (tab?.status) {
        ShelfStatus.Reading -> "Nothing in progress" to "Books you have started show up here."
        ShelfStatus.ToRead -> "Nothing waiting" to "Books you haven’t opened yet show up here."
        ShelfStatus.Finished -> "Nothing finished yet" to "Books you finish show up here."
        ShelfStatus.OnHold -> "Nothing on hold" to "Set a book to On hold to keep it here."
        ShelfStatus.Dropped -> "Nothing dropped" to "Books you set to Dropped are kept here."
        null -> "Nothing here yet" to "Hold a book in your library and choose Add to collection."
    }
    LibraryMessage(title = title, body = body, modifier = modifier.fillMaxWidth())
}

/** The covers' places while the library loads. */
@Composable
internal fun LibrarySkeleton(contentPadding: PaddingValues) {
    Column(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = "Loading your library" }
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(56.dp),
    ) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                repeat(2) { YomuSkeletonCover(Modifier.weight(1f)) }
            }
        }
    }
}
