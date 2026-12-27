package com.itexpert120.yomu.feature.contents

/**
 * A contents entry's title taken apart, as a printed contents page sets it: "Chapter 1: Crimson" is
 * the number 1 and the name Crimson; "Volume 1: Clown" is Clown, with "Volume 1" under it.
 */
data class ContentsTitle(val label: String?, val name: String)

private val NamedChapter = Regex("""^(?:chapter|chap\.?|ch\.?)\s*(\d{1,5})(?:\s*[:.\-–—]\s*|\s+)(\S.*)$""", RegexOption.IGNORE_CASE)

// Roman numerals only in capitals with a mark after them, or "Chapter I Was Born" would lose its I.
private val RomanChapter = Regex("""^(?:chapter|chap\.?|ch\.?)\s*((?-i:[IVXLCDM]{1,8}))\s*[:.\-–—]\s*(\S.*)$""", RegexOption.IGNORE_CASE)
private val NumberedChapter = Regex("""^(\d{1,5})\s*[.:)\-–—]\s*(\S.*)$""")
private val NamedVolume = Regex("""^((?:volume|vol\.?|part|book|arc|season)\s+(?:\d{1,5}|[a-z]+))\s*[:.\-–—]\s*(\S.*)$""", RegexOption.IGNORE_CASE)

fun volumeTitle(title: String): ContentsTitle {
    val match = NamedVolume.find(title.trim()) ?: return ContentsTitle(null, title)
    return ContentsTitle(match.groupValues[1], match.groupValues[2])
}

fun chapterTitle(title: String): ContentsTitle {
    val text = title.trim()
    val match = NamedChapter.find(text) ?: RomanChapter.find(text) ?: NumberedChapter.find(text) ?: return ContentsTitle(null, title)
    return ContentsTitle(match.groupValues[1], match.groupValues[2])
}

/**
 * Whether a book's chapters are set with their numbers in a column of their own: only when most of
 * them carry one, so a stray "3. Interlude" keeps its title whole.
 */
fun numbersInColumn(titles: List<String>): Boolean {
    if (titles.size < 2) return false
    return titles.count { chapterTitle(it).label != null } * 2 > titles.size
}
