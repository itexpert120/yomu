package com.itexpert120.yomu.data.fonts

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLEncoder

/** The line every font on the font page is shown by. */
const val FONT_SAMPLE = "The quiet of a good book"

/**
 * A few kilobytes of a font: just the letters of [FONT_SAMPLE], so the font page can set that line in
 * every font without downloading any. The rows that come on screen together are asked for together,
 * in one stylesheet, since most of the wait is in opening connections. A row that has gone again by
 * then isn't fetched. Kept in [folder]. The ones good for books come with the app ([bundled]).
 */
internal class FontSamples(
    private val folder: File,
    scope: CoroutineScope,
    private val bundled: (fileName: String) -> ByteArray? = { null },
    private val stylesheet: (query: String) -> String,
    private val download: (url: String) -> ByteArray,
) {
    private class Request(val family: String, val file: CompletableDeferred<File?>)

    private val requests = Channel<Request>(Channel.UNLIMITED)
    private val sheets = Semaphore(3)
    private val downloads = Semaphore(8)

    init {
        scope.launch(Dispatchers.IO) {
            for (first in requests) {
                delay(GatherMillis)
                val batch = mutableListOf(first)
                while (batch.size < MaxBatch) batch += requests.tryReceive().getOrNull() ?: break
                val wanted = batch.filter { it.file.isActive }
                if (wanted.isNotEmpty()) launch { fetch(wanted) }
            }
        }
    }

    /** The sample of [family]; null when it can't be had now. */
    suspend fun get(family: String): File? {
        val file = fileOf(family)
        val kept = withContext(Dispatchers.IO) {
            if (file.length() > 0) file else runCatching { bundled(file.name)?.let { save(family, it) } }.getOrNull()
        }
        if (kept != null) return kept
        val request = Request(family, CompletableDeferred())
        requests.send(request)
        try {
            return request.file.await()
        } finally {
            request.file.cancel()
        }
    }

    private suspend fun CoroutineScope.fetch(batch: List<Request>) {
        val urls = runCatching { sheets.withPermit { parseSampleUrls(stylesheet(sampleQuery(batch.map { it.family }))) } }.getOrDefault(emptyMap())
        batch.forEach { request ->
            val url = urls[request.family]
            if (url == null) {
                request.file.complete(null)
            } else {
                launch {
                    val file = downloads.withPermit {
                        if (request.file.isActive) runCatching { save(request.family, download(url)) }.getOrNull() else null
                    }
                    request.file.complete(file)
                }
            }
        }
    }

    private fun save(family: String, bytes: ByteArray): File {
        folder.mkdirs()
        val part = File.createTempFile("sample", ".part", folder)
        part.writeBytes(bytes)
        val file = fileOf(family)
        check(part.renameTo(file))
        return file
    }

    private fun fileOf(family: String) = File(folder, family.replace(Regex("[^A-Za-z0-9]+"), "_") + ".ttf")

    companion object {
        private const val GatherMillis = 40L
        private const val MaxBatch = 20

        internal fun sampleQuery(families: List<String>): String = families.distinct().joinToString("&", postfix = "&text=${encode(FONT_SAMPLE)}") { "family=${encode(it)}" }

        /** Family → font URL. Families Google doesn't know are simply left out of its answer. */
        internal fun parseSampleUrls(css: String): Map<String, String> = Face.findAll(css).mapNotNull { match ->
            val block = match.groupValues[1]
            val family = Family.find(block)?.groupValues?.get(1) ?: return@mapNotNull null
            val url = Source.find(block)?.groupValues?.get(1) ?: return@mapNotNull null
            family to url
        }.toMap()

        private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")

        private val Face = Regex("@font-face\\s*\\{([^}]*)\\}")
        private val Family = Regex("font-family:\\s*['\"]([^'\"]+)['\"]")
        private val Source = Regex("src:\\s*url\\((https://[^)]+)\\)")
    }
}
