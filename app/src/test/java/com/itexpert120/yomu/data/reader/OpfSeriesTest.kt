package com.itexpert120.yomu.data.reader

import com.itexpert120.yomu.core.model.BookSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpfSeriesTest {
    @Test
    fun epub3() = assertEquals(
        BookSeries("Harbour Tales & Others", 2.0),
        opfSeries(
            """<meta property="belongs-to-collection" id="set">The Complete Works</meta><meta refines="#set" property="collection-type">set</meta>
            <meta refines="#set" property="group-position">7</meta>
            <meta id='s' property='belongs-to-collection'>Harbour Tales &amp; Others</meta><meta refines='#s' property='collection-type'>series</meta>
            <meta refines="#s" property="group-position">2</meta>""",
        ),
    )

    @Test
    fun calibre() {
        assertEquals(BookSeries("كتب البحر", 1.5), opfSeries("""<meta name="calibre:series" content="كتب البحر"/><meta content="1.5" name="calibre:series_index"/>"""))
        assertEquals(BookSeries("Tales > More"), opfSeries("""<opf:meta name="calibre:series" content="Tales > More"></opf:meta>"""))
        assertNull(opfSeries("""<meta name="calibre:series" content=""/><meta name="calibre:series_index" content="1.0"/>"""))
    }

    /** What Readium leaves out: a collection of no stated kind, and Calibre's number beside EPUB 3's name. */
    @Test
    fun collectionsReadiumMisses() {
        val untyped = """<meta property="belongs-to-collection" id="c">Harbour Tales</meta>"""
        assertEquals(BookSeries("Harbour Tales", 3.0), opfSeries("""$untyped<meta refines="#c" property="group-position">3</meta>"""))
        // Nothing says it is a series: it could be a publisher's list.
        assertNull(opfSeries(untyped))
        val typed = """$untyped<meta refines="#c" property="collection-type">series</meta><meta name="calibre:series_index" content="4"/>"""
        assertEquals(BookSeries("Harbour Tales", 4.0), opfSeries("""$typed<meta name="calibre:series" content="Harbour Tales"/>"""))
        assertEquals(BookSeries("Harbour Tales"), opfSeries("""$typed<meta name="calibre:series" content="Another"/>"""))
    }

    @Test
    fun noSeries() {
        assertNull(opfSeries("""<dc:title>Alone</dc:title><meta name="cover" content="c"/>"""))
        assertNull(opfSeries("""<meta property="belongs-to-collection" id="c">A Set</meta><meta refines="#c" property="collection-type">set</meta>"""))
    }

    @Test
    fun numbers() {
        assertEquals(listOf("2", "1.5", "0", "10"), listOf(2.0, 1.5, 0.0, 10.0).map(BookSeries::numberText))
        assertEquals(listOf(2.0, 1.5, 1.5, 1.5, 0.0), listOf(" 2 ", "1.5", "1,5", "١٫٥", "0").map(BookSeries::parseNumber))
        listOf("", "two", "-1", "1.2.3", "1e5", ".", "NaN").forEach { assertNull(it, BookSeries.parseNumber(it)) }
        assertEquals("Harbour Tales, book 1.5", BookSeries("Harbour Tales", 1.5).label)
        assertEquals("Harbour Tales", BookSeries("Harbour Tales").label)
    }
}
