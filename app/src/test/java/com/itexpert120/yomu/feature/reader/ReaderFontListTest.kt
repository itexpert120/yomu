package com.itexpert120.yomu.feature.reader

import com.itexpert120.yomu.core.model.CustomFontRef
import com.itexpert120.yomu.core.model.ReaderFont
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderFontListTest {
    private fun listed(vararg families: String) = listedInstalledFonts(families.map { CustomFontRef(it, "/fonts/$it.ttf") }, ReaderFont.choices(ReaderFont.Lora)).map { it.family }

    @Test
    fun installedFontsAreListedLatestFirst() {
        assertEquals(listOf("Karla", "Nunito"), listed("Nunito", "Karla"))
    }

    @Test
    fun aDownloadOfABuiltInFontIsNotListedAgain() {
        assertEquals(listOf("Inter"), listed("Lora", "Inter", "EB Garamond"))
    }

    @Test
    fun aFontInstalledTwiceIsListedOnce() {
        assertEquals(listOf("inter", "Karla"), listed("Inter", "Karla", "inter"))
    }
}
