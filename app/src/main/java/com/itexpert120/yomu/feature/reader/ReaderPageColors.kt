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
 * the margins. Each page theme has its own set, so a Sand page gets sand-coloured sheets rather than
 * the app's; a custom theme's are mixed from its two colours.
 */
internal fun ReaderSettings.pageColors(): StackColors = when (theme) {
    ReaderThemeMode.Light -> White
    ReaderThemeMode.Mist -> Mist
    ReaderThemeMode.Sepia -> Sand
    ReaderThemeMode.Dusk -> Dusk
    ReaderThemeMode.Dark -> Night
    ReaderThemeMode.Black -> Black
    ReaderThemeMode.Custom -> customPageColors(Color(backgroundArgb), Color(textArgb), Color(colorPalette.secondaryTextArgb), !isLightBackground)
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

private val White = pageSet(0xFFFFFFFF, 0xFF1F2326, 0xFF5D666E, 0xFFFFFFFF, 0xFFECEFF1, 0xFFD5DADE, 0xFFFFFFFF, dark = false)
private val Mist = pageSet(0xFFE6E9EB, 0xFF2A2F33, 0xFF535C63, 0xFFF5F7F8, 0xFFE1E5E8, 0xFFC5CBD0, 0xFFFFFFFF, dark = false)
private val Sand = pageSet(0xFFF1E7D6, 0xFF3A2F24, 0xFF695943, 0xFFF9F3E8, 0xFFEBE0CD, 0xFFD6C8B0, 0xFFFFFFFF, dark = false)
private val Dusk = pageSet(0xFF363B40, 0xFFDFE2E4, 0xFFC6CCD2, 0xFF40464C, 0xFF4B5259, 0xFF626A72, 0xFF363B40, dark = true)
private val Night = pageSet(0xFF16191C, 0xFFC6CBCF, 0xFFA9B2B9, 0xFF23292E, 0xFF2E353B, 0xFF4A5259, 0xFF16191C, dark = true)
private val Black = pageSet(0xFF000000, 0xFFA9AEB3, 0xFFA0A7AE, 0xFF16181A, 0xFF25292C, 0xFF3D4348, 0xFF000000, dark = true)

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
