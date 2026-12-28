package com.itexpert120.yomu.data.dictionary

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Looks up word definitions: in the language's downloaded dictionary when there is one
 * ([OfflineDictionaries]), and online ([OnlineDictionary]) only for what that doesn't have.
 */
@Singleton
class DictionaryRepository internal constructor(
    private val findOffline: suspend (word: String, language: String) -> List<DictionaryResponse>,
    private val findOnline: suspend (word: String, language: String) -> DictionaryResult,
) {
    @Inject
    constructor(offline: OfflineDictionaries) : this(offline::find, OnlineDictionary::find)

    /**
     * Looks up [word], with the capitals it was written with, in [language] (ISO 639 code). When the word is only an inflection (e.g.
     * "muttered" → "simple past … of mutter"), the base word's entry is returned instead, with the
     * inflection kept as [DictionaryResult.Found.inflectionOf] context.
     */
    suspend fun lookup(word: String, language: String = "en"): DictionaryResult {
        // Possessives ("Dantès's") have no entries of their own; the word without the "'s" is next.
        val bare = (LookupTerm.of(word) as? LookupTerm.Word)?.withoutPossessive
        val direct = find(listOfNotNull(word.trim(), bare), language)
        val found = direct as? DictionaryResult.Found ?: return direct
        val (lemma, note) = found.response.inflectionTarget() ?: return direct
        val partOfSpeech = found.response.entries.firstOrNull()?.partOfSpeech.orEmpty()
        if (lemma.equals(word.trim(), ignoreCase = true)) return direct
        val base = find(listOf(lemma), language) as? DictionaryResult.Found ?: return direct
        return base.copy(inflectionOf = InflectionNote(word = word.trim(), description = note, partOfSpeech = partOfSpeech))
    }

    /** The first of [words] with an entry: all of them on the device before any is sent anywhere. */
    private suspend fun find(words: List<String>, language: String): DictionaryResult {
        words.forEach { word -> Spelling.choose(word, findOffline(word, language))?.let { return DictionaryResult.Found(it) } }
        for (word in words) {
            // Online every spelling is an entry of its own, to be asked for by itself.
            val results = coroutineScope { Spelling.of(word).map { async { findOnline(it, language) } }.awaitAll() }
            Spelling.choose(word, results.filterIsInstance<DictionaryResult.Found>().map { it.response })?.let { return DictionaryResult.Found(it) }
            if (DictionaryResult.Error in results) return DictionaryResult.Error
        }
        return DictionaryResult.NotFound
    }

    /**
     * When every sense is a Wiktionary "form of" sense, returns the base word they all point at and
     * the description without the trailing "of <base>" (e.g. "simple past and past participle").
     */
    private fun DictionaryResponse.inflectionTarget(): Pair<String, String>? {
        val senses = entries.flatMap { it.senses }
        if (senses.isEmpty() || senses.any { FORM_OF !in it.tags }) return null
        val definition = senses.first().definition.trim().trimEnd('.')
        // "comparative form of scary: more scary" → "scary": the base word is the first word after
        // the last " of ", whatever explanation follows it.
        val target = senses.first().formOf ?: BaseWord.find(definition.substringAfterLast(" of ", "").trim())?.value.orEmpty()
        if (target.isEmpty()) return null
        // "inflection of lieben:" lists what it can be under it; a single one says more than "inflection".
        val description = senses.first().subsenses.singleOrNull()?.definition ?: definition.substringBeforeLast(" of ")
        return target to description.trim()
    }

    private companion object {
        val BaseWord = Regex("""^[\p{L}\p{M}'’-]+""")
    }
}
