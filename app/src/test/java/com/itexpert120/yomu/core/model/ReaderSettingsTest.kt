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
        }
    }

    @Test
    fun choicesKeepAnEarlierFontOnlyForItsReader() {
        assertEquals(5, ReaderFont.choices(ReaderFont.Literata).size)
        assertTrue(ReaderFont.Lora in ReaderFont.choices(ReaderFont.Lora))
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
    fun unreadableCustomTextIsCorrected() {
        val settings = ReaderSettings(
            theme = ReaderThemeMode.Custom,
            customBackground = 0xFFFFFFFF,
            customText = 0xFFFDFDFD,
        )

        assertNotEquals(0xFFFDFDFD, settings.textArgb)
        assertEquals(0xFF171717, settings.textArgb)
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
}
