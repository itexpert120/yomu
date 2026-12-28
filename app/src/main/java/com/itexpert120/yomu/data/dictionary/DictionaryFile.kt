package com.itexpert120.yomu.data.dictionary

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.Closeable
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.text.Normalizer
import java.util.Locale
import java.util.zip.Inflater

/**
 * One downloaded dictionary, read in place: a look-up unpacks the one 64 KB block its word can be in.
 * The format is described where it is written, `tools/dictionaries/build_dictionaries.py`.
 */
internal class DictionaryFile private constructor(
    private val file: RandomAccessFile,
    private val firstKeys: List<String>,
    private val offsets: LongArray,
    private val packedSizes: IntArray,
    private val sizes: IntArray,
) : Closeable {

    /** Everything under [word], whatever its capitals; null when it has no entry. */
    fun find(word: String): DictionaryResponse? {
        val key = fold(word)
        val found = firstKeys.binarySearch(key)
        val block = if (found >= 0) found else -found - 2
        if (block < 0) return null
        val text = String(read(offsets[block], packedSizes[block], sizes[block]), Charsets.UTF_8)
        val start = text.indexOf("\n$key\t")
        if (start < 0) return null
        val json = text.substring(start + key.length + 2, text.indexOf('\n', start + 1).takeIf { it >= 0 } ?: text.length)
        val entries = inOrder(Normalizer.normalize(word, Normalizer.Form.NFC), Format.decodeFromString<List<PackedEntry>>(json))
        val headword = entries.first().word
        return DictionaryResponse(
            word = headword,
            entries = entries.map { it.toEntry() },
            source = DictionarySource(url = "https://en.wiktionary.org/wiki/${headword.replace(' ', '_')}", license = License),
        )
    }

    override fun close() = file.close()

    private fun read(offset: Long, packedSize: Int, size: Int): ByteArray {
        val packed = ByteBuffer.allocate(packedSize)
        while (packed.hasRemaining()) {
            // Reads at a position, so look-ups at the same time don't move each other's place.
            if (file.channel.read(packed, offset + packed.position()) < 0) throw IOException("The dictionary ends early")
        }
        return unpack(packed.array(), size)
    }

    companion object {
        private val Magic = "ORDICT1\n".toByteArray()
        private const val HEADER_BYTES = 20
        private val Format = Json { ignoreUnknownKeys = true }
        private val License = DictionaryLicense("CC BY-SA 4.0", "https://creativecommons.org/licenses/by-sa/4.0/")

        /** Opens [file], reading only its index. Throws when it isn't a dictionary. */
        fun open(file: File): DictionaryFile {
            val source = RandomAccessFile(file, "r")
            try {
                val magic = ByteArray(Magic.size).also(source::readFully)
                if (!magic.contentEquals(Magic)) throw IOException("Not a dictionary")
                val count = source.readInt()
                val packed = ByteArray(source.readInt())
                val indexSize = source.readInt()
                source.readFully(packed)
                val index = DataInputStream(unpack(packed, indexSize).inputStream())
                val keys = ArrayList<String>(count)
                val offsets = LongArray(count)
                val packedSizes = IntArray(count)
                val sizes = IntArray(count)
                var offset = HEADER_BYTES + packed.size.toLong()
                repeat(count) { block ->
                    packedSizes[block] = index.readInt()
                    sizes[block] = index.readInt()
                    keys += String(ByteArray(index.readInt()).also(index::readFully), Charsets.UTF_8)
                    offsets[block] = offset
                    offset += packedSizes[block]
                }
                return DictionaryFile(source, keys, offsets, packedSizes, sizes)
            } catch (failure: Exception) {
                source.close()
                throw failure
            }
        }

        private fun unpack(packed: ByteArray, size: Int): ByteArray {
            val inflater = Inflater()
            try {
                inflater.setInput(packed)
                val data = ByteArray(size)
                var filled = 0
                while (filled < size) {
                    val read = inflater.inflate(data, filled, size - filled)
                    if (read == 0) throw IOException("The dictionary is damaged")
                    filled += read
                }
                return data
            } finally {
                inflater.end()
            }
        }

        /** The key a word is filed under; the build script folds the same way. */
        internal fun fold(word: String): String = Normalizer.normalize(word, Normalizer.Form.NFC).replace('’', '\'').lowercase(Locale.ROOT)

        /**
         * The word as asked for comes first, then the same letters with other capitals: a look-up has
         * lost them, so "march" is also March. A word that is only an inflection ("liebe") gives way to
         * a real one ("Liebe"), but not to a name, and otherwise stands alone, to be followed to its base.
         */
        private fun inOrder(word: String, entries: List<PackedEntry>): List<PackedEntry> {
            val (exact, others) = entries.partition { it.word == word }
            if (exact.any { !it.isInflection }) return exact + others
            val real = others.filter { !it.isInflection && it.partOfSpeech != "name" }
            return if (exact.isEmpty() || real.isNotEmpty()) real + exact + (others - real.toSet()) else exact
        }
    }
}

@Serializable
private class PackedEntry(
    @SerialName("w") val word: String,
    @SerialName("p") val partOfSpeech: String = "",
    @SerialName("s") val senses: List<PackedSense> = emptyList(),
    @SerialName("i") val sounds: List<PackedSound> = emptyList(),
    @SerialName("f") val forms: List<String> = emptyList(),
    @SerialName("y") val synonyms: List<String> = emptyList(),
    @SerialName("a") val antonyms: List<String> = emptyList(),
) {
    val isInflection: Boolean get() = senses.all { FORM_OF in it.tags }

    fun toEntry() = DictionaryEntry(
        partOfSpeech = partOfSpeech,
        pronunciations = sounds.map { DictionaryPronunciation(type = "ipa", text = it.ipa, tags = it.tags) },
        forms = forms.map { DictionaryForm(it) },
        senses = senses.map { it.toSense() },
        synonyms = synonyms,
        antonyms = antonyms,
    )
}

@Serializable
private class PackedSense(
    @SerialName("d") val definition: String,
    @SerialName("t") val tags: List<String> = emptyList(),
    @SerialName("x") val example: String? = null,
    @SerialName("o") val formOf: String? = null,
    @SerialName("s") val subsenses: List<PackedSense> = emptyList(),
) {
    fun toSense(): DictionarySense = DictionarySense(
        definition = definition,
        tags = tags,
        examples = listOfNotNull(example),
        subsenses = subsenses.map { it.toSense() },
        formOf = formOf,
    )
}

@Serializable
private class PackedSound(@SerialName("i") val ipa: String, @SerialName("t") val tags: List<String> = emptyList())
