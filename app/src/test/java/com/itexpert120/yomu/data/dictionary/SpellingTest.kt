package com.itexpert120.yomu.data.dictionary

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Collections

class SpellingTest {
    private val words = listOf(
        word("Paris", entry("name", "The capital and largest city of France."), entry("name", "An English surname.")),
        word("paris", form("pari")),
        word("pari", entry("noun", "A sprite.")),
        word("Whales", entry("name", "A surname. A village in Kent.")),
        word("whales", form("whale")),
        word("whale", entry("noun", "A large sea mammal.")),
        word("March", entry("name", "The third month.")),
        word("march", entry("noun", "A formal way of walking.")),
        word("Rose", entry("noun", "(Ireland) A contestant."), entry("name", "A female given name.")),
        word("Liebe", entry("noun", "(uncountable) love")),
        word("liebe", form("lieb")),
        word("rose", entry("noun", "A flower."), form("rise")),
        word("Pole", entry("noun", "A person from Poland.")),
        word("Poles", form("Pole")),
        word("poles", form("pole")),
        word("pole", entry("noun", "A long stick.")),
        word("Dantes", entry("name", "A surname.")),
        word("Haus", entry("noun", "house")),
        word("NATO", entry("name", "The alliance.")),
    ).associateBy { it.word }

    private val asked = Collections.synchronizedList(mutableListOf<String>())
    private val online = DictionaryRepository({ _, _ -> emptyList() }) { word, _ ->
        asked += word
        words[word]?.let { DictionaryResult.Found(it) } ?: DictionaryResult.NotFound
    }
    private val offline = DictionaryRepository({ word, _ -> words.values.filter { it.word.equals(word, ignoreCase = true) } }) { word, _ -> error("asked for $word") }

    @Test
    fun aNameIsNotTheWordWithItsLetters() {
        assertFinds("Paris", "Paris")
        assertFinds("PARIS", "Paris")
        assertFinds("paris", "pari")
        assertFinds("Paris's", "Paris")
        assertFinds("NATO", "NATO")
        assertFinds("Dantes", "Dantes")
    }

    @Test
    fun aWordThatStartsASentenceIsStillThatWord() {
        assertFinds("Whales", "whale")
        assertFinds("WHALES", "whale")
        assertFinds("Rose", "rose")
        assertFinds("Haus", "Haus")
        assertFinds("Liebe", "Liebe")
    }

    @Test
    fun anInflectionWithACapitalIsFollowedToItsOwnBase() {
        assertFinds("Poles", "Pole")
        assertFinds("poles", "pole")
    }

    @Test
    fun theOtherSpellingComesAfterTheOneWritten() = runBlocking {
        val month = offline.lookup("March") as DictionaryResult.Found
        assertEquals(listOf("The third month.", "A formal way of walking."), month.response.entries.map { it.senses.first().definition })
    }

    @Test
    fun aWordInLowerCaseIsAskedForOnce() = runBlocking {
        online.lookup("march")
        assertEquals(listOf("march"), asked)
    }

    private fun assertFinds(written: String, expected: String) = runBlocking {
        assertEquals("$written online", expected, (online.lookup(written) as DictionaryResult.Found).response.word)
        assertEquals("$written offline", expected, (offline.lookup(written) as DictionaryResult.Found).response.word)
    }

    private fun word(word: String, vararg entries: DictionaryEntry) = DictionaryResponse(word, entries.toList())

    private fun entry(part: String, definition: String) = DictionaryEntry(partOfSpeech = part, senses = listOf(DictionarySense(definition)))

    private fun form(base: String) = DictionaryEntry(partOfSpeech = "noun", senses = listOf(DictionarySense("form of $base", tags = listOf(FORM_OF))))
}
