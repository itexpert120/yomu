package com.itexpert120.yomu.core.model

import java.math.BigDecimal

/** The series a book belongs to, and which one of it this is (numbers can be decimals: 1.5). */
data class BookSeries(val name: String, val number: Double? = null) {
    /** "Harbour Tales, book 2". */
    val label: String get() = if (number == null) name else "$name, book ${numberText(number)}"

    companion object {
        /** 2.0 as "2", 1.5 as "1.5". */
        fun numberText(number: Double): String = BigDecimal.valueOf(number).stripTrailingZeros().toPlainString()

        /** A typed or stored volume number, with either decimal mark and any script's digits; null if it isn't one. */
        fun parseNumber(text: String): Double? = text.trim()
            .map { char ->
                when {
                    char.isDigit() -> '0' + Character.digit(char, 10)
                    char == ',' || char == '٫' -> '.'
                    else -> char
                }
            }
            .joinToString("")
            .takeIf { NUMBER.matches(it) }
            ?.toDoubleOrNull()

        private val NUMBER = Regex("""\d{1,9}(\.\d{0,4})?|\.\d{1,4}""")
    }
}
