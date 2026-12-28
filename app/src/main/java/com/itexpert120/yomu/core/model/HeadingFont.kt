package com.itexpert120.yomu.core.model

/** The faces the app's own titles can be set in; everything you operate stays in Instrument Sans. */
enum class HeadingFont(val displayName: String) {
    Lora("Lora"),
    Literata("Literata"),
    Garamond("Garamond"),
    Bitter("Bitter"),
    Cardo("Cardo"),
    ;

    companion object {
        fun fromStoredName(name: String?): HeadingFont = entries.firstOrNull { it.name == name } ?: Lora
    }
}
