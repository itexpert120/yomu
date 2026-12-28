package com.itexpert120.yomu.feature.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.itexpert120.yomu.core.designsystem.StackColors
import com.itexpert120.yomu.core.model.ReaderSettings
import com.itexpert120.yomu.core.model.ReaderThemeMode

/**
 * The colours of everything the reader puts over the page: its sheets, menu, notices and the words in
 * the margins. Each page theme has its own set, so a Sepia page gets sepia sheets rather than
 * the app's; a custom theme's are mixed from its two colours.
 */
internal fun ReaderSettings.pageColors(): StackColors = when (theme) {
    ReaderThemeMode.Light -> White

    ReaderThemeMode.Mist -> Paper

    ReaderThemeMode.Sepia -> Sepia

    ReaderThemeMode.Dusk -> Grey

    ReaderThemeMode.Dark -> Night

    ReaderThemeMode.Black -> Black

    ReaderThemeMode.Custom -> Color(colorPalette.controlsInkArgb).let { ink ->
        val page = Color(backgroundArgb)
        customPageColors(page, ink, lerp(page, ink, 0.72f), !isLightBackground)
    }
}

/**
 * How strongly the margin's words are drawn while reading: faded into the page to [RestContrast],
 * the same quietness on every theme. A tap brings them to their full colour.
 */
internal fun StackColors.marginRestAlpha(): Float {
    var alpha = 1f
    while (alpha > 0.05f && contrast(muted.copy(alpha = alpha - 0.01f).compositeOver(desk), desk) >= RestContrast) alpha -= 0.01f
    return alpha
}

private fun contrast(a: Color, b: Color): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

private const val RestContrast = 3f

private val White = pageSet(0xFFFFFFFF, 0xFF1D1D1D, 0xFF5F5F5F, 0xFFFFFFFF, 0xFFEEEEEE, 0xFFD6D6D6, 0xFFFFFFFF, dark = false)
private val Paper = pageSet(0xFFF0F0EE, 0xFF292929, 0xFF595959, 0xFFFAFAF9, 0xFFE4E4E1, 0xFFCDCDC9, 0xFFFFFFFF, dark = false)
private val Sepia = pageSet(0xFFF4EBD9, 0xFF3C2F20, 0xFF6B5A42, 0xFFFBF4E6, 0xFFECDFC5, 0xFFD5C5A5, 0xFFFFFFFF, dark = false)
private val Grey = pageSet(0xFF3B3C3E, 0xFFE4E4E4, 0xFFC6C7C9, 0xFF454648, 0xFF525356, 0xFF6A6C6F, 0xFF3B3C3E, dark = true)
private val Night = pageSet(0xFF1C1815, 0xFFD3C5B3, 0xFFAB9D8C, 0xFF29231F, 0xFF362F29, 0xFF544A41, 0xFF1C1815, dark = true)
private val Black = pageSet(0xFF000000, 0xFFB0B0B0, 0xFF9A9A9A, 0xFF171717, 0xFF262626, 0xFF424242, 0xFF000000, dark = true)

internal fun customPageColors(page: Color, ink: Color, muted: Color, dark: Boolean): StackColors {
    val sheet = if (dark) lerp(page, ink, 0.07f) else lerp(page, Color.White, 0.45f)
    return pageSet(
        page = page,
        ink = ink,
        muted = lerp(muted, ink, 0.35f),
        sheet = sheet,
        raised = lerp(sheet, ink, if (dark) 0.08f else 0.07f),
        track = lerp(sheet, ink, if (dark) 0.24f else 0.18f),
        on = if (dark) page else Color.White,
        dark = dark,
    )
}

private fun pageSet(page: Long, ink: Long, muted: Long, sheet: Long, raised: Long, track: Long, on: Long, dark: Boolean) = pageSet(Color(page), Color(ink), Color(muted), Color(sheet), Color(raised), Color(track), Color(on), dark)

private fun pageSet(page: Color, ink: Color, muted: Color, sheet: Color, raised: Color, track: Color, on: Color, dark: Boolean) = StackColors(
    desk = page,
    sheet = sheet,
    raised = raised,
    ink = ink,
    onInk = on,
    body = ink,
    muted = muted,
    faint = muted,
    rule = lerp(sheet, ink, 0.12f),
    track = track,
    danger = if (dark) Color(0xFFFF9F92) else Color(0xFFB83A2A),
    isDark = dark,
    elevated = sheet,
    lifted = if (dark) track else Color.White,
)
