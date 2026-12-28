package com.itexpert120.yomu.core.reader

import kotlinx.serialization.json.Json

/**
 * A book's own contents page in its reading order (`nav.xhtml`, `toc.html`). For a long book it is
 * mostly links, hundreds of KB of them, and must not count as pages of reading.
 */
internal fun isContentsFile(href: String): Boolean = ContentsFile.matches(href.substringBefore('#').substringAfterLast('/'))

private val ContentsFile = Regex("(nav|toc)\\.x?html?", RegexOption.IGNORE_CASE)

/** Stable Room representation for the reader publication cache. */
object ReaderPublicationCacheCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeToc(items: List<ReaderTocItem>): String = json.encodeToString(items)

    fun encodeWeights(weights: Map<String, Int>): String = json.encodeToString(weights)

    /** Returns null for a missing/corrupt TOC; malformed weights intentionally become a cache miss. */
    fun decode(tocJson: String?, resourceWeightsJson: String?): ReaderPublicationCache? {
        if (tocJson == null) return null
        val toc = runCatching { json.decodeFromString<List<ReaderTocItem>>(tocJson) }
            .getOrNull() ?: return null
        // TOCs cached before non-ASCII anchors were repaired stored those rows as unjumpable with an
        // encoded `#` (`%23`) in the href; treat them as a miss so the TOC is re-extracted.
        if (toc.any { it.locatorJson == null && "%23" in it.resourceHref }) return null
        // TOCs cached before anchor entries were measured have every section of a file starting at
        // 0, so the reader named the last of them; re-extract to measure them.
        if (toc.any { it.startProgression == null && it.locatorJson?.contains("\"fragments\"") == true }) return null
        val weights = resourceWeightsJson
            ?.let { runCatching { json.decodeFromString<Map<String, Int>>(it) }.getOrNull() }
            ?.let { all -> if (all.values.all { it == 0 }) return ReaderPublicationCache(toc, all) else all.filterValues { it > 0 } }
            // Weights cached before the book's own contents file counted for nothing.
            ?.mapValues { (href, weight) -> if (isContentsFile(href)) 1 else weight }
            .orEmpty()
        return ReaderPublicationCache(toc = toc, resourceWeights = weights)
    }
}
