package com.itexpert120.yomu.data.dictionary

import java.util.Locale

/**
 * Which of the words that differ only in their capitals a reader means: "Paris" is the city, not a
 * plural of "pari"; "Whales" at the start of a sentence is still "whales"; "PARIS" in a heading is Paris.
 */
internal object Spelling {
    /** The spellings [written] could stand for, the likeliest first. */
    fun of(written: String): List<String> {
        val lower = written.lowercase(Locale.ROOT)
        val heading = written.length > 1 && written == written.uppercase(Locale.ROOT)
        return listOfNotNull(written, lower.replaceFirstChar { it.titlecase(Locale.ROOT) }.takeIf { heading }, lower).distinct()
    }

    /**
     * One answer from [found], a response for each spelling. The word as written leads, then the one in
     * lower case; a surname or given name only when there is nothing else, as half the words that can
     * start a sentence are one. So does a capital only some people give a word ("(American football)
     * Will") while the word in lower case is an everyday one. The others follow it, unless it is an inflection, to be followed to its base.
     */
    fun choose(written: String, found: List<DictionaryResponse>): DictionaryResponse? {
        val spellings = found.filter { it.entries.isNotEmpty() }
        val likely = of(written).mapNotNull { spelling -> spellings.find { it.word == spelling }?.withoutPeople() }
        val everyday = likely.lastOrNull()?.takeIf { it.word == written.lowercase(Locale.ROOT) && !it.entries.all { entry -> entry.isInflection } }
        val lead = likely.firstOrNull()?.let { first -> everyday?.takeIf { first.entries.first().isLabelled } ?: first }
            ?: spellings.firstNotNullOfOrNull { it.withoutPeople() }
            ?: return spellings.firstOrNull()
        if (lead.entries.all { it.isInflection }) return lead
        val led = lead.entries.toSet()
        return lead.copy(entries = lead.entries + spellings.flatMap { it.entries }.filter { it !in led })
    }

    private fun DictionaryResponse.withoutPeople(): DictionaryResponse? = entries.filterNot { it.isPersonName }.takeIf { it.isNotEmpty() }?.let { copy(entries = it) }

    private val DictionaryEntry.isInflection: Boolean get() = senses.isNotEmpty() && senses.all { FORM_OF in it.tags }

    /** Wiktionary puts who says it, or where, in brackets before the meaning. */
    private val DictionaryEntry.isLabelled: Boolean get() = senses.firstOrNull()?.definition?.startsWith("(") == true

    /** Judged by its first sense: a surname often goes on to list the places named after it. */
    private val DictionaryEntry.isPersonName: Boolean
        get() = partOfSpeech == "name" && senses.firstOrNull()?.definition?.contains(PersonName) == true

    private val PersonName = Regex("""\b(surname|given name)\b""")
}
