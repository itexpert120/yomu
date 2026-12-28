package com.itexpert120.yomu.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSettingsTest {
    @Test
    fun builtInThemesKeepTheirTextReadable() {
        ReaderThemeMode.entries.filter { it != ReaderThemeMode.Custom }.forEach { theme ->
            val palette = ReaderSettings(theme = theme).colorPalette
            fun check(name: String, argb: Long, minimum: Double) {
                val ratio = contrast(argb, palette.backgroundArgb)
                assertTrue("${theme.displayName} $name is $ratio:1", ratio >= minimum)
            }
            check("text", palette.textArgb, 7.0)
            check("quiet text", palette.secondaryTextArgb, 4.5)
            check("link", palette.linkArgb, 4.5)
            val selected = contrast(palette.textArgb, palette.selectionArgb)
            assertTrue("${theme.displayName} selected text is $selected:1", selected >= 4.5)
        }
    }

    @Test
    fun choicesKeepAnEarlierFontOnlyForItsReader() {
        val offered = listOf(ReaderFont.Lora, ReaderFont.Merriweather, ReaderFont.Garamond, ReaderFont.OpenSans, ReaderFont.Atkinson)
        assertEquals(offered, ReaderFont.choices(ReaderFont.Lora))
        assertEquals(offered + ReaderFont.Literata, ReaderFont.choices(ReaderFont.Literata))
    }

    @Test
    fun everyStoredFontAndThemeNameIsStillKnown() {
        // Saved and synced settings carry these names.
        val fonts = listOf("Literata", "Garamond", "Bitter", "Atkinson", "Figtree", "Lora", "Karla", "Rubik", "Cardo", "Nunito")
        assertTrue(ReaderFont.entries.map { it.name }.containsAll(fonts))
        assertEquals(listOf("Light", "Mist", "Sepia", "Dusk", "Dark", "Black", "Custom"), ReaderThemeMode.entries.map { it.name })
    }

    @Test
    fun textIsLighterOnADarkPageWhereTheFontNeedsIt() {
        val settings = ReaderSettings(font = ReaderFont.Merriweather)
        assertEquals(380, settings.copy(theme = ReaderThemeMode.Light).textWeight)
        assertEquals(340, settings.copy(theme = ReaderThemeMode.Dusk).textWeight)
        assertEquals(400, settings.copy(customFont = CustomFontRef("Inter", "/fonts/Inter.ttf")).textWeight)
        ReaderFont.entries.forEach { font ->
            val held = font.weights ?: 400..400
            assertTrue("$font holds its weights", font.weight in held && font.darkWeight in held)
        }
    }

    private fun contrast(a: Long, b: Long): Double {
        fun luminance(argb: Long): Double {
            fun channel(shift: Int): Double {
                val raw = ((argb shr shift) and 0xFF) / 255.0
                return if (raw <= 0.04045) raw / 12.92 else Math.pow((raw + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
        }
        val (x, y) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (x + 0.05) / (y + 0.05)
    }

    @Test
    fun customTextIsShownAsChosenAndOnlyTheControlsAreCorrected() {
        val settings = ReaderSettings(
            theme = ReaderThemeMode.Custom,
            customBackground = 0xFFFFFFFF,
            customText = 0xFFFDFDFD,
        )

        assertEquals(0xFFFDFDFD, settings.textArgb)
        assertEquals(0xFF171717, settings.colorPalette.controlsInkArgb)
        assertEquals(false, settings.hasReadableColors)
    }

    @Test
    fun readableCustomTextIsPreserved() {
        val settings = ReaderSettings(
            theme = ReaderThemeMode.Custom,
            customBackground = 0xFF101010,
            customText = 0xFFEAEAEA,
        )

        assertEquals(0xFFEAEAEA, settings.textArgb)
        assertNotEquals(settings.textArgb, settings.colorPalette.secondaryTextArgb)
        assertNotEquals(settings.backgroundArgb, settings.colorPalette.selectionArgb)
    }

    @Test
    fun aDeletedThemeLeavesNoColoursBehind() {
        val made = ReaderSettings(theme = ReaderThemeMode.Custom, customBackground = 0xFFF0E0FF, customText = 0xFF201030)
        assertEquals(null, made.customTwin)
        assertEquals(ReaderSettings(theme = ReaderThemeMode.Light), made.withoutCustomColors())
        assertEquals(ReaderThemeMode.Dark, made.copy(customBackground = 0xFF101820).withoutCustomColors().theme)

        val sepia = ReaderSettings(theme = ReaderThemeMode.Sepia)
        val copied = sepia.copy(theme = ReaderThemeMode.Custom, customBackground = sepia.backgroundArgb, customText = sepia.textArgb)
        assertEquals(ReaderThemeMode.Sepia, copied.customTwin)
        assertEquals(sepia, copied.withoutCustomColors())
    }
}
