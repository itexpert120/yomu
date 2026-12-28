package com.itexpert120.yomu.feature.reader

import androidx.compose.runtime.Composable
import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.core.model.ScriptFont

enum class FontDownload { None, Running, Failed }

/** The open book's language, when the reading fonts can't draw it, and how its [font] stands. */
data class BookScript(
    val font: ScriptFont,
    val language: String?,
    /** The downloaded font; null for one that comes with the app, or isn't here yet. */
    val installed: CustomFontRef? = null,
    val download: FontDownload = FontDownload.None,
) {
    val ready: Boolean get() = font.asset != null || installed != null

    /** What the page is set in now. */
    val fontName: String get() = if (ready) font.displayName else SYSTEM_SERIF

    companion object {
        const val SYSTEM_SERIF = "System serif"

        fun of(language: String?, installed: List<CustomFontRef>, download: FontDownload): BookScript? = ScriptFont.of(language)?.let { font ->
            BookScript(font, ScriptFont.languageName(language), installed.lastOrNull { it.family == font.displayName }, download)
        }
    }
}

/** Offers the font made for the book's language, once: a book reads without it, in the device's own. */
@Composable
internal fun ScriptFontNotice(offer: BookScript?, onGet: () -> Unit, onDismiss: () -> Unit) {
    val asked = offer?.download != FontDownload.Running
    ReaderFloatingNotice(value = offer, onSwipeAway = onDismiss.takeIf { asked }) { shown ->
        when (shown.download) {
            FontDownload.None -> ReaderNotice(
                text = "Font for ${shown.language ?: "this book"}",
                action = "Get, ${shown.font.downloadSize}",
                onAction = onGet,
                onDismiss = onDismiss,
            )

            FontDownload.Running -> ReaderNotice(text = "Downloading ${shown.font.displayName}…")

            FontDownload.Failed -> ReaderNotice(text = "Font not downloaded", action = "Try again", onAction = onGet, onDismiss = onDismiss)
        }
    }
}
