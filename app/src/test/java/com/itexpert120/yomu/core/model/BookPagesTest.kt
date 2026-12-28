package com.itexpert120.yomu.core.model

import com.itexpert120.yomu.core.reader.ReaderPublicationCache
import com.itexpert120.yomu.core.reader.ReaderPublicationCacheCodec
import com.itexpert120.yomu.core.reader.ReaderTocItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookPagesTest {
    @Test
    fun lengthIsMeasuredFromTheText() {
        // 2,250 bytes a page.
        assertEquals(100, BookPages.count(225_000 / 1024.0))
        assertEquals(1, BookPages.count(0.2))
        assertNull(BookPages.count(0.0))
        assertNull(BookPages.count(null))
    }

    @Test
    fun aPlaceIsAPageOfTheBook() {
        assertEquals("1 of 480", BookPages.place(0.0, 480))
        assertEquals("149 of 480", BookPages.place(0.31, 480))
        assertEquals("480 of 480", BookPages.place(1.0, 480))
        assertEquals("31%", BookPages.place(0.31, null))
    }

    @Test
    fun aBooksOwnContentsFileIsNotReading() {
        val cache = ReaderPublicationCacheCodec.decode("[]", """{"EPUB/nav.xhtml":169,"EPUB/text/navy.xhtml":40}""")
        assertEquals(mapOf("EPUB/nav.xhtml" to 1, "EPUB/text/navy.xhtml" to 40), cache?.resourceWeights)
    }

    @Test
    fun aPictureBooksFilesAreItsPages() {
        val toc = listOf("p0", "p7").map { ReaderTocItem(it, it, "{}", 0, resourceHref = it) }
        val cache = ReaderPublicationCache(toc, (0 until 20).associate { "p$it" to 300 }).asFixedPages()
        val stored = ReaderPublicationCacheCodec.decode(ReaderPublicationCacheCodec.encodeToc(toc), ReaderPublicationCacheCodec.encodeWeights(cache.resourceWeights))!!
        assertEquals(20, stored.pageCount)
        assertEquals(listOf(1, 8), stored.startPages())
    }

    @Test
    fun contentsNameThePageEachEntryStartsOn() {
        fun item(id: String, start: Double? = null, jumpable: Boolean = true) = ReaderTocItem(id, id, if (jumpable) "{}" else null, 0, resourceHref = id.substringBefore('#'), startProgression = start)
        val cache = ReaderPublicationCache(
            toc = listOf(item("a.xhtml"), item("Volume", jumpable = false), item("b%20c.xhtml"), item("b%20c.xhtml#two", 0.5), item("gone.xhtml")),
            resourceWeights = linkedMapOf("a.xhtml" to 225, "b c.xhtml" to 225),
        )
        assertEquals(205, cache.pageCount)
        assertEquals(listOf(1, null, 103, 154, null), cache.startPages())
        assertEquals(List(5) { null }, cache.copy(resourceWeights = emptyMap()).startPages())
    }
}
