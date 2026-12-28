package com.itexpert120.yomu.reader.epub

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.Closeable
import java.io.File
import java.net.URLDecoder
import java.util.Locale
import java.util.zip.ZipFile

/** One file of the reading order (a chapter, usually), addressed by its path inside the zip. */
data class SpineItem(val index: Int, val path: String, val mediaType: String, val linear: Boolean = true)

/** A place the book names by its role ([types]: `bodymatter`, `acknowledgments`, …). */
data class EpubLandmark(val types: Set<String>, val path: String, val fragment: String?)

/**
 * An opened EPUB: its title and reading order. Only the container and the package document are read
 * up front; chapter files are read on demand with [readText].
 */
class EpubBook private constructor(
    private val zip: ZipFile,
    val title: String?,
    val spine: List<SpineItem>,
    private val guide: List<EpubLandmark>,
    private val navPath: String?,
    /** Every file is one page as published, a picture usually (`rendition:layout pre-paginated`). */
    val fixedLayout: Boolean,
    /** Its pages turn from right to left. */
    val rightToLeft: Boolean,
) : Closeable {

    /** The named places of the navigation document's landmarks and the package's guide. */
    val landmarks: List<EpubLandmark> by lazy {
        guide + (navPath?.let { path -> runCatching { landmarks(readText(path), path.substringBeforeLast('/', "")) }.getOrNull() }.orEmpty())
    }

    /** The raw text of a file inside the book, e.g. a chapter's XHTML. */
    fun readText(path: String): String {
        val entry = zip.getEntry(path) ?: throw EpubException("Missing file in book: $path")
        return zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    /** The first few KB of a file inside the book: its head and what its body opens with. */
    fun readHead(path: String, bytes: Int = 8 * 1024): String {
        val entry = zip.getEntry(path) ?: throw EpubException("Missing file in book: $path")
        val buffer = ByteArray(bytes)
        var read = 0
        zip.getInputStream(entry).use { input ->
            while (read < bytes) {
                val count = input.read(buffer, read, bytes - read)
                if (count < 0) break
                read += count
            }
        }
        return String(buffer, 0, read, Charsets.UTF_8)
    }

    override fun close() = zip.close()

    companion object {
        fun open(file: File): EpubBook {
            val zip = ZipFile(file)
            try {
                val opfPath = rootfilePath(zip)
                val opfDir = opfPath.substringBeforeLast('/', missingDelimiterValue = "")
                val pkg = parsePackage(zip, opfPath)
                val spine = pkg.spine.mapNotNull { ref -> pkg.manifest[ref.id]?.let { it to ref.linear } }
                    .mapIndexed { index, (item, linear) -> SpineItem(index, resolve(opfDir, item.href), item.mediaType, linear) }
                if (spine.isEmpty()) throw EpubException("Book has no reading order")
                val guide = pkg.guide.map { (type, href) -> landmark(setOf(type), opfDir, href) }
                val nav = pkg.manifest.values.firstOrNull { "nav" in it.properties.split(' ') }
                return EpubBook(zip, pkg.title, spine, guide, nav?.let { resolve(opfDir, it.href) }, pkg.fixedLayout ?: hasFixedLayoutOption(zip), pkg.rightToLeft)
            } catch (e: Exception) {
                zip.close()
                throw if (e is EpubException) e else EpubException("Couldn't read book", e)
            }
        }

        /** How books from before EPUB 3 say it; the package's own word goes first, as in foliate's epub.js. */
        private fun hasFixedLayoutOption(zip: ZipFile): Boolean = DISPLAY_OPTIONS.firstNotNullOfOrNull { zip.getEntry(it) }
            ?.let { entry -> zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) } }
            ?.let(FIXED_OPTION::containsMatchIn) ?: false

        private val DISPLAY_OPTIONS = listOf("META-INF/com.apple.ibooks.display-options.xml", "META-INF/com.kobobooks.display-options.xml")
        private val FIXED_OPTION = Regex("""<option\b[^>]*name\s*=\s*["']fixed-layout["'][^>]*>\s*true\s*<""")

        private fun rootfilePath(zip: ZipFile): String {
            val entry = zip.getEntry("META-INF/container.xml") ?: throw EpubException("Not an EPUB: no container")
            val parser = newParser(zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) })
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name.localName() == "rootfile") {
                    parser.getAttributeValue(null, "full-path")?.let { return it }
                }
            }
            throw EpubException("Not an EPUB: no package document")
        }

        private class ManifestItem(val href: String, val mediaType: String, val properties: String)

        private class SpineRef(val id: String, val linear: Boolean)

        private class Package(
            val title: String?,
            val manifest: Map<String, ManifestItem>,
            val spine: List<SpineRef>,
            val guide: List<Pair<String, String>>,
            val fixedLayout: Boolean?,
            val rightToLeft: Boolean,
        )

        private fun landmark(types: Set<String>, baseDir: String, href: String) = EpubLandmark(
            types = types.mapTo(HashSet()) { it.lowercase(Locale.ROOT) },
            path = resolve(baseDir, href),
            fragment = href.substringAfter('#', "").ifEmpty { null },
        )

        /** The landmarks list of the navigation document [nav]; by pattern, as it may not parse as XML. */
        internal fun landmarks(nav: String, baseDir: String): List<EpubLandmark> {
            val list = LANDMARKS_NAV.find(nav)?.groupValues?.get(1) ?: return emptyList()
            return LINK.findAll(list).mapNotNull { link ->
                val href = HREF.find(link.value)?.groupValues?.get(1) ?: return@mapNotNull null
                val types = TYPE.find(link.value)?.groupValues?.get(1)?.split(' ')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
                if (types.isEmpty()) null else landmark(types, baseDir, href.replace("&amp;", "&"))
            }.toList()
        }

        private val LANDMARKS_NAV = Regex("""<nav\b[^>]*epub:type\s*=\s*["'][^"']*\blandmarks\b[^"']*["'][^>]*>(.*?)</nav>""", RegexOption.DOT_MATCHES_ALL)
        private val LINK = Regex("""<a\b[^>]*>""")
        private val HREF = Regex("""href\s*=\s*["']([^"']+)["']""")
        private val TYPE = Regex("""epub:type\s*=\s*["']([^"']+)["']""")

        private fun parsePackage(zip: ZipFile, opfPath: String): Package {
            val entry = zip.getEntry(opfPath) ?: throw EpubException("Missing package document")
            val parser = newParser(zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) })
            var title: String? = null
            val manifest = HashMap<String, ManifestItem>()
            val spine = ArrayList<SpineRef>()
            val guide = ArrayList<Pair<String, String>>()
            var fixedLayout: Boolean? = null
            var rightToLeft = false
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType != XmlPullParser.START_TAG) continue
                when (parser.name.localName()) {
                    "title" -> if (title == null) title = parser.nextText().trim().ifEmpty { null }

                    "item" -> {
                        val id = parser.getAttributeValue(null, "id")
                        val href = parser.getAttributeValue(null, "href")
                        if (id != null && href != null) {
                            manifest[id] = ManifestItem(href, parser.getAttributeValue(null, "media-type").orEmpty(), parser.getAttributeValue(null, "properties").orEmpty())
                        }
                    }

                    "meta" -> if (parser.getAttributeValue(null, "property") == "rendition:layout") {
                        fixedLayout = parser.nextText().trim() == "pre-paginated"
                    }

                    "spine" -> rightToLeft = parser.getAttributeValue(null, "page-progression-direction") == "rtl"

                    "itemref" -> parser.getAttributeValue(null, "idref")?.let { spine += SpineRef(it, parser.getAttributeValue(null, "linear") != "no") }

                    "reference" -> {
                        val type = parser.getAttributeValue(null, "type")
                        val href = parser.getAttributeValue(null, "href")
                        if (type != null && href != null) guide += type to href
                    }
                }
            }
            return Package(title, manifest, spine, guide, fixedLayout, rightToLeft)
        }

        /** Resolves an href relative to the package document's folder into a zip path. */
        internal fun resolve(baseDir: String, href: String): String {
            // URLDecoder is form decoding; keep a literal '+' as itself.
            val decoded = URLDecoder.decode(href.substringBefore('#').replace("+", "%2B"), "UTF-8")
            val parts = ArrayList<String>()
            if (baseDir.isNotEmpty()) parts.addAll(baseDir.split('/'))
            for (segment in decoded.split('/')) {
                when (segment) {
                    "", "." -> Unit
                    ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                    else -> parts.add(segment)
                }
            }
            return parts.joinToString("/")
        }

        internal fun newParser(text: String): XmlPullParser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            // A UTF-8 byte-order mark (or stray whitespace) before "<?xml" is common in the wild —
            // e.g. Calibre-made books' container.xml — and the pull parser rejects the whole file.
            setInput(withoutLeadingJunk(text).reader())
        }

        internal fun withoutLeadingJunk(text: String): String = text.trimStart('\uFEFF', ' ', '\t', '\r', '\n')

        private fun String.localName() = substringAfter(':')
    }
}

class EpubException(message: String, cause: Throwable? = null) : Exception(message, cause)
