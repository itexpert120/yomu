package com.itexpert120.yomu.data.fonts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Collections

class FontSamplesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun stop() = scope.cancel()

    private fun face(family: String) = "@font-face {\n  font-family: '$family';\n  src: url(https://fonts.example/${family.replace(' ', '-')}) format('truetype');\n}\n"

    @Test
    fun fontsAskedForTogetherShareAStylesheet() = runBlocking {
        val sheets = Collections.synchronizedList(mutableListOf<String>())
        val samples = FontSamples(
            folder.root,
            scope,
            stylesheet = {
                sheets += it
                face("Lora") + face("PT Serif")
            },
            download = { it.toByteArray() },
        )
        val files = listOf("Lora", "PT Serif", "Unknown").map { async { samples.get(it) } }.awaitAll()
        assertEquals("https://fonts.example/Lora", files[0]?.readText())
        assertEquals("https://fonts.example/PT-Serif", files[1]?.readText())
        assertNull(files[2])
        assertEquals(1, sheets.size)
        // Kept: asking again fetches nothing.
        assertEquals(files[0], samples.get("Lora"))
        assertEquals(1, sheets.size)
    }

    @Test
    fun theFontsGoodForBooksNeedNoNetwork() = runBlocking {
        val samples = FontSamples(folder.root, scope, bundled = { java.io.File("src/main/assets/font-samples/$it").takeIf { file -> file.exists() }?.readBytes() }, stylesheet = { error("asked") }, download = { error("asked") })
        assertEquals(emptyList<String>(), com.itexpert120.yomu.core.model.CURATED_GOOGLE_FONTS.map { it.family }.filter { samples.get(it) == null })
    }

    @Test
    fun aFailedStylesheetGivesNothingAndCanBeAskedForAgain() = runBlocking {
        var online = false
        val samples = FontSamples(folder.root, scope, stylesheet = { if (online) face("Lora") else error("offline") }, download = { it.toByteArray() })
        assertNull(samples.get("Lora"))
        online = true
        assertEquals("https://fonts.example/Lora", samples.get("Lora")?.readText())
    }

    @Test
    fun aQueryNamesEveryFamilyOnce() {
        assertEquals("family=Lora&family=PT+Serif&text=The+quiet+of+a+good+book", FontSamples.sampleQuery(listOf("Lora", "PT Serif", "Lora")))
    }
}
