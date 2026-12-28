package com.itexpert120.yomu.data.readaloud.natural

import android.content.Context
import android.util.Log
import com.itexpert120.yomu.app.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

sealed interface NaturalVoicesState {
    /** This device can't run them. */
    data object Unsupported : NaturalVoicesState
    data object Absent : NaturalVoicesState

    /** [progress] from 0 to 1. */
    data class Downloading(val progress: Float) : NaturalVoicesState
    data object Failed : NaturalVoicesState
    data object Ready : NaturalVoicesState
}

/** One file of the download, checked by its [sha256]; [path] is where it goes in the model's folder. */
internal data class ModelFile(val url: String, val path: String, val size: Long, val sha256: String)

/**
 * The natural voices on this device: Gradium's Phonon 31M (Apache 2.0, English) and its ready-made
 * voices, downloaded once from Hugging Face at pinned revisions. After that they work offline.
 */
@Singleton
class NaturalVoices internal constructor(
    private val dir: File,
    private val files: List<ModelFile>,
    private val scope: CoroutineScope,
    supported: () -> Boolean,
    private val open: (url: String, from: Long) -> HttpURLConnection,
) {
    @Inject
    constructor(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope) :
        this(File(context.filesDir, "natural-voices"), PhononFiles, scope, { PhononLibrary.supported }, ::openDownload)

    private val total = files.sumOf { it.size }
    private val _state = MutableStateFlow(
        when {
            !supported() -> NaturalVoicesState.Unsupported
            files.all { File(dir, it.path).length() == it.size } -> NaturalVoicesState.Ready
            else -> NaturalVoicesState.Absent
        },
    )
    val state: StateFlow<NaturalVoicesState> = _state.asStateFlow()
    private var job: Job? = null

    /** The model's folder once it is all there. */
    val folder: File? get() = dir.takeIf { state.value == NaturalVoicesState.Ready }

    @Synchronized
    fun download() {
        when (state.value) {
            NaturalVoicesState.Unsupported, NaturalVoicesState.Ready, is NaturalVoicesState.Downloading -> return
            else -> Unit
        }
        val before = job
        _state.value = NaturalVoicesState.Downloading(0f)
        job = scope.launch(Dispatchers.IO) {
            before?.join()
            try {
                var done = 0L
                files.forEach { file ->
                    fetch(file) { got -> publish(done + got) }
                    done += file.size
                }
                _state.value = NaturalVoicesState.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("NaturalVoices", "Download failed", e)
                _state.value = NaturalVoicesState.Failed
            }
        }
    }

    /** Stops a download; what has arrived is kept, and the next one goes on from it. */
    @Synchronized
    fun cancel() {
        if (state.value !is NaturalVoicesState.Downloading) return
        job?.cancel()
        _state.value = NaturalVoicesState.Absent
    }

    @Synchronized
    fun remove() {
        if (state.value == NaturalVoicesState.Unsupported) return
        val before = job
        before?.cancel()
        _state.value = NaturalVoicesState.Absent
        job = scope.launch(Dispatchers.IO) {
            before?.join()
            dir.deleteRecursively()
        }
    }

    private fun publish(bytes: Long) {
        val progress = ((bytes * 100) / total) / 100f
        // A cancelled download's last piece mustn't bring it back.
        _state.compareAndSet(state.value.takeIf { it is NaturalVoicesState.Downloading } ?: return, NaturalVoicesState.Downloading(progress))
    }

    private suspend fun fetch(file: ModelFile, onProgress: (Long) -> Unit) {
        val target = File(dir, file.path)
        if (target.length() == file.size) return onProgress(file.size)
        target.parentFile?.mkdirs()
        val part = File(dir, file.path + ".part")
        if (part.length() > file.size) part.delete()
        if (part.length() < file.size) {
            val connection = open(file.url, part.length())
            try {
                val resumed = when (connection.responseCode) {
                    HttpURLConnection.HTTP_PARTIAL -> true
                    HttpURLConnection.HTTP_OK -> false
                    else -> error("Download answered ${connection.responseCode}")
                }
                var size = if (resumed) part.length() else 0L
                FileOutputStream(part, resumed).use { out ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            size += read
                            check(size <= file.size) { "More than expected" }
                            out.write(buffer, 0, read)
                            onProgress(size)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
        }
        if (part.length() != file.size || part.sha256() != file.sha256) {
            // Cut short, it goes on from here next time; wrong, it starts again.
            if (part.length() >= file.size) part.delete()
            error("${file.path} isn't what was expected")
        }
        check(part.renameTo(target)) { "Couldn't keep ${file.path}" }
    }
}

private fun File.sha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private fun openDownload(url: String, from: Long): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
    setRequestProperty("User-Agent", "OpenReader (Android)")
    // Compressed, the size and the place to go on from would be another file's.
    setRequestProperty("Accept-Encoding", "identity")
    if (from > 0) setRequestProperty("Range", "bytes=$from-")
    connectTimeout = 15_000
    readTimeout = 30_000
}

private const val MODEL = "https://huggingface.co/gradium/phonon-31m-en/resolve/a924866d9e6e2ad91fc3c797d3ef28587f021026"
private const val VOICES = "https://huggingface.co/gradium/phonon-voices/resolve/$PHONON_VOICES_REVISION/voices"

internal val PhononFiles: List<ModelFile> = listOf(
    ModelFile("$MODEL/config.json", "config.json", 4634, "b5d0f88353638370d94035b7d73d7d6577c0554d78f8d7ecfd40490aae39ae85"),
    ModelFile("$MODEL/tokenizer.json", "tokenizer.json", 277967, "691a00068fa7b989f2f3e5ae5daa2d1a5bb319f2d5360deafcfb19a8bb6e7936"),
    ModelFile("$MODEL/model.q8.gguf", "model.q8.gguf", 64512352, "a7d9aad2cd6dc66473f24a08bc6d2939030ef4d751ef82349361fbef3272dbae"),
) + PhononVoices.map { ModelFile("$VOICES/${it.id}.safetensors", "voices/${it.id}.safetensors", it.size, it.sha256) }

/** The whole download, as the offer names it. */
val NATURAL_VOICES_MEGABYTES: Int = (PhononFiles.sumOf { it.size } / 1_000_000).toInt()
