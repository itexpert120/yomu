package com.itexpert120.yomu.core.model

import java.util.Locale

/**
 * What sets a language whose letters the Latin reading fonts don't draw. The page picks it by itself,
 * by script and language (yomu-reader.js), and a font the reader chose goes before it. Some come with
 * the app ([asset]); the others are offered from Google Fonts when a book needs one ([downloadKb]),
 * and the device's own serif stands in until then. [languages] are lower-case BCP-47 prefixes.
 */
enum class ScriptFont(val displayName: String, val languages: List<String>, val asset: String? = null, val downloadKb: Int = 0) {
    Nastaliq("Noto Nastaliq Urdu", listOf("ur", "ks", "pnb"), asset = "NotoNastaliqUrdu"),
    Naskh("Noto Naskh Arabic", listOf("ar", "fa", "ps", "sd", "ug", "ckb"), asset = "NotoNaskhArabic"),
    Hebrew("Frank Ruhl Libre", listOf("he", "yi"), asset = "FrankRuhlLibre"),
    Devanagari("Noto Serif Devanagari", listOf("hi", "mr", "ne", "sa"), asset = "NotoSerifDevanagari"),
    Japanese("Noto Serif JP", listOf("ja"), downloadKb = 8006),
    Korean("Noto Serif KR", listOf("ko"), downloadKb = 14059),
    ChineseSimplified("Noto Serif SC", listOf("zh"), downloadKb = 14785),
    ChineseTraditional("Noto Serif TC", listOf("zh-hant", "zh-tw", "zh-hk", "zh-mo", "yue"), downloadKb = 9935),
    Thai("Noto Serif Thai", listOf("th"), downloadKb = 60),
    Bengali("Noto Serif Bengali", listOf("bn", "as"), downloadKb = 245),
    Tamil("Noto Serif Tamil", listOf("ta"), downloadKb = 89),
    Telugu("Noto Serif Telugu", listOf("te"), downloadKb = 242),
    Kannada("Noto Serif Kannada", listOf("kn"), downloadKb = 171),
    Malayalam("Noto Serif Malayalam", listOf("ml"), downloadKb = 104),
    Gujarati("Noto Serif Gujarati", listOf("gu"), downloadKb = 141),
    Gurmukhi("Noto Serif Gurmukhi", listOf("pa"), downloadKb = 66),
    Sinhala("Noto Serif Sinhala", listOf("si"), downloadKb = 243),
    Lao("Noto Serif Lao", listOf("lo"), downloadKb = 62),
    Khmer("Noto Serif Khmer", listOf("km"), downloadKb = 140),
    Myanmar("Noto Serif Myanmar", listOf("my"), downloadKb = 258),
    Georgian("Noto Serif Georgian", listOf("ka"), downloadKb = 77),
    Armenian("Noto Serif Armenian", listOf("hy"), downloadKb = 54),
    Ethiopic("Noto Serif Ethiopic", listOf("am", "ti"), downloadKb = 303),
    ;

    /** "8 MB". */
    val downloadSize: String get() = if (downloadKb >= 1000) "${(downloadKb + 500) / 1000} MB" else "$downloadKb KB"

    companion object {
        /** The font for a book in [language] (a BCP-47 tag); null when the reading fonts draw it. */
        fun of(language: String?): ScriptFont? {
            val tag = normal(language) ?: return null
            return entries.flatMap { font -> font.languages.map { it to font } }
                .filter { (prefix, _) -> tag == prefix || tag.startsWith("$prefix-") }
                .maxByOrNull { (prefix, _) -> prefix.length }
                ?.second
        }

        /** "Urdu" for "ur-PK". */
        fun languageName(language: String?): String? = normal(language)?.substringBefore('-')
            ?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH) }?.takeIf { it.isNotBlank() }

        // Old books still say "iw" for Hebrew and "ji" for Yiddish.
        private fun normal(language: String?): String? {
            val tag = language?.trim()?.replace('_', '-')?.lowercase(Locale.ROOT)?.ifEmpty { null } ?: return null
            return when (tag.substringBefore('-')) {
                "iw" -> "he"
                "ji" -> "yi"
                else -> tag
            }
        }
    }
}
