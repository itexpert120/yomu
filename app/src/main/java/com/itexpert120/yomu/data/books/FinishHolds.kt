package com.itexpert120.yomu.data.books

import android.content.Context
import com.itexpert120.yomu.core.model.BookId
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Books whose finish was taken back (Undo on "Book finished"): reading never finishes them again,
 * only marking them finished by hand does, which ends the hold. Kept on this device only.
 */
@Singleton
class FinishHolds @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("finish_holds", Context.MODE_PRIVATE)

    fun isHeld(book: BookId): Boolean = prefs.contains(book.value)

    fun hold(book: BookId) = prefs.edit().putBoolean(book.value, true).apply()

    fun release(books: Collection<BookId>) {
        val held = books.filter(::isHeld)
        if (held.isNotEmpty()) prefs.edit().apply { held.forEach { remove(it.value) } }.apply()
    }
}
