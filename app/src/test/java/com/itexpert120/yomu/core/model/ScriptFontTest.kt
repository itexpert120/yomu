package com.itexpert120.yomu.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ScriptFontTest {
    @Test
    fun aLanguageTheReadingFontsDrawNeedsNoOther() {
        listOf("en", "es-MX", "fr", "ru", "vi", null, "", "und").forEach { assertNull("$it", ScriptFont.of(it)) }
    }

    @Test
    fun eachScriptHasItsOwn() {
        assertEquals(ScriptFont.Nastaliq, ScriptFont.of("ur-PK"))
        assertEquals(ScriptFont.Naskh, ScriptFont.of("AR"))
        assertEquals(ScriptFont.Hebrew, ScriptFont.of("iw"))
        assertEquals(ScriptFont.Devanagari, ScriptFont.of("hi_IN"))
        assertEquals(ScriptFont.ChineseTraditional, ScriptFont.of("zh-Hant-TW"))
        assertEquals(ScriptFont.ChineseTraditional, ScriptFont.of("zh_TW"))
        assertEquals(ScriptFont.ChineseSimplified, ScriptFont.of("zh-CN"))
        assertEquals("8 MB", ScriptFont.Japanese.downloadSize)
        assertEquals("Urdu", ScriptFont.languageName("ur-PK"))
    }

    @Test
    fun noLanguageHasTwoFontsAndEveryFileIsThere() {
        val all = ScriptFont.entries.flatMap { it.languages }
        assertEquals(all.size, all.toSet().size)
        ScriptFont.entries.mapNotNull { it.asset }.forEach { assertTrue(it, File("src/main/assets/fonts/$it-Regular.ttf").exists()) }
        val catalog = File("src/main/assets/google_fonts.txt").readLines().map { it.substringBefore('\t') }.toSet()
        ScriptFont.entries.filter { it.asset == null }.forEach { assertTrue(it.name, it.displayName in catalog) }
    }
}
