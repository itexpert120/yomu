package com.itexpert120.yomu.data.reader.foliate

import com.itexpert120.yomu.core.reader.ReadAloudChapter
import com.itexpert120.yomu.core.reader.ReadAloudSegment
import com.itexpert120.yomu.core.reader.ReadAloudSource
import com.itexpert120.yomu.core.reader.ReaderLocator
import com.itexpert120.yomu.reader.web.FoliateReader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * Feeds read aloud from the open page ("Read aloud" in yomu-reader.js). While the page can't be seen
 * it doesn't move: where the words have got to goes to [onPlace] instead.
 */
internal class FoliateReadAloud(
    private val reader: () -> FoliateReader?,
    private val hrefs: List<String>,
    private val controlsShown: () -> Boolean,
    private val onPlace: (JSONObject) -> Unit,
) : ReadAloudSource {
    private var requests = 0
    private val pending = mutableMapOf<Int, CompletableDeferred<JSONObject>>()

    // The page goes to the next marked words wherever it is.
    private var follow = false
    private var marked: Pair<ReadAloudSegment, IntRange?>? = null

    override suspend fun segmentsFrom(start: ReaderLocator?): ReadAloudChapter? {
        follow = true
        val cfi = start?.locatorJson?.let { runCatching { JSONObject(it) }.getOrNull() }
            ?.optJSONObject("locations")?.optString("cfi")?.takeIf { it.isNotEmpty() }
        return section(JSONObject().apply { cfi?.let { put("cfi", it) } })
    }

    override suspend fun nextChapter(chapter: ReadAloudChapter) = beside(chapter, 1)

    override suspend fun previousChapter(chapter: ReadAloudChapter) = beside(chapter, -1)

    private suspend fun beside(chapter: ReadAloudChapter, dir: Int) = section(JSONObject().put("from", chapter.key.toInt()).put("dir", dir))

    private suspend fun section(request: JSONObject): ReadAloudChapter? {
        val id = ++requests
        val answer = CompletableDeferred<JSONObject>()
        pending[id] = answer
        try {
            checkNotNull(reader()) { "The page is gone" }.readAloudSection(request.put("request", id).toString())
            val event = withTimeout(SECTION_TIMEOUT_MS) { answer.await() }
            check(!event.optBoolean("failed")) { "The page couldn't read the section" }
            return event.optJSONObject("section")?.let { readAloudChapter(it, hrefs) }
        } finally {
            pending -= id
        }
    }

    /** The page's `read-aloud` event. */
    fun onSection(event: JSONObject) {
        pending[event.optInt("request")]?.complete(event)
    }

    override suspend fun highlight(segment: ReadAloudSegment, range: IntRange?) {
        marked = segment to range
        val reader = reader() ?: return
        if (!reader.visible) {
            follow = true
            reader.evaluate("globalThis.yomuReadAloudPlace?.(${JSONObject.quote(segment.id)}) ?? null") { result ->
                val place = result?.let { runCatching { JSONObject(it) }.getOrNull() }
                // It may have come back into view meanwhile, and gone there itself.
                if (place != null && !reader.visible && marked?.first?.id == segment.id) onPlace(place)
            }
            return
        }
        reader.markReadAloud(
            JSONObject()
                .put("id", segment.id)
                .put("start", range?.first ?: -1)
                .put("end", range?.let { it.last + 1 } ?: -1)
                .put("follow", follow)
                // With the controls up a page turn would only put them away.
                .put("still", controlsShown())
                .toString(),
        )
        follow = false
    }

    override suspend fun clearHighlight() {
        marked = null
        reader()?.clearReadAloud()
    }

    override fun followAgain() {
        follow = true
    }

    private companion object {
        const val SECTION_TIMEOUT_MS = 20_000L
    }
}

/** A `read-aloud` section as the player takes it; its key is its place in the reading order. */
internal fun readAloudChapter(section: JSONObject, hrefs: List<String>): ReadAloudChapter? {
    val index = section.optInt("index", -1)
    val href = hrefs.getOrNull(index) ?: return null
    val title = section.text("title")
    val segments = section.getJSONArray("segments")
    return ReadAloudChapter(
        key = index.toString(),
        title = title,
        language = section.text("lang"),
        segments = List(segments.length()) { i ->
            val segment = segments.getJSONObject(i)
            val fraction = segment.optDouble("fraction", 0.0)
            ReadAloudSegment(
                id = segment.getString("id"),
                text = segment.getString("text"),
                language = segment.text("lang"),
                locator = ReaderLocator(
                    locatorJson = JSONObject().put("href", href).put("locations", JSONObject().put("progression", fraction)).toString(),
                    totalProgression = null,
                    chapterTitle = title,
                    href = href,
                    chapterProgression = fraction,
                ),
            )
        },
        startIndex = section.optInt("start"),
    )
}

private fun JSONObject.text(name: String): String? = if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }
