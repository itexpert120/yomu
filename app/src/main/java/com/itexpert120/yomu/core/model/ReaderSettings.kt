package com.itexpert120.yomu.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Reflowable content flow. */
@Serializable
enum class ReaderLayout { Scroll, Paged }

/**
 * Reader colour theme, each for a kind of light. The names are what stored and synced settings
 * carry, so they stay as they were first written ([Light], [Sepia], [Dark]); [displayName] is what
 * the reader sees.
 */
@Serializable
enum class ReaderThemeMode(val displayName: String) {
    Light("White"),
    Mist("Mist"),
    Sepia("Sand"),
    Dusk("Dusk"),
    Dark("Night"),
    Black("Black"),
    Custom("Custom"),
}

/** How a page turns: like paper, sliding across, or at once. */
@Serializable
enum class ReaderPageTurn(val label: String) { Curl("Curl"), Slide("Slide"), None("None") }

/** Text alignment. [Default] leaves it to the engine; the rest force a concrete alignment. */
@Serializable
enum class ReaderTextAlign(val label: String) { Default("Auto"), Left("Left"), Justify("Justify") }

/**
 * Bundled reading fonts; [Literata] is the default. [cssFamily] is the family the page renders and
 * the enum name is the start of its asset files. [sizeAdjust] evens out how large each looks, so
 * the same text size is the same size in every font. [purpose] says when to choose it; the fonts
 * without one came with earlier versions and are offered only to readers who already use them.
 *
 * Removing a value is safe: stored or synced settings that name a font no longer bundled decode to
 * the default (the settings and sync Json coerce unknown enums).
 */
@Serializable
enum class ReaderFont(val displayName: String, val cssFamily: String, val sizeAdjust: Float = 1f, val purpose: String? = null) {
    Literata("Literata", "Literata", purpose = "For long reading"),
    Garamond("Garamond", "EB Garamond", sizeAdjust = 1.2f, purpose = "Classic and light"),
    Bitter("Bitter", "Bitter", sizeAdjust = 0.97f, purpose = "Sturdy"),
    Atkinson("Atkinson", "Atkinson Hyperlegible Next", sizeAdjust = 1.02f, purpose = "Clearest letters"),
    Figtree("Figtree", "Figtree", sizeAdjust = 1.01f, purpose = "Modern"),
    Lora("Lora", "Lora"),
    Karla("Karla", "Karla"),
    Rubik("Rubik", "Rubik"),
    Cardo("Cardo", "Cardo"),
    Nunito("Nunito", "Nunito"),
    ;

    companion object {
        /** The fonts to choose from: the built-in five, and [current] when it is an earlier one. */
        fun choices(current: ReaderFont): List<ReaderFont> = entries.filter { it.purpose != null || it == current }
    }
}

/**
 * A user-installed custom reading font (e.g. downloaded from Google Fonts). [family] is the CSS font
 * family the engine renders; [regularPath]/[italicPath] are absolute paths to the app-private font
 * files (TrueType; woff2 from older installs) the engine loads as @font-face. When
 * [ReaderSettings.customFont] is set it takes precedence over the bundled [ReaderSettings.font].
 */
@Serializable
data class CustomFontRef(
    val family: String,
    val regularPath: String,
    val italicPath: String? = null,
)

/** Semantic colours shared by EPUB content and reader chrome. */
data class ReaderColorPalette(
    val backgroundArgb: Long,
    val textArgb: Long,
    val secondaryTextArgb: Long,
    val selectionArgb: Long,
    val linkArgb: Long,
    val borderArgb: Long,
)

/**
 * Resolved reading preferences applied to the reader. A single global instance is the default;
 * each book may carry an override that, when present, fully supersedes the global one. Brightness
 * is a window attribute (not an engine preference); the rest map onto the EPUB engine.
 */
@Serializable
data class ReaderSettings(
    val layout: ReaderLayout = ReaderLayout.Paged,
    val theme: ReaderThemeMode = ReaderThemeMode.Dark,
    val customBackground: Long? = null,
    val customText: Long? = null,
    val font: ReaderFont = ReaderFont.Literata,
    // A user-installed custom font; when non-null it supersedes [font]. Selecting a bundled font
    // clears it. Round-trips in the settings JSON blob like everything else here.
    val customFont: CustomFontRef? = null,
    val fontScale: Float = 1.0f,
    // Advanced typography. null means "leave to the engine" (Auto); a value forces the setting.
    val lineHeight: Float? = null,
    val pageMargins: Float? = null,
    val paragraphSpacing: Float? = null,
    val textAlign: ReaderTextAlign = ReaderTextAlign.Default,
    val useSystemBrightness: Boolean = true,
    val brightness: Float = 0.5f,
    // Extra dimming below the device minimum: a black overlay (0 = off .. 1 = darkest allowed).
    val dimLevel: Float = 0f,
    // Tapping the left/right edge turns the page in paged mode (centre/scroll toggles controls).
    val tapNavigation: Boolean = true,
    // Volume down / up turn the page, unless audio is playing. Off, they only change the volume.
    val volumeKeysTurnPages: Boolean = false,
    // Chrome appearance. The top bar is always present (sleek + compact); the footer is optional.
    val showFooter: Boolean = true,
    // Footer contents (battery on the left, reading progress on the right, clock between).
    val footerShowBattery: Boolean = true,
    val footerShowClock: Boolean = true,
    val footerShowProgress: Boolean = true,
    // Remaining chapter amount in the footer: visual pages in paged mode, percentage in scroll mode.
    val footerShowPagesLeft: Boolean = false,
    // The printed page number ("p. 112"), for books with a page list (others have none to show).
    val footerShowPageNumber: Boolean = true,
    // Estimated reading time left in the chapter, and in the book, from the reader's own speed.
    val footerShowTimeLeft: Boolean = false,
    val footerShowBookTimeLeft: Boolean = false,
    // Keep the display awake while reading (on by default).
    val keepScreenOn: Boolean = true,
    // Show the native vertical scrollbar in scroll mode (on by default; scroll-mode only).
    val showScrollbar: Boolean = true,
    // Immersive reading: hide the top bar + footer (with the controls) on a centre tap. Off keeps the
    // top bar visible at all times.
    val immersiveChrome: Boolean = true,
    // Paged mode on a wide landscape window (tablet, open foldable) shows two pages side by side.
    val twoPageSpread: Boolean = true,
    // Paged turns as a paper page curling under the finger (true) or a slide (false). Null is the
    // default: the curl. It needs Android 13 ([PAGE_CURL_MIN_SDK]); below that pages slide.
    val pageCurl: Boolean? = null,
    // How a page turns, once chosen by name; null goes by [pageCurl], the switch it replaced.
    val pageTurn: ReaderPageTurn? = null,
    // Layout "Auto": scroll on a phone held upright, paged everywhere else (a phone on its side, a
    // tablet, an open foldable). Picking Scroll or Paged turns it off and [layout] is used as is.
    val layoutFollowsScreen: Boolean = false,
    // On a dark theme, line art published black on white (ornaments, scene breaks) is drawn light.
    val adaptPictures: Boolean = true,
    // Paged books without the chapter's name and page number in the margins: the text takes their
    // room, and a tap brings them back over the page (as a scrolling page always has it).
    val immersivePages: Boolean = false,
) {
    /** How paged turns move: a curl unless something else was chosen. */
    val turn: ReaderPageTurn get() = pageTurn ?: if (pageCurl == false) ReaderPageTurn.Slide else ReaderPageTurn.Curl

    /** These settings with [layout] resolved for the screen when it follows the screen. */
    fun forScreen(phonePortrait: Boolean): ReaderSettings = if (layoutFollowsScreen) {
        copy(layout = if (phonePortrait) ReaderLayout.Scroll else ReaderLayout.Paged)
    } else {
        this
    }

    /** Complete palette for the active theme. Custom themes derive supporting colours from the
     *  user's background/text pair so links, selections and chrome remain coherent. */
    val colorPalette: ReaderColorPalette
        get() {
            when (theme) {
                ReaderThemeMode.Light -> return LIGHT_PALETTE
                ReaderThemeMode.Mist -> return MIST_PALETTE
                ReaderThemeMode.Dusk -> return DUSK_PALETTE
                ReaderThemeMode.Sepia -> return SEPIA_PALETTE
                ReaderThemeMode.Dark -> return DARK_PALETTE
                ReaderThemeMode.Black -> return BLACK_PALETTE
                ReaderThemeMode.Custom -> Unit
            }

            val background = customBackground ?: DARK_PALETTE.backgroundArgb
            val requested = customText ?: DARK_PALETTE.textArgb
            val darkInk = 0xFF171717
            val lightInk = 0xFFF1F3F5
            val text = if (contrastRatio(requested, background) >= 4.5) {
                requested
            } else if (contrastRatio(darkInk, background) >= contrastRatio(lightInk, background)) {
                darkInk
            } else {
                lightInk
            }
            val lightBackground = relativeLuminance(background) >= 0.45
            return ReaderColorPalette(
                backgroundArgb = background,
                textArgb = text,
                secondaryTextArgb = blendArgb(text, background, 0.72f),
                selectionArgb = blendArgb(text, background, 0.16f),
                linkArgb = if (lightBackground) LIGHT_PALETTE.linkArgb else DARK_PALETTE.linkArgb,
                borderArgb = blendArgb(text, background, 0.14f),
            )
        }

    /** The size the page is set at: [fontScale] evened out for the font ([ReaderFont.sizeAdjust]). */
    val renderedFontScale: Float get() = fontScale * if (customFont == null) font.sizeAdjust else 1f

    /** Page background shared by the EPUB engine, chrome and system bars. */
    val backgroundArgb: Long get() = colorPalette.backgroundArgb

    /** Main reading text colour. */
    val textArgb: Long get() = colorPalette.textArgb

    val isLightBackground: Boolean
        get() = relativeLuminance(backgroundArgb) >= 0.45

    companion object {
        /** The page curl is an AGSL shader: Android 13 and up. */
        const val PAGE_CURL_MIN_SDK = 33

        // White for daylight, Mist for bright rooms, Sand for lamplight, Dusk for the evening, Night
        // for a dark room, Black for an OLED screen with the lights off.
        val LIGHT_PALETTE = ReaderColorPalette(
            backgroundArgb = 0xFFFFFFFF,
            textArgb = 0xFF1F2326,
            secondaryTextArgb = 0xFF5D666E,
            selectionArgb = 0xFFCFDBE6,
            linkArgb = 0xFF2F6AA3,
            borderArgb = 0xFFE7EBED,
        )
        val MIST_PALETTE = ReaderColorPalette(
            backgroundArgb = 0xFFE6E9EB,
            textArgb = 0xFF2A2F33,
            secondaryTextArgb = 0xFF535C63,
            selectionArgb = 0xFFC3D0DC,
            linkArgb = 0xFF2B5F92,
            borderArgb = 0xFFD3D8DB,
        )
        val SEPIA_PALETTE = ReaderColorPalette(
            backgroundArgb = 0xFFF1E7D6,
            textArgb = 0xFF3A2F24,
            secondaryTextArgb = 0xFF695943,
            selectionArgb = 0xFFDCCBA9,
            linkArgb = 0xFF3B6184,
            borderArgb = 0xFFE0D3BC,
        )
        val DUSK_PALETTE = ReaderColorPalette(
            backgroundArgb = 0xFF363B40,
            textArgb = 0xFFDFE2E4,
            secondaryTextArgb = 0xFFC6CCD2,
            selectionArgb = 0xFF485B6D,
            linkArgb = 0xFFA9CDF7,
            borderArgb = 0xFF4A5056,
        )
        val DARK_PALETTE = ReaderColorPalette(
            backgroundArgb = 0xFF16191C,
            textArgb = 0xFFC6CBCF,
            secondaryTextArgb = 0xFFA9B2B9,
            selectionArgb = 0xFF3D4C5A,
            linkArgb = 0xFF82B7F5,
            borderArgb = 0xFF2C3135,
        )
        val BLACK_PALETTE = ReaderColorPalette(
            backgroundArgb = 0xFF000000,
            textArgb = 0xFFA9AEB3,
            secondaryTextArgb = 0xFFA0A7AE,
            selectionArgb = 0xFF33414E,
            linkArgb = 0xFF76ADEF,
            borderArgb = 0xFF202327,
        )

        const val MIN_FONT_SCALE = 0.6f
        const val MAX_FONT_SCALE = 2.5f
        const val FONT_SCALE_STEP = 0.05f
        const val DEFAULT_FONT_SCALE = 1.0f

        // Advanced typography ranges (min, max, the "Auto" fallback shown on the slider, step).
        const val MIN_LINE_HEIGHT = 1.0f
        const val MAX_LINE_HEIGHT = 2.4f
        const val DEFAULT_LINE_HEIGHT = 1.5f
        const val LINE_HEIGHT_STEP = 0.05f

        const val MIN_PAGE_MARGINS = 0.5f
        const val MAX_PAGE_MARGINS = 3.0f
        const val DEFAULT_PAGE_MARGINS = 1.0f
        const val PAGE_MARGINS_STEP = 0.1f

        const val MIN_PARAGRAPH_SPACING = 0.0f
        const val MAX_PARAGRAPH_SPACING = 2.0f
        const val DEFAULT_PARAGRAPH_SPACING = 0.5f
        const val PARAGRAPH_SPACING_STEP = 0.1f

        // The darkest the extra-dim overlay may get; kept under 1.0 so the screen never goes fully black.
        const val MAX_DIM_ALPHA = 0.85f
    }
}

private fun contrastRatio(foreground: Long, background: Long): Double {
    val a = relativeLuminance(foreground)
    val b = relativeLuminance(background)
    return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
}

private fun relativeLuminance(argb: Long): Double {
    fun channel(shift: Int): Double {
        val raw = ((argb shr shift) and 0xFF).toDouble() / 255.0
        return if (raw <= 0.04045) raw / 12.92 else Math.pow((raw + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
}

private fun blendArgb(foreground: Long, background: Long, amount: Float): Long {
    fun channel(shift: Int): Long {
        val foregroundChannel = (foreground shr shift) and 0xFF
        val backgroundChannel = (background shr shift) and 0xFF
        return (backgroundChannel + (foregroundChannel - backgroundChannel) * amount)
            .roundToInt()
            .coerceIn(0, 255)
            .toLong()
    }
    return 0xFF000000L or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}
