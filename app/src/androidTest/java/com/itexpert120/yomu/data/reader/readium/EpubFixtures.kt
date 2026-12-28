package com.itexpert120.yomu.data.reader.readium

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Small EPUBs that between them hold every shape of contents and file naming the parser must keep. */
internal object EpubFixtures {

    val all: Map<String, () -> Map<String, ByteArray>> = linkedMapOf(
        "epub3-nested" to ::epub3Nested,
        "epub2-ncx" to ::epub2Ncx,
        "one-file-many-chapters" to ::oneFileManyChapters,
        "escaped-and-non-latin" to ::escapedAndNonLatin,
        "missing-contents" to ::missingContents,
        "right-to-left" to ::rightToLeft,
        "fixed-layout" to ::fixedLayout,
        "package-at-root" to ::packageAtRoot,
    )

    fun write(files: Map<String, ByteArray>, to: File): File {
        ZipOutputStream(to.outputStream()).use { zip ->
            files.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return to
    }

    // Nested contents, a heading without a link, a query, the contents page in the reading order.
    private fun epub3Nested() = epub(
        metadata = """
            <dc:title id="t2">A Novel</dc:title><meta refines="#t2" property="title-type">subtitle</meta>
            <dc:title id="t1">The Nested Book</dc:title><meta refines="#t1" property="title-type">main</meta>
            <dc:creator>Ann Author</dc:creator><dc:creator>Ben Writer</dc:creator>
            <dc:language>en</dc:language><dc:publisher>Small Press</dc:publisher>
            <dc:description>Two parts &amp; an epilogue.</dc:description>""",
        manifest = nav() + cover() + pages("Text/c1.xhtml", "Text/c2.xhtml", "Text/c3.xhtml", "Text/c4.xhtml"),
        spine = refs("nav") + refs(4),
        files = mapOf(
            "OEBPS/nav.xhtml" to navDocument(
                """
                <li><span>Part One</span><ol>
                  <li><a href="Text/c1.xhtml">One</a><ol><li><a href="Text/c1.xhtml#s2">One, continued</a></li></ol></li>
                  <li><a href="Text/c2.xhtml?x=1">Two</a></li></ol></li>
                <li><a href="Text/c3.xhtml">Part Two</a><ol><li><a href="./Text/../Text/c4.xhtml">Three</a></li></ol></li>
                <li><a href="Text/c1.xhtml">One again</a></li>
                <li><a href="Text/not-there.xhtml">Lost</a></li>
                <li><a href="Text/c4.xhtml">  </a></li>""",
            ).bytes(),
            "OEBPS/Text/c1.xhtml" to chapter("One", 2_400, "s2" to 0.5).bytes(),
            "OEBPS/Text/c2.xhtml" to chapter("Two", 900).bytes(),
            "OEBPS/Text/c3.xhtml" to chapter("Part Two", 10).bytes(),
            "OEBPS/Text/c4.xhtml" to chapter("Three", 5_000).bytes(),
            "OEBPS/cover.png" to png(60, 90),
        ),
    )

    private fun epub2Ncx() = epub(
        version = "2.0",
        metadata = """
            <dc:title>An Older Book</dc:title><dc:creator opf:role="aut" opf:file-as="Writer, Old">Old Writer</dc:creator>
            <dc:language>fr</dc:language><dc:publisher>Vieille Maison</dc:publisher><meta name="cover" content="cover"/>""",
        manifest = """<item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
            <item id="cover" href="cover.png" media-type="image/png"/>""" + pages("a.html", "b.html", "c.html"),
        spineAttributes = """toc="ncx"""",
        spine = refs(3),
        files = mapOf(
            "OEBPS/toc.ncx" to ncx(
                """
                <navPoint id="n1" playOrder="1"><navLabel><text>Livre I</text></navLabel><content src="a.html"/>
                  <navPoint id="n2" playOrder="2"><navLabel><text>Chapitre 1</text></navLabel><content src="a.html#ch1"/></navPoint>
                  <navPoint id="n3" playOrder="3"><navLabel><text>Chapitre 2</text></navLabel><content src="b.html"/></navPoint>
                </navPoint>
                <navPoint id="n4" playOrder="4"><navLabel><text>Livre II</text></navLabel><content src="c.html"/></navPoint>""",
            ).bytes(),
            "OEBPS/a.html" to chapter("Livre I", 1_500, "ch1" to 0.1).bytes(),
            "OEBPS/b.html" to chapter("Chapitre 2", 3_000).bytes(),
            "OEBPS/c.html" to chapter("Livre II", 700).bytes(),
            "OEBPS/cover.png" to png(40, 60),
        ),
    )

    // Anchors out of order, one that isn't in the file, and one on an <a name>.
    private fun oneFileManyChapters() = epub(
        metadata = "<dc:title>Poems</dc:title><dc:creator>A Poet</dc:creator><dc:language>en</dc:language>",
        manifest = nav() + pages("all.xhtml", "notes.xhtml"),
        spine = refs(2),
        files = mapOf(
            "OEBPS/nav.xhtml" to navDocument(
                """
                <li><a href="all.xhtml">Poems</a></li><li><a href="all.xhtml#p1">First</a></li>
                <li><a href="all.xhtml#p2">Second</a></li><li><a href="all.xhtml#gone">Missing</a></li>
                <li><a href="all.xhtml#p3">Third</a></li><li><a href="notes.xhtml#n1">Notes</a></li>""",
            ).bytes(),
            "OEBPS/all.xhtml" to chapter("Poems", 6_000, "p1" to 0.05, "p2" to 0.4, "p3" to 0.8).bytes(),
            "OEBPS/notes.xhtml" to """<html xmlns="$XHTML"><head><title>x</title></head><body><p>Before</p><a name="n1"/><p>After</p></body></html>""".bytes(),
        ),
    )

    private fun escapedAndNonLatin() = epub(
        metadata = "<dc:title>草枕</dc:title><dc:creator>夏目漱石</dc:creator><dc:language>ja</dc:language>",
        manifest = nav() + pages("Text/chapter%20one.xhtml", "Text/第二章.xhtml", "Text/%E7%AC%AC%E4%B8%89.xhtml", "Text/a+b.xhtml", "Text/d&amp;e.xhtml"),
        spine = refs(5),
        files = mapOf(
            "OEBPS/nav.xhtml" to navDocument(
                """
                <li><a href="Text/chapter%20one.xhtml">一</a></li>
                <li><a href="Text/第二章.xhtml">二</a></li>
                <li><a href="Text/第二章.xhtml#dantèss">二の二</a></li>
                <li><a href="Text/%E7%AC%AC%E4%B8%89.xhtml#%E7%AF%80">三</a></li>
                <li><a href="Text/a+b.xhtml">四</a></li>
                <li><a href="Text/d&amp;e.xhtml#x%20y">五</a></li>
                <li><a href="Text/a+b.xhtml#節">六</a></li>""",
            ).bytes(),
            "OEBPS/Text/chapter one.xhtml" to chapter("一", 1_300).bytes(),
            "OEBPS/Text/第二章.xhtml" to chapter("二", 2_600, "dantèss" to 0.3).bytes(),
            "OEBPS/Text/第三.xhtml" to chapter("三", 1_100, "節" to 0.6).bytes(),
            "OEBPS/Text/a+b.xhtml" to chapter("四", 4_100, "節" to 0.7).bytes(),
            "OEBPS/Text/d&e.xhtml" to chapter("五", 2_050, "x y" to 0.2).bytes(),
        ),
    )

    private fun missingContents() = epub(
        metadata = "<dc:title>No Contents</dc:title>",
        manifest = pages("1.xhtml", "2.xhtml"),
        spine = refs(2),
        files = mapOf("OEBPS/1.xhtml" to chapter("1", 100).bytes(), "OEBPS/2.xhtml" to chapter("2", 3_100).bytes()),
    )

    private fun rightToLeft() = epub(
        metadata = "<dc:title>كتاب</dc:title><dc:creator>كاتب</dc:creator><dc:language>ar</dc:language>",
        manifest = nav() + pages("fasl1.xhtml", "fasl2.xhtml"),
        spineAttributes = """page-progression-direction="rtl"""",
        spine = refs(2),
        files = mapOf(
            "OEBPS/nav.xhtml" to navDocument("""<li><a href="fasl1.xhtml">الفصل الأول</a></li><li><a href="fasl2.xhtml">الفصل الثاني</a></li>""").bytes(),
            "OEBPS/fasl1.xhtml" to chapter("الفصل الأول", 2_000).bytes(),
            "OEBPS/fasl2.xhtml" to chapter("الفصل الثاني", 1_000).bytes(),
        ),
    )

    private fun fixedLayout() = epub(
        metadata = """<dc:title>Pictures</dc:title><dc:language>en</dc:language>
            <meta property="rendition:layout">pre-paginated</meta><meta property="rendition:spread">landscape</meta>""",
        manifest = nav() + cover() + pages("p1.xhtml", "p2.xhtml"),
        spine = """<itemref idref="p1" properties="page-spread-right"/><itemref idref="p2" properties="page-spread-left"/>""",
        files = mapOf(
            "OEBPS/nav.xhtml" to navDocument("""<li><a href="p1.xhtml">Cover</a></li><li><a href="p2.xhtml">Page</a></li>""").bytes(),
            "OEBPS/p1.xhtml" to chapter("Cover", 5).bytes(),
            "OEBPS/p2.xhtml" to chapter("Page", 5).bytes(),
            "OEBPS/cover.png" to png(120, 80),
        ),
    )

    // The package at the top of the zip, its chapters above the contents page, one file listed twice.
    private fun packageAtRoot() = epub(
        directory = "",
        metadata = "<dc:title>Root</dc:title><dc:creator>R</dc:creator><dc:creator>R</dc:creator><dc:language>en-GB</dc:language>",
        manifest = """<item id="nav" href="nav/toc.xhtml" media-type="application/xhtml+xml" properties="nav"/>""" + pages("one.xhtml", "two.xhtml"),
        spine = refs("nav") + refs(2) + refs("p1"),
        files = mapOf(
            "nav/toc.xhtml" to navDocument("""<li><a href="../one.xhtml">One</a></li><li><a href="../two.xhtml">Two</a></li><li><a href="https://example.org/">Away</a></li>""").bytes(),
            "one.xhtml" to chapter("One", 1_024).bytes(),
            "two.xhtml" to chapter("Two", 1_025).bytes(),
        ),
    )

    private const val XHTML = "http://www.w3.org/1999/xhtml"

    private fun epub(
        metadata: String,
        manifest: String,
        spine: String,
        files: Map<String, ByteArray>,
        version: String = "3.0",
        directory: String = "OEBPS/",
        spineAttributes: String = "",
    ): Map<String, ByteArray> = linkedMapOf(
        "mimetype" to "application/epub+zip".bytes(),
        "META-INF/container.xml" to """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="${directory}content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""".bytes(),
        "${directory}content.opf" to """<?xml version="1.0" encoding="UTF-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" version="$version" unique-identifier="id">
            <metadata xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:opf="http://www.idpf.org/2007/opf"><dc:identifier id="id">urn:fixture</dc:identifier>$metadata</metadata>
            <manifest>$manifest</manifest><spine $spineAttributes>$spine</spine></package>""".bytes(),
    ) + files

    private fun nav() = """<item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>"""

    private fun cover() = """<item id="cover" href="cover.png" media-type="image/png" properties="cover-image"/>"""

    private fun pages(vararg hrefs: String) = hrefs.withIndex()
        .joinToString("") { (i, href) -> """<item id="p${i + 1}" href="$href" media-type="application/xhtml+xml"/>""" }

    private fun refs(count: Int) = (1..count).joinToString("") { """<itemref idref="p$it"/>""" }

    private fun refs(id: String) = """<itemref idref="$id"/>"""

    private fun navDocument(items: String) = """<?xml version="1.0" encoding="UTF-8"?>
        <html xmlns="$XHTML" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>Contents</title></head>
        <body><nav epub:type="toc"><ol>$items</ol></nav></body></html>"""

    private fun ncx(points: String) = """<?xml version="1.0" encoding="UTF-8"?>
        <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><head/><docTitle><text>x</text></docTitle><navMap>$points</navMap></ncx>"""

    /** A page of [letters] letters, with each anchor on a paragraph starting at its share of them. */
    private fun chapter(title: String, letters: Int, vararg anchors: Pair<String, Double>): String {
        val text = StringBuilder()
        var at = 0
        anchors.forEach { (id, share) ->
            val start = (letters * share).toInt()
            text.append("<p>").append("a".repeat(start - at)).append("</p><p id=\"").append(id).append("\"></p>")
            at = start
        }
        text.append("<p>").append("b".repeat(letters - at)).append("</p>")
        return """<?xml version="1.0" encoding="UTF-8"?><html xmlns="$XHTML"><head><title>$title</title></head><body>$text</body></html>"""
    }

    private fun png(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private fun String.bytes() = toByteArray(Charsets.UTF_8)
}
