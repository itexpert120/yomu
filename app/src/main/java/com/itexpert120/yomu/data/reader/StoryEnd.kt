package com.itexpert120.yomu.data.reader

import com.itexpert120.yomu.core.reader.ReaderTocItem
import com.itexpert120.yomu.reader.epub.EpubBook
import java.util.Locale

/** A place in the reading order: [progression] (0..1) of the way through resource [resourceIndex]. */
internal data class StoryPlace(val resourceIndex: Int, val progression: Double)

/** One labelled stretch of a book, running until the next: a contents entry, or a file the book gives a type. */
internal data class StorySection(
    val resourceIndex: Int,
    val start: Double = 0.0,
    val title: String? = null,
    /** What the book itself calls it: `epub:type`, landmark and guide types. */
    val types: Set<String> = emptySet(),
    /** Part of something that is itself back matter (a chapter of a preview, a part of the notes). */
    val insideBackMatter: Boolean = false,
    /** Outside the linear reading order: only ever reached by a link. */
    val linear: Boolean = true,
)

/**
 * Where the story is over and the back matter (acknowledgements, notes, an index, a preview of
 * another book) begins, or null when the book doesn't make that clear. [sections] are in reading
 * order; [resourceSizes] are the sizes of the reading order's files.
 *
 * It is the start of the unbroken run of back matter at the book's end. The book's own types decide
 * first, then well-known titles; a section that is neither is story, so an unusual title at the very
 * end means no answer rather than a guess.
 */
internal fun backMatterStart(sections: List<StorySection>, resourceSizes: List<Int>): StoryPlace? {
    if (sections.isEmpty()) return null
    val back = BooleanArray(sections.size) { sections[it].isBackMatter }
    // A preview's own chapters come after its heading in a flat contents list. Only when they start
    // over from the first one, after half the book: "Excerpt from …" can also name a chapter.
    val sizeBefore = resourceSizes.runningFold(0L) { sum, size -> sum + size }
    sections.indices.firstOrNull { i ->
        val section = sections[i]
        PREVIEW.matches(titleKey(section.title)) &&
            sections.getOrNull(i + 1)?.let { FIRST_CHAPTER.containsMatchIn(titleKey(it.title)) } == true &&
            sizeBefore.getOrElse(section.resourceIndex) { 0L } * 2 >= sizeBefore.last() &&
            (0 until i).any { !back[it] }
    }?.let { preview -> back.fill(true, preview) }

    val first = back.lastIndexOf(false) + 1
    val place = sections.getOrNull(first)?.let { StoryPlace(it.resourceIndex, it.start) } ?: return null
    // Back matter from the first page on: that isn't a story with an end.
    return place.takeIf { it.resourceIndex > 0 || it.progression > 0.0 }
}

private val StorySection.isBackMatter: Boolean
    get() {
        val title = titleKey(title)
        return when {
            insideBackMatter || !linear -> true
            types.any { it in STORY_TYPES } || STORY_TITLE.containsMatchIn(title) -> false
            types.any { it in BACK_TYPES } -> true
            else -> title.isNotEmpty() && BACK_TITLE.matches(title)
        }
    }

/** Reads the labels [backMatterStart] goes by out of the EPUB. [indexOf] finds a contents entry's file in the reading order. */
internal fun EpubBook.backMatterStart(toc: List<ReaderTocItem>, resourceSizes: List<Int>, indexOf: (String) -> Int): StoryPlace? {
    val indexByPath = HashMap<String, Int>()
    spine.forEach { indexByPath.putIfAbsent(it.path, it.index) }
    // Files' own types, for the tail only: back matter is there, and a book can have 1,500 files.
    val heads = spine.takeLast(TYPED_TAIL).associate { it.index to headTypes(runCatching { readHead(it.path) }.getOrDefault("")) }
    val named = landmarks.mapNotNull { mark -> indexByPath[mark.path]?.let { Triple(it, mark.fragment, mark.types) } }

    fun types(index: Int, start: Double, fragment: String?): Set<String> = buildSet {
        val head = heads[index]
        head?.body?.let(::addAll)
        if (start <= 0.0) head?.section?.let(::addAll)
        named.forEach { (at, target, types) -> if (at == index && (target == fragment || (target == null && start <= 0.0))) addAll(types) }
    }

    val sections = ArrayList<StorySection>()
    // Depth of the back-matter entry the ones below it belong to.
    var backDepth: Int? = null
    for (item in toc) {
        val index = indexOf(item.resourceHref).takeIf { it >= 0 } ?: continue
        backDepth = backDepth?.takeIf { item.depth > it }
        val start = item.startProgression ?: 0.0
        val section = StorySection(
            resourceIndex = index,
            start = start,
            title = item.title,
            types = types(index, start, item.id.substringAfter('#', "").ifEmpty { null }),
            insideBackMatter = backDepth != null,
            linear = spine[index].linear,
        )
        if (backDepth == null && (section.isBackMatter || PREVIEW.matches(titleKey(item.title)))) backDepth = item.depth
        sections += section
    }
    // Files the contents don't list belong to the entry before them, unless the book says what they are.
    val listed = sections.mapTo(HashSet()) { it.resourceIndex }
    (heads.keys + named.filter { it.second == null }.map { it.first }).distinct().filter { it !in listed }.forEach { index ->
        val types = types(index, 0.0, null)
        if (types.any { it in BACK_TYPES || it in STORY_TYPES }) sections += StorySection(index, types = types, linear = spine[index].linear)
    }
    if (sections.none { it.resourceIndex == 0 && it.start <= 0.0 }) sections += StorySection(0)
    return backMatterStart(sections.sortedWith(compareBy({ it.resourceIndex }, { it.start })), resourceSizes)
}

private class HeadTypes(val body: Set<String>, val section: Set<String>)

/** The `epub:type`s of a chapter file's body and of the elements it opens with, before any text. */
private fun headTypes(head: String): HeadTypes {
    val body = BODY.find(head) ?: return HeadTypes(emptySet(), emptySet())
    val opening = OPENING.matchAt(head, body.range.last + 1)?.value.orEmpty()
    return HeadTypes(epubTypes(body.value), epubTypes(opening))
}

private fun epubTypes(markup: String): Set<String> = EPUB_TYPE.findAll(markup).flatMap { it.groupValues[1].lowercase(Locale.ROOT).split(' ', '\n', '\t') }.filter { it.isNotEmpty() }.toSet()

private const val TYPED_TAIL = 40
private val BODY = Regex("""<body\b[^>]*>""", RegexOption.IGNORE_CASE)
private val OPENING = Regex("""(?:\s|<!--.*?-->|<(?:section|div|article|main|aside|nav)\b[^>]*>)*""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val EPUB_TYPE = Regex("""epub:type\s*=\s*["']([^"']*)["']""")

/** A title as the patterns below read it: lower case, plain apostrophes and spaces, no punctuation round it. */
private fun titleKey(title: String?): String = title.orEmpty()
    .lowercase(Locale.ROOT)
    .replace('’', '\'').replace('‘', '\'')
    .replace(Regex("""\s+"""), " ")
    .trim(' ', '.', ':', ';', '*', '-', '–', '—', '[', ']', '(', ')')

// Decisive, whatever else a file is called: publishers put epilogues under `backmatter` too.
private val STORY_TYPES = setOf("epilogue", "conclusion", "prologue")

private val BACK_TYPES = setOf(
    "backmatter", "acknowledgments", "acknowledgements", "afterword", "appendix", "bibliography", "colophon", "contributors",
    "copyright", "copyright-page", "credits", "endnotes", "errata", "footnotes", "glossary", "imprint", "index", "loa", "loi",
    "lot", "lov", "notes", "other-credits", "rearnotes", "toc",
)

private val STORY_TITLE = Regex("""\b(epilog(ue)?|épilogue|epílogo|epilogo|эпилог)\b|エピローグ|尾声|에필로그""")

private val PREVIEW = Regex(
    """(a |an )?((sneak |special |bonus |exclusive )?(preview|peek|excerpt|extract|teaser)( chapters?)?)( (of|from|at|for)\b.*|\s*:.*)?|(a )?sneak peek.*|read on for .*|keep reading for .*|leseprobe.*|extrait de .*""",
)

private val FIRST_CHAPTER = Regex("""^(prologue\b|(chapter |part )?(1|one|i)\b)""")

/**
 * Titles that name back matter wherever they are used. An afterword is not part of the story; a
 * conclusion, a postscript or an extra chapter may be, so those aren't here.
 */
private val BACK_TITLE = Regex(
    listOf(
        PREVIEW.pattern,
        """(the )?acknowledge?ments?\b.*""",
        """(the )?after ?word\b.*""",
        """(translator|author|editor|publisher|illustrator)'?s'? (afterword|notes?|acknowledge?ments?)""",
        """(historical|author|translator|editor|transcriber)'?s? notes?""",
        """(a )?notes? (from|by) the (author|translator|editor|publisher)""",
        """(a )?note on (the )?(type|text|translation|sources|author).*""",
        """((end|foot|chapter|source) ?)?notes""",
        """(general |subject |name )?index( of .*)?""",
        """(selected |select |annotated )?bibliography|works cited|references|sources|(further|suggested|recommended) reading""",
        """glossary( of .*)?""",
        """appendix\b.*|appendices""",
        """about the (author|publisher|translator|illustrator|editor|narrator|contributor|type|typeface)s?\b.*|about this (e-?)?book|(meet|connect with) the author""",
        """(also|other (books|titles|works|novels)|more( books)?|books|(other )?titles) (by|from) .*|by the same author|also (available|in the series)|other books in .*""",
        """(\w+ )?newsletter( sign-?up)?|(join|stay) (our|in touch|up to date)\b.*""",
        """(reading group|reader's|readers|book club|discussion) (guide|questions?|kit)|(discussion )?questions (for discussion|and topics.*)""",
        """(an? )?(interview|conversation|q ?& ?a) with (the author|.* author)""",
        """((illustration|photo(graph)?|image|picture|text|art|cover) )?(credits?|permissions)|permissions""",
        """copyright\b.*|colophon|imprint|legal notice|disclaimer|(back|rear) cover|advertisements?|adcard|landmarks""",
        """((international|critical|advance) )?(praise|acclaim) for .*""",
        """thank you for (reading|buying|downloading)\b.*""",
        """(table of )?contents|list of (illustrations|figures|maps|tables|works)""",
        """.*\bproject gutenberg\b.*licen[sc]e.*""",
        // German, French, Spanish, Italian, Portuguese, Dutch, Russian.
        """danksagung|nachwort.*|anmerkungen|glossar|(über|zu) (den autor|die autorin|die autoren)|impressum|anhang|register|literaturverzeichnis|personenregister""",
        """remerciements|postface|notes de (l'auteur|fin|bas de page)|note (de l'auteur|du traducteur)|à propos de l'auteur|du même auteur|annexes?|glossaire|bibliographie|table des matières""",
        """agradecimientos|notas( del? .*)?|nota del? (autor|autora|traductor|traductora)|(sobre|acerca de) (el autor|la autora)|índice( .*)?|glosario|bibliografía|apéndices?|créditos""",
        """ringraziamenti|postfazione|note|nota dell'autore|nota dell'autrice|l'autore|l'autrice|indice( .*)?|glossario|bibliografia|appendici|appendice""",
        """agradecimentos|posfácio|notas|sobre (o autor|a autora)|glossário|apêndice|créditos""",
        """dankwoord|nawoord|over de (auteur|schrijver|schrijfster)|noten|verantwoording""",
        """благодарности|примечания|послесловие|об авторе|указатель|приложени[ея]|словарь|содержание""",
        // Arabic, Japanese, Chinese, Korean.
        """شكر وتقدير|الهوامش|هوامش|الفهرس|فهرس|عن المؤلف|عن الكاتب|نبذة عن المؤلف|ملحق|الملاحق|المراجع|المصادر""",
        """(訳者|著者|作者|文庫版|単行本版)?(あとがき|後書き)|解説|注釈?|註釈?|索引|奥付|著者紹介|著者略歴|参考文献|謝辞|目次""",
        """后记|後記|致谢|致謝|注释|註釋|索引|附录|附錄|作者简介|作者簡介|关于作者|關於作者|版权(页|信息)?|版權頁?|参考文献|參考文獻|译后记|譯後記|目录|目錄""",
        """작가의 말|감사의 말|옮긴이의 말|역자 후기|후기|부록|주석|찾아보기|색인|참고문헌|저자 소개|판권""",
    ).joinToString("|") { "(?:$it)" },
)
