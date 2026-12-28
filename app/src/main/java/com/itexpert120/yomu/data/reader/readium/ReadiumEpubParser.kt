package com.itexpert120.yomu.data.reader.readium

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.itexpert120.yomu.core.model.BookSeries
import com.itexpert120.yomu.core.reader.ReaderPublicationCache
import com.itexpert120.yomu.core.reader.ReaderTocItem
import com.itexpert120.yomu.core.reader.isContentsFile
import com.itexpert120.yomu.data.reader.anchorPositions
import com.itexpert120.yomu.data.reader.readOpfNames
import com.itexpert120.yomu.reader.epub.EpubBook
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.DelicateReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.cover
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File
import java.net.URLDecoder
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.ceil

/**
 * Reads EPUBs with Readium's parser: metadata and cover at import, contents and chapter sizes for
 * the reader. The only class that touches Readium, which draws nothing here.
 *
 * Read marks, progress and synced records are stored under the ids, hrefs and sizes made here, so
 * they must never change (`EpubParserGoldenTest`).
 */
@Singleton
class ReadiumEpubParser @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    data class ExtractedMetadata(
        val title: String?,
        val author: String?,
        val description: String?,
        val language: String?,
        val publisher: String?,
        val series: BookSeries?,
        val cover: Bitmap?,
        val publicationCache: ReaderPublicationCache,
    )

    private val httpClient = DefaultHttpClient()
    private val assetRetriever = AssetRetriever(context.contentResolver, httpClient)
    private val publicationOpener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            context = context,
            httpClient = httpClient,
            assetRetriever = assetRetriever,
            pdfFactory = null,
        ),
    )

    /** The book's metadata, cover and contents, or null if the file can't be opened as a publication. */
    suspend fun extract(file: File): ExtractedMetadata? = read(file) { publication ->
        val metadata = publication.metadata
        // The names as the publisher wrote them, not an alternate script Readium may prefer.
        val own = readOpfNames(file)
        ExtractedMetadata(
            title = own?.title ?: metadata.title,
            // The same person can be listed twice (dc:creator and a dcterms:creator meta).
            author = (own?.creators?.takeIf { it.isNotEmpty() } ?: metadata.authors.map { it.name.trim() })
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString(", ")
                .ifBlank { null },
            description = metadata.description,
            language = metadata.languages.firstOrNull(),
            publisher = metadata.publishers.mapNotNull { it.name }.firstOrNull(),
            series = own?.series
                ?: metadata.belongsToSeries.firstOrNull()?.let { BookSeries(it.name, it.position) }?.takeIf { it.name.isNotBlank() },
            cover = publication.cover(),
            publicationCache = publication.index(file),
        )
    }

    /** The contents and chapter sizes of the book at [filePath], or null if it can't be read. */
    suspend fun publicationCache(filePath: String): ReaderPublicationCache? = try {
        File(filePath).let { file -> read(file) { it.index(file) } }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        null
    }

    /** The contents of the book at [filePath], or null if it can't be opened. */
    suspend fun tableOfContents(filePath: String): List<ReaderTocItem>? = File(filePath).let { file ->
        read(file) { it.contents(file) }
    }

    private suspend fun <T> read(file: File, block: suspend (Publication) -> T): T? {
        val asset = assetRetriever.retrieve(file.toUrl(isDirectory = false)).getOrElse { return null }
        val publication = publicationOpener.open(asset, allowUserInteraction = false)
            .getOrElse {
                asset.close()
                return null
            }
        return try {
            block(publication)
        } finally {
            runCatching { publication.close() }
        }
    }

    private suspend fun Publication.index(file: File) = ReaderPublicationCache(
        toc = contents(file),
        resourceWeights = resourceWeightMap(file.absolutePath, readingOrder),
    ).let { if (isFixedLayout(file)) it.asFixedPages() else it }

    private suspend fun isFixedLayout(file: File) = withContext(Dispatchers.IO) {
        runCatching { EpubBook.open(file).use { it.fixedLayout } }.getOrDefault(false)
    }

    private suspend fun Publication.contents(file: File): List<ReaderTocItem> = withContext(Dispatchers.Default) {
        flattenedTableOfContents().withAnchorStarts(file.absolutePath).map { it.item }
    }
}

internal data class ReadiumTocEntry(
    val item: ReaderTocItem,
    val locator: Locator?,
)

/** The book's navigation tree as flat rows, in order. */
@OptIn(DelicateReadiumApi::class)
internal fun Publication.flattenedTableOfContents(): List<ReadiumTocEntry> = buildList {
    val exactResources = LinkedHashMap<String, Link>()
    val resourcesWithoutQuery = LinkedHashMap<String, Link>()
    fun indexLinks(links: List<Link>) {
        links.forEach { link ->
            val normalized = link.url().normalize().removeFragment()
            exactResources.putIfAbsent(normalized.toString(), link)
            resourcesWithoutQuery.putIfAbsent(normalized.removeQuery().toString(), link)
            indexLinks(link.alternates)
            indexLinks(link.children)
        }
    }
    // Match Readium Manifest.linkWithHref() precedence without rescanning and normalizing the full
    // manifest for every TOC row. That implementation is quadratic on books with huge spine/TOCs.
    indexLinks(readingOrder)
    indexLinks(resources)
    indexLinks(links)

    fun addLinks(links: List<Link>, depth: Int) {
        links.forEach { link ->
            val title = link.title?.trim()?.takeIf { it.isNotEmpty() }
            if (title != null) {
                fun resourceFor(url: Url): Link? {
                    val normalized = url.removeFragment().normalize()
                    return exactResources[normalized.toString()]
                        ?: resourcesWithoutQuery[normalized.removeQuery().toString()]
                }
                val original = link.url()
                val target = original.takeIf { resourceFor(it) != null }
                    ?: link.repairedNonAsciiHref()?.takeIf { resourceFor(it) != null }
                    ?: original
                val resourceUrl = target.removeFragment()
                val resourceLink = resourceFor(target)
                val locator = resourceLink?.mediaType?.let { mediaType ->
                    Locator(
                        href = resourceUrl,
                        mediaType = mediaType,
                        title = resourceLink.title ?: link.title,
                        locations = Locator.Locations(
                            fragments = listOfNotNull(target.fragment),
                            progression = if (target.fragment == null) 0.0 else null,
                        ),
                    )
                }
                val resourceHref = locator?.href?.toString() ?: link.url().toString()
                add(
                    ReadiumTocEntry(
                        item = ReaderTocItem(
                            id = locator?.stableTocId() ?: link.url().toString(),
                            title = title,
                            locatorJson = locator?.toJSON()?.toString(),
                            depth = depth,
                            resourceHref = resourceHref,
                        ),
                        locator = locator,
                    ),
                )
            }
            if (link.children.isNotEmpty()) addLinks(link.children, depth + 1)
        }
    }

    addLinks(tableOfContents, depth = 0)
}

/**
 * Measures where entries that target an anchor inside their resource start ([anchorPositions]), so
 * several sections in one file are told apart instead of all starting at 0 (where the last of them
 * always won). Reads each such resource from the EPUB at [filePath] once. An anchor that can't be
 * found starts where the entry before it in the same file does.
 */
internal suspend fun List<ReadiumTocEntry>.withAnchorStarts(filePath: String): List<ReadiumTocEntry> {
    val anchored = filter { it.locator?.locations?.fragments?.firstOrNull() != null }
    if (anchored.isEmpty()) return this
    val positions: Map<String, Map<String, Double>> = withContext(Dispatchers.IO) {
        runCatching {
            ZipFile(File(filePath)).use { archive ->
                anchored.groupBy { it.locator!!.href.toString() }.mapValues { (href, entries) ->
                    val name = href.substringBefore('#').substringBefore('?').removePrefix("/")
                    val entry = archive.getEntry(name)
                        ?: archive.getEntry(URLDecoder.decode(name, Charsets.UTF_8.name()))
                    val markup = entry?.let { archive.getInputStream(it).use { s -> s.readBytes().toString(Charsets.UTF_8) } }
                    val ids = entries.flatMap { anchorForms(it.locator!!.locations.fragments.first()) }.toSet()
                    markup?.let { anchorPositions(it, ids) }.orEmpty()
                }
            }
        }.getOrDefault(emptyMap())
    }
    val lastStart = HashMap<String, Double>()
    return map { entry ->
        val locator = entry.locator ?: return@map entry
        val href = locator.href.toString()
        val fragment = locator.locations.fragments.firstOrNull()
        if (fragment == null) {
            lastStart[href] = 0.0
            return@map entry
        }
        val measured = positions[href]?.let { found -> anchorForms(fragment).firstNotNullOfOrNull { found[it] } }
        val start = measured ?: lastStart[href] ?: 0.0
        lastStart[href] = start
        entry.copy(item = entry.item.copy(startProgression = start))
    }
}

/** A fragment as written, and percent-decoded (non-ASCII ids arrive encoded). */
private fun anchorForms(fragment: String): List<String> = listOfNotNull(fragment, runCatching { URLDecoder.decode(fragment, Charsets.UTF_8.name()) }.getOrNull()).distinct()

/**
 * Readium's `Url.fromEpubHref` rejects any href containing non-ASCII characters (e.g.
 * `ch864.xhtml#chapter-851-dwayne-dantèss`) as a URL and falls back to treating the whole string as
 * a decoded path, which percent-encodes the `#` and drops the fragment. Split it back apart.
 */
private fun Link.repairedNonAsciiHref(): Url? {
    val url = url()
    if (url.fragment != null) return null
    val path = url.path ?: return null
    val hash = path.indexOf('#').takeIf { it > 0 } ?: return null
    val resource = Url.fromDecodedPath(path.substring(0, hash)) ?: return null
    val fragment = path.substring(hash + 1).takeIf { it.isNotEmpty() } ?: return resource
    return Url("$resource#${Uri.encode(fragment)}") ?: resource
}

private fun Locator.stableTocId(): String = buildString {
    append(href.toString())
    locations.fragments.firstOrNull()?.takeIf { it.isNotBlank() }?.let {
        append('#')
        append(it)
    }
}

private const val POSITION_CHUNK_BYTES = 1024.0

/** Stable cache key shared by import-time and open-time resource metadata. */
internal fun Link.normalizedResourceCacheKey(): String = url().normalize().removeFragment().removeQuery().toString()

/**
 * Computes the position weight for each reading-order resource from the EPUB central directory.
 * This is intentionally metadata-only: it does not read resource bodies.
 */
internal suspend fun resourceWeightMap(
    filePath: String,
    readingOrder: List<Link>,
): Map<String, Int> = withContext(Dispatchers.IO) {
    runCatching {
        ZipFile(File(filePath)).use { archive ->
            readingOrder.associate { link ->
                val entryName = link.url().toString()
                    .substringBefore('#')
                    .substringBefore('?')
                    .removePrefix("/")
                val length = (
                    archive.getEntry(entryName)
                        ?: archive.getEntry(java.net.URLDecoder.decode(entryName, Charsets.UTF_8.name()))
                    )?.size?.takeUnless { isContentsFile(entryName) } ?: 0L
                link.normalizedResourceCacheKey() to ceil(
                    length.coerceAtLeast(1L).toDouble() / POSITION_CHUNK_BYTES,
                ).toInt().coerceAtLeast(1)
            }
        }
    }.getOrElse {
        readingOrder.associate { it.normalizedResourceCacheKey() to 1 }
    }
}
