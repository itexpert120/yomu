package com.itexpert120.yomu.data.reader

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** What was last searched for inside a book, newest first; kept on this device only. */
@Singleton
class RecentBookSearches @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("book_searches", Context.MODE_PRIVATE)
    private val _terms = MutableStateFlow(prefs.getString(KEY, null).orEmpty().split('\n').filter { it.isNotBlank() })
    val terms: StateFlow<List<String>> = _terms.asStateFlow()

    fun add(term: String) {
        val next = withRecent(_terms.value, term)
        if (next == _terms.value) return
        _terms.value = next
        prefs.edit().putString(KEY, next.joinToString("\n")).apply()
    }

    private companion object {
        const val KEY = "terms"
    }
}

/** [terms] with [term] first, once, whatever its case; at most [limit]. */
internal fun withRecent(terms: List<String>, term: String, limit: Int = 5): List<String> {
    val clean = term.replace('\n', ' ').trim()
    if (clean.isEmpty()) return terms
    return (listOf(clean) + terms.filterNot { it.equals(clean, ignoreCase = true) }).take(limit)
}
