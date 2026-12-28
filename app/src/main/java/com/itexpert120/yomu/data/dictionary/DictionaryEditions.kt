package com.itexpert120.yomu.data.dictionary

import java.util.Locale

/** One dictionary that can be downloaded: its [language] (ISO 639), and what the file must be. */
data class DictionaryEdition(val language: String, val bytes: Long, val sha256: String) {
    /** "French": language names are in English, like the rest of the app. */
    val name: String get() = Locale.forLanguageTag(language).getDisplayLanguage(Locale.ENGLISH)

    val url: String get() = "$RELEASE$language.ordict"

    private companion object {
        const val RELEASE = "https://github.com/itexpert120/yomu/releases/download/dictionaries-2026-12/"
    }
}

/** What `tools/dictionaries/build_dictionaries.py` printed for the files of that release. */
val DICTIONARY_EDITIONS: List<DictionaryEdition> = listOf(
    DictionaryEdition("en", 44_071_812, "42956d09dd80639ba70971edcf322a461f68423b9e9619ce41a51d2314587c08"),
    DictionaryEdition("fr", 8_306_781, "c560763a27f41483176ed89f5402ada909ad6588406147e1e16bd4761a54dc7a"),
    DictionaryEdition("de", 11_409_027, "615d5dd75392e1d16143a5cb7f49efea64fdd15ff3af748c34ada9cb4858317d"),
    DictionaryEdition("es", 16_347_904, "b2fd04ce343a4abee988eb3909ae700ab001b5a1e905983c355758f6b5213dc5"),
    DictionaryEdition("it", 12_610_809, "a8276afff736e92475e722b37d7e0f5dff7df325094879f3a28d3510f951eeae"),
    DictionaryEdition("pt", 11_312_968, "05080e0e88c5d4e6c17ba9516334fd1fff9fefa427c77ed0f976b5c8b56be00d"),
    DictionaryEdition("la", 18_041_085, "f881f6a022c5a401fabcdcf71426af6be283a255dc00f992a4d74eb4effe01de"),
    DictionaryEdition("ru", 13_663_936, "5ce5d766bae131b39735fd59954bdbc47faba2b097779744f4da4a6419daa36f"),
)
