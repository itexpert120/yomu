package com.itexpert120.yomu.data.reader.readium

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.itexpert120.yomu.core.reader.ReaderPublicationCache
import com.itexpert120.yomu.core.reader.ReaderTocItem
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * What the parser derives from a book, pinned: read marks, progress and synced records are stored
 * under these ids, hrefs and sizes, so a changed golden file is lost reading data, not a test to
 * update. The files were recorded from the app while Readium still drew its books too.
 *
 * To record a new book: `-e record true` writes what the parser says to the app's external files.
 * With `-e books <dir>`, every EPUB in that folder is recorded as well (for comparing two builds).
 */
@RunWith(AndroidJUnit4::class)
class EpubParserGoldenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()
    private val parser = ReadiumEpubParser(app)

    @Test fun parsedBooksKeepTheirIdsHrefsAndSizes() {
        val record = arguments.getString("record") == "true"
        EpubFixtures.all.forEach { (name, files) ->
            val book = EpubFixtures.write(files(), File(app.cacheDir, "$name.epub"))
            val actual = describe(book)
            book.delete()
            if (record) {
                recordings().resolve("$name.json").writeText(actual)
            } else {
                val expected = instrumentation.context.assets.open("parser/$name.json").use { it.readBytes().decodeToString() }
                assertEquals(name, expected.replace("\r\n", "\n").trim(), actual)
            }
        }
        arguments.getString("books")?.let { folder ->
            File(folder).listFiles { file -> file.extension == "epub" }.orEmpty().forEach { book ->
                recordings().resolve("${book.nameWithoutExtension}.json").writeText(describe(book))
            }
        }
    }

    private fun recordings() = File(app.getExternalFilesDir(null), "parser").apply { mkdirs() }

    private fun describe(book: File): String = runBlocking {
        val metadata = parser.extract(book)
        JSONObject()
            .put(
                "metadata",
                metadata?.let {
                    JSONObject()
                        .put("title", it.title ?: JSONObject.NULL)
                        .put("author", it.author ?: JSONObject.NULL)
                        .put("description", it.description ?: JSONObject.NULL)
                        .put("language", it.language ?: JSONObject.NULL)
                        .put("publisher", it.publisher ?: JSONObject.NULL)
                        .put("cover", it.cover?.let { cover -> "${cover.width}x${cover.height}" } ?: JSONObject.NULL)
                } ?: JSONObject.NULL,
            )
            .put("import", cache(metadata?.publicationCache))
            .put("open", cache(parser.publicationCache(book.absolutePath)))
            .put("contents", contents(parser.tableOfContents(book.absolutePath)))
            .toString(2)
    }

    private fun cache(cache: ReaderPublicationCache?): Any = cache?.let {
        JSONObject()
            .put("toc", contents(it.toc))
            // An array: the order of the files is part of what is stored.
            .put("sizes", JSONArray(it.resourceWeights.map { (href, size) -> JSONArray(listOf(href, size)) }))
    } ?: JSONObject.NULL

    private fun contents(items: List<ReaderTocItem>?): Any = items?.let { JSONArray(Json.encodeToString(it)) } ?: JSONObject.NULL
}
