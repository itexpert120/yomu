package com.itexpert120.yomu.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.itexpert120.yomu.R

/**
 * Open Reader's colours: a plain page, quiet cards on it, sheets that float over it, ink text and
 * real covers. Colour comes from covers and reading themes only — there is no app accent. These
 * tokens are mapped onto Material's colour roles ([toColorScheme]) so every component follows;
 * [YomuTheme.stack] exposes them by their Stack names for code written against the spec.
 */
@Immutable
data class StackColors(
    /** The page: every screen's background. */
    val desk: Color,
    /** A card on the page. Inside a floating surface it is that surface ([floating]). */
    val sheet: Color,
    /** Controls: round buttons, fields, pills and tracks. */
    val raised: Color,
    /** Primary text and the primary action. */
    val ink: Color,
    val onInk: Color,
    /** Secondary text. */
    val body: Color,
    /** Captions and inactive items (≥ 6:1). */
    val muted: Color,
    /** The least text (≥ 4.5:1). */
    val faint: Color,
    /** Dividers. */
    val rule: Color,
    /** Control tracks, "off" states and secondary borders. */
    val track: Color,
    val danger: Color,
    /**
     * The app's one colour. It fills the primary action and marks what is on: a switch, a chosen item,
     * how far through a book you are. Never decoration, never a surface.
     */
    val accent: Color,
    val onAccent: Color,
    /** [accent] as a mark or word on the page: lighter in the dark, so it reads. */
    val accentInk: Color,
    val isDark: Boolean,
    /**
     * Surfaces that float over the page: bottom and side sheets, dialogs, the book panel. White on
     * light; a step above the page in the dark. Inside one, [floating] maps it to `sheet`.
     */
    val elevated: Color,
    /**
     * What sits on a raised track: a segmented control's sliding chip, a chosen tile. Above
     * [raised] in every theme (white on light; a step lighter in the dark, never a sheet-coloured
     * chip sunk below its track).
     */
    val lifted: Color,
) {
    /** Pure black: floating surfaces sit close to the black page, so they get a hairline edge. */
    val flat: Boolean get() = isDark && desk == Color(0xFF000000)

    /** A popup menu: white with a shadow on light; in the dark, raised (with a hairline). */
    val menu: Color get() = if (isDark) raised else elevated

    /** These colours as seen inside a floating surface: its body ([elevated]) is the sheet. */
    fun floating(): StackColors = if (elevated == sheet) this else copy(sheet = elevated)

    companion object {
        val Light = StackColors(
            desk = Color(0xFFFCFCFB),
            sheet = Color(0xFFF2F5F3),
            raised = Color(0xFFEAEEEB),
            ink = Color(0xFF191D1B),
            onInk = Color(0xFFFFFFFF),
            body = Color(0xFF353B38),
            muted = Color(0xFF59625D),
            faint = Color(0xFF616A65),
            rule = Color(0xFFE4E9E6),
            track = Color(0xFFCDD4D0),
            danger = Color(0xFFB3261E),
            accent = Color(0xFF1F6A50),
            onAccent = Color(0xFFFFFFFF),
            accentInk = Color(0xFF1F6A50),
            isDark = false,
            elevated = Color(0xFFFFFFFF),
            lifted = Color(0xFFFFFFFF),
        )

        // Dark: elevation is lightness, as shadows don't show. A card or a floating sheet sits a step
        // above the page, controls (raised) above both, and a chosen chip (lifted) above its track.
        val Dark = StackColors(
            desk = Color(0xFF111412),
            sheet = Color(0xFF1B201D),
            raised = Color(0xFF292F2B),
            ink = Color(0xFFECEFED),
            onInk = Color(0xFF141816),
            body = Color(0xFFD0D6D2),
            muted = Color(0xFFA2ABA6),
            faint = Color(0xFF949D98),
            rule = Color(0xFF262C29),
            track = Color(0xFF444C47),
            danger = Color(0xFFFF9F92),
            accent = Color(0xFF2C7A5E),
            onAccent = Color(0xFFFFFFFF),
            accentInk = Color(0xFF62BA97),
            isDark = true,
            elevated = Color(0xFF202623),
            lifted = Color(0xFF49524D),
        )

        // Pure black: the page is #000 so an OLED panel is off there; everything else keeps Dark's steps.
        val Black = Dark.copy(
            desk = Color(0xFF000000),
            sheet = Color(0xFF121513),
            raised = Color(0xFF252A27),
            onInk = Color(0xFF000000),
            rule = Color(0xFF232826),
            elevated = Color(0xFF161A18),
        )

        internal fun forMode(mode: YomuThemeMode): StackColors = when (mode) {
            YomuThemeMode.Light -> Light
            YomuThemeMode.Dark -> Dark
            YomuThemeMode.Oled -> Black
        }
    }
}

/** Stack's tokens on Material's roles. No tonal elevation: every container role is a Stack surface. */
internal fun StackColors.toColorScheme(): ColorScheme {
    val scheme = if (isDark) darkColorScheme() else lightColorScheme()
    return scheme.copy(
        primary = ink,
        onPrimary = onInk,
        primaryContainer = raised,
        onPrimaryContainer = ink,
        inversePrimary = sheet,
        secondary = ink,
        onSecondary = onInk,
        secondaryContainer = raised,
        onSecondaryContainer = ink,
        tertiary = ink,
        onTertiary = onInk,
        tertiaryContainer = raised,
        onTertiaryContainer = ink,
        background = desk,
        onBackground = ink,
        surface = sheet,
        onSurface = ink,
        surfaceVariant = raised,
        onSurfaceVariant = muted,
        surfaceTint = sheet,
        inverseSurface = ink,
        inverseOnSurface = onInk,
        error = danger,
        onError = if (isDark) Color(0xFF3B0A08) else Color.White,
        errorContainer = raised,
        onErrorContainer = danger,
        outline = track,
        outlineVariant = rule,
        scrim = Color.Black,
        surfaceBright = sheet,
        surfaceDim = desk,
        surfaceContainerLowest = sheet,
        surfaceContainerLow = sheet,
        surfaceContainer = raised,
        surfaceContainerHigh = raised,
        surfaceContainerHighest = raised,
    )
}

@OptIn(ExperimentalTextApi::class)
private fun instrument(weight: Int, width: Float = 100f) = Font(
    resId = R.font.instrument_sans,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

/** Instrument Sans, Stack's UI face (variable: weight and width). Reading fonts are separate. */
val InstrumentSans = FontFamily(instrument(400), instrument(500), instrument(600), instrument(700))

/** Instrument Sans at 80% width, for big figures. */
val InstrumentSansCondensed = FontFamily(instrument(600, width = 80f), instrument(700, width = 80f))

/**
 * Literata, a face drawn for books: the names of pages, sections and books. Everything you operate
 * stays in [InstrumentSans]. A cut-down copy (Latin, Greek, Cyrillic); other scripts fall back.
 */
@OptIn(ExperimentalTextApi::class)
val LiterataDisplay = FontFamily(
    listOf(500, 600, 700).map {
        Font(resId = R.font.literata_display, weight = FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

private fun style(size: Float, line: Float, weight: Int, tracking: TextUnit = 0.sp, family: FontFamily = InstrumentSans) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = FontWeight(weight),
    letterSpacing = tracking,
)

/**
 * Stack's type scale, named as in the spec. Material's roles map onto it in [stackTypography]:
 * display → displaySmall, figure → displayLarge, title → headlineMedium, heading → titleMedium,
 * body → bodyLarge, bodySmall → bodyMedium, label → labelLarge, caption → bodySmall/labelSmall.
 */
object StackType {
    /** The heading styles in the face the reader chose; whatever draws a heading follows a change. */
    private var headings by mutableStateOf(Headings(HeadingFace.Default))
    val headingFace: HeadingFace get() = headings.face

    /** Sets every heading in [face]. */
    fun useHeadings(face: HeadingFace) {
        if (headings.face != face) headings = Headings(face)
    }

    private class Headings(val face: HeadingFace) {
        val display = heading(34f, 42f, -0.5f / 34)
        val figure = heading(46f, 54f, -0.8f / 46)
        val title = heading(26f, 32f, -0.3f / 26)
        val section = heading(21f, 27f, -0.2f / 21)
        val pageBar = heading(18f, 24f, -0.1f / 18)

        private fun heading(size: Float, line: Float, tracking: Float) = style(size * face.scale, line, 700, tracking.em, face.family)
    }

    val Display: TextStyle get() = headings.display
    val Figure: TextStyle get() = headings.figure
    val Title: TextStyle get() = headings.title
    val Heading = style(15f, 20f, 600)
    val Body = style(15f, 21f, 400)

    /** The name of a row that opens something (a book, a collection, a chapter). */
    val Row = style(17f, 24f, 500)

    /** A heading over part of a page, and a book's title beside its cover. */
    val Section: TextStyle get() = headings.section

    /** A page's name once it has shrunk into the bar at the top. */
    val PageBar: TextStyle get() = headings.pageBar
    val BodySmall = style(14.5f, 21f, 400)
    val Label = style(13f, 17f, 600)
    val Caption = style(12f, 16f, 400)

    /** Button labels: 16/600 in full-size pills, 15/600 in dialogs and small pills. */
    val Button = style(16f, 20f, 600)
    val ButtonSmall = style(15f, 20f, 600)

    /** Chips and tags. */
    val Chip = style(12.5f, 16f, 600)

    /** The title in a sheet's or child screen's title row. */
    val SheetTitle = style(17f, 22f, 600, (-0.2 / 17).em)

    /** A dialog's title. */
    val DialogTitle = style(20f, 24f, 600, (-0.3 / 20).em)

    /** A settings row's value / a value readout (muted). */
    val Value = style(13f, 17f, 400)

    /** Supporting line under a row title. */
    val Supporting = style(12.5f, 17f, 400)

    /** Text in an ink notice. */
    val Notice = style(14f, 19f, 400)
}

/**
 * The one cover shadow: a hairline that keeps a pale cover off a white page, a tight contact shadow
 * and a soft drop, so a cover stands on the page like a book.
 * Apply before the cover's clip. Nothing animates elevation.
 */
fun Modifier.stackCoverShadow(shape: Shape = RoundedCornerShape(4.dp)): Modifier = this
    .dropShadow(shape, Shadow(radius = 18.dp, spread = (-6).dp, offset = DpOffset(0.dp, 10.dp), color = Color.Black.copy(alpha = 0.34f)))
    .dropShadow(shape, Shadow(radius = 4.dp, spread = (-1).dp, offset = DpOffset(0.dp, 2.dp), color = Color.Black.copy(alpha = 0.20f)))
    .dropShadow(shape, Shadow(radius = 1.dp, spread = 0.5.dp, offset = DpOffset.Zero, color = Color.Black.copy(alpha = 0.12f)))

internal fun stackTypography(): Typography = Typography(
    displayLarge = StackType.Figure,
    displayMedium = style(36f, 40f, 600, (-0.8 / 36).em),
    displaySmall = StackType.Display,
    headlineLarge = style(28f, 32f, 600, (-0.6 / 28).em),
    headlineMedium = StackType.Title,
    headlineSmall = style(22f, 26f, 600, (-0.4 / 22).em),
    titleLarge = style(20f, 24f, 600),
    titleMedium = StackType.Heading,
    titleSmall = style(14f, 18f, 600),
    bodyLarge = StackType.Body,
    bodyMedium = StackType.BodySmall,
    bodySmall = StackType.Caption,
    labelLarge = StackType.Label,
    labelMedium = style(12f, 16f, 600),
    labelSmall = style(12f, 16f, 500),
).let { base ->
    // Stack has one weight for emphasis; the emphasized roles step up to it (or past it).
    base.copy(
        displayLargeEmphasized = base.displayLarge.copy(fontWeight = FontWeight(700)),
        displayMediumEmphasized = base.displayMedium.copy(fontWeight = FontWeight(700)),
        displaySmallEmphasized = base.displaySmall.copy(fontWeight = FontWeight(700)),
        headlineLargeEmphasized = base.headlineLarge.copy(fontWeight = FontWeight(700)),
        headlineMediumEmphasized = base.headlineMedium.copy(fontWeight = FontWeight(700)),
        headlineSmallEmphasized = base.headlineSmall.copy(fontWeight = FontWeight(700)),
        titleLargeEmphasized = base.titleLarge.copy(fontWeight = FontWeight(700)),
        titleMediumEmphasized = base.titleMedium.copy(fontWeight = FontWeight(700)),
        titleSmallEmphasized = base.titleSmall.copy(fontWeight = FontWeight(700)),
        bodyLargeEmphasized = base.bodyLarge.copy(fontWeight = FontWeight(600)),
        bodyMediumEmphasized = base.bodyMedium.copy(fontWeight = FontWeight(600)),
        bodySmallEmphasized = base.bodySmall.copy(fontWeight = FontWeight(600)),
        labelLargeEmphasized = base.labelLarge.copy(fontWeight = FontWeight(700)),
        labelMediumEmphasized = base.labelMedium.copy(fontWeight = FontWeight(700)),
        labelSmallEmphasized = base.labelSmall.copy(fontWeight = FontWeight(600)),
    )
}
