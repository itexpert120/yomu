package com.itexpert120.yomu.feature.reader

import androidx.compose.runtime.Composable
import com.itexpert120.yomu.core.model.BookPages
import kotlin.math.roundToInt

/** "Pixel Tablet is on page 128": you read further on another device. */
@Composable
internal fun SyncOfferNotice(offer: SyncOfferUi?, pageCount: Int?, onJump: () -> Unit, onDismiss: () -> Unit) {
    ReaderFloatingNotice(value = offer, onSwipeAway = onDismiss) { shown ->
        val place = if (pageCount != null) "on page ${BookPages.number(BookPages.at(shown.progress, pageCount))}" else "at ${(shown.progress * 100).roundToInt()}%"
        ReaderNotice(
            text = "${shown.device ?: "Your other device"} is $place",
            action = "Go there",
            onAction = onJump,
            onDismiss = onDismiss,
        )
    }
}
