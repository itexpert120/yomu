package com.itexpert120.yomu.feature.reader

import androidx.compose.runtime.Composable

/** "Pixel Tablet is at 63%": you read further on another device. */
@Composable
internal fun SyncOfferNotice(offer: SyncOfferUi?, onJump: () -> Unit, onDismiss: () -> Unit) {
    ReaderFloatingNotice(value = offer, onSwipeAway = onDismiss) { shown ->
        ReaderNotice(
            text = "${shown.device ?: "Your other device"} is at ${shown.percent}%",
            action = "Go there",
            onAction = onJump,
            onDismiss = onDismiss,
        )
    }
}
