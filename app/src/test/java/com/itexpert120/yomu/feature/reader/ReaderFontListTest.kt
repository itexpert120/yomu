package com.itexpert120.yomu.feature.reader

import com.itexpert120.yomu.core.model.CustomFontRef
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderFontListTest {
    private val fonts = listOf("Nunito", "Karla", "Rubik", "Cardo").map { CustomFontRef(it, "/fonts/$it.ttf") }

    private fun shown(count: Int, chosen: String? = null, expanded: Boolean = false) = visibleInstalledFonts(fonts.take(count), chosen, expanded).map { it.family }

    @Test
    fun twoInstalledFontsShowInFull() {
        assertEquals(emptyList<String>(), shown(0))
        assertEquals(listOf("Nunito", "Karla"), shown(2))
    }

    @Test
    fun moreShowTheLatestTwo() {
        assertEquals(listOf("Nunito", "Karla"), shown(4))
        assertEquals(listOf("Nunito", "Karla"), shown(4, chosen = "Karla"))
        assertEquals(listOf("Nunito", "Karla", "Rubik", "Cardo"), shown(4, expanded = true))
    }

    @Test
    fun theOneInUseAlwaysShows() {
        assertEquals(listOf("Nunito", "Cardo"), shown(4, chosen = "Cardo"))
        assertEquals("one that was removed", listOf("Nunito", "Karla"), shown(4, chosen = "Inter"))
    }
}
