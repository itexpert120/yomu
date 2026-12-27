package com.itexpert120.yomu.data.books

import android.content.Context
import android.graphics.BitmapFactory
import com.itexpert120.yomu.core.designsystem.CoverTone
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The colour each cover lends its book's surfaces ([CoverTone.seed]), remembered on the device by
 * the cover's file name (a changed cover is a new file). [warm] reads the whole library's ahead, so
 * a book opens in its colour; a cover not read yet costs one small decode on first use.
 */
@Singleton
class CoverTones @Inject constructor(@ApplicationContext context: Context) {
    private val prefs by lazy { context.getSharedPreferences("cover_tones_2", Context.MODE_PRIVATE) }
    private val known = ConcurrentHashMap<String, Int>()

    /** The cover's colour (ARGB), or null when it can't be read. */
    fun of(path: String?): Int? {
        path ?: return null
        val name = File(path).name
        known[name]?.let { return it }
        val seed = prefs.takeIf { it.contains(name) }?.getInt(name, 0) ?: read(path)?.also { prefs.edit().putInt(name, it).apply() }
        return seed?.also { known[name] = it }
    }

    /** Reads the colours of [paths] that aren't known yet, and forgets covers that are gone. */
    fun warm(paths: Collection<String>) {
        paths.forEach { of(it) }
        val kept = paths.mapTo(HashSet()) { File(it).name }
        val gone = prefs.all.keys - kept
        if (gone.isNotEmpty()) prefs.edit().apply { gone.forEach(::remove) }.apply()
    }

    private fun read(path: String): Int? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        val options = BitmapFactory.Options().apply { inSampleSize = (bounds.outWidth / SAMPLE_WIDTH).coerceAtLeast(1) }
        val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        bitmap.recycle()
        return CoverTone.seed(pixels)
    }

    private companion object {
        const val SAMPLE_WIDTH = 48
    }
}
