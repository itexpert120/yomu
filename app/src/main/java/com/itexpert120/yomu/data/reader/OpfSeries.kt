package com.itexpert120.yomu.data.reader

import com.itexpert120.yomu.core.model.BookSeries

/**
 * The series a package document names. EPUB 3's `belongs-to-collection` first, when it says it is a
 * series; then one that doesn't say what kind of collection it is but numbers the book in it; then
 * Calibre's `calibre:series` and `calibre:series_index`.
 *
 * Readium reads the first and the last of these. It drops an untyped collection's kind, so a boxed
 * set and a series look the same there, and it ignores Calibre's number once EPUB 3 names a series.
 */
internal fun opfSeries(metadata: String): BookSeries? {
    val metas = META.findAll(metadata).map { Meta(it.groupValues[1], xmlText(it.groupValues[2])) }.toList()
    fun refinement(id: String?, property: String) = id?.let { metas.firstOrNull { meta -> meta["refines"] == "#$id" && meta["property"] == property }?.text }
    fun named(name: String) = metas.firstOrNull { it["name"] == name || it["property"] == name }
        ?.let { it["content"] ?: it.text }?.takeIf { it.isNotEmpty() }

    val calibre = named("calibre:series")
    val calibreNumber = named("calibre:series_index")?.let(BookSeries::parseNumber)

    // A collection can sit inside another; only the ones the book itself is in count.
    val collections = metas.filter { it["property"] == "belongs-to-collection" && it["refines"] == null && it.text.isNotEmpty() }
    fun number(meta: Meta) = refinement(meta["id"], "group-position")?.let(BookSeries::parseNumber)
    val collection = collections.firstOrNull { refinement(it["id"], "collection-type").equals("series", ignoreCase = true) }
        ?: collections.firstOrNull { refinement(it["id"], "collection-type") == null && number(it) != null }
    return when {
        collection != null -> BookSeries(collection.text, number(collection) ?: calibreNumber.takeIf { calibre == null || calibre == collection.text })
        calibre != null -> BookSeries(calibre, calibreNumber)
        else -> null
    }
}

private class Meta(private val attributes: String, val text: String) {
    operator fun get(name: String): String? = Regex("""(?:^|\s)$name\s*=\s*(?:"([^"]*)"|'([^']*)')""").find(attributes)
        ?.let { xmlText(it.groupValues[1].ifEmpty { it.groupValues[2] }) }
}

private val META = Regex("""<(?:\w+:)?meta\b((?:[^>"']|"[^"]*"|'[^']*')*?)(?:/>|>(.*?)</(?:\w+:)?meta\s*>)""", RegexOption.DOT_MATCHES_ALL)
