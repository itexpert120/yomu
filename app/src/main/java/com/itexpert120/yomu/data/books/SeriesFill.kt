package com.itexpert120.yomu.data.books

import android.content.Context
import androidx.room.withTransaction
import com.itexpert120.yomu.app.di.ApplicationScope
import com.itexpert120.yomu.core.database.BookDao
import com.itexpert120.yomu.core.database.YomuDatabase
import com.itexpert120.yomu.data.reader.readOpfNames
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads the series of books imported before the app kept it, once, from their stored files. It
 * waits until the launch is long over, reads only each book's package document, and writes
 * everything in one go so the library updates once. A series set or cleared by hand stays.
 */
@Singleton
class SeriesFill @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: YomuDatabase,
    private val dao: BookDao,
    @ApplicationScope private val scope: CoroutineScope,
) {
    fun start() {
        scope.launch {
            delay(AFTER_LAUNCH_MILLIS)
            val prefs = context.getSharedPreferences("series_fill", Context.MODE_PRIVATE)
            if (prefs.getBoolean(DONE, false)) return@launch
            // A failure leaves it for the next launch.
            runCatching { fill() }.onSuccess { prefs.edit().putBoolean(DONE, true).apply() }
        }
    }

    internal suspend fun fill() {
        val found = dao.booksWithoutSeries().mapNotNull { book ->
            readOpfNames(File(book.storagePath))?.series?.let { book.id to it }
        }
        if (found.isEmpty()) return
        database.withTransaction {
            found.forEach { (id, series) -> dao.fillSeries(id, series.name, series.number) }
        }
    }

    private companion object {
        const val AFTER_LAUNCH_MILLIS = 8_000L
        const val DONE = "done"
    }
}
