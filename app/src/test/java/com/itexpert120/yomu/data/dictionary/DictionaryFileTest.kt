package com.itexpert120.yomu.data.dictionary

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Reads `sample.ordict`: some 700 German words, built by `tools/dictionaries/build_dictionaries.py`. */
class DictionaryFileTest {
    private val dictionary = DictionaryFile.open(File(checkNotNull(javaClass.getResource("/dictionary/sample.ordict")).toURI()))

    @After
    fun close() = dictionary.close()

    @Test
    fun aWordIsFoundWhateverItsCapitals() {
        val house = dictionary.find("haus").single { it.word == "Haus" }
        assertEquals("https://en.wiktionary.org/wiki/Haus", house.source?.url)
        val noun = house.entries.first { it.partOfSpeech == "noun" }
        assertTrue(noun.senses.first().definition, "house" in noun.senses.first().definition)
        assertTrue(noun.pronunciations.first().text.isNotBlank())
        assertTrue(noun.forms.any { it.word == "Häuser" })
    }

    @Test
    fun everyBlockCanBeReached() {
        val words = checkNotNull(javaClass.getResourceAsStream("/dictionary/sample-words.txt")).bufferedReader().readLines()
        assertTrue(words.size > 500)
        words.forEach { assertTrue(it, dictionary.find(it).isNotEmpty()) }
    }

    @Test
    fun aWordItDoesNotHaveIsNotFound() {
        listOf("", "a", "hausxyz", "zzzz", "ÿÿÿ", "haus\t", "\n").forEach { assertTrue(it, dictionary.find(it).isEmpty()) }
    }

    @Test
    fun capitalsTellWordsApart() {
        assertEquals("Liebe", Spelling.choose("Liebe", dictionary.find("Liebe"))?.word)
        // "ich liebe" is a form of a verb, to be followed.
        assertEquals("liebe", Spelling.choose("liebe", dictionary.find("liebe"))?.word)
    }

    @Test
    fun anInflectionIsFollowedToItsBaseWordWithoutAsking() = runBlocking {
        val asked = mutableListOf<String>()
        val repository = DictionaryRepository(
            findOffline = { word, _ -> dictionary.find(word) },
            findOnline = { word, _ ->
                asked += word
                DictionaryResult.NotFound
            },
        )
        val houses = repository.lookup("häuser", "de") as DictionaryResult.Found
        assertEquals("Haus", houses.response.word)
        assertEquals("häuser", houses.inflectionOf?.word)
        // A possessive is tried without its "'s" here too, before anything is sent.
        assertEquals("Haus", (repository.lookup("Haus's", "de") as DictionaryResult.Found).response.word)
        assertEquals(emptyList<String>(), asked)
        assertEquals(DictionaryResult.NotFound, repository.lookup("hausxyz", "de"))
        assertEquals(listOf("hausxyz"), asked)
    }
}
