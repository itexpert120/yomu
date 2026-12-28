package com.itexpert120.yomu.data.dictionary

import android.content.Context
import android.util.Log
import com.itexpert120.yomu.BuildConfig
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Where a dictionary stands on this device. */
sealed interface OfflineDictionaryState {
    data object Available : OfflineDictionaryState

    data class Downloading(val bytes: Long) : OfflineDictionaryState

    data object Downloaded : OfflineDictionaryState

    data class Failed(val reason: Reason) : OfflineDictionaryState

    enum class Reason { Connection, Space }
}

/** One dictionary as the Dictionaries page lists it. */
data class OfflineDictionary(val edition: DictionaryEdition, val state: OfflineDictionaryState)

/** What a look-up in one language can expect without a connection. */
enum class OfflineAvailability { None, Offered, Downloaded }

/** Whether the look-up card may offer a dictionary: once turned away, never again on this device. */
internal interface DictionaryOfferAnswer {
    var turnedAway: Boolean
}

/** A dictionary file being fetched; [resumed] when it starts where it was asked to, not at the beginning. */
internal class DictionaryTransfer(val resumed: Boolean, val body: InputStream, private val onClose: () -> Unit = {}) : Closeable {
    override fun close() {
        runCatching { body.close() }
        onClose()
    }
}

/**
 * The dictionaries kept on this device, one file a language. They are downloaded only when asked for,
 * checked against the edition's SHA-256 before they are used, and stay out of backups. A download that
 * breaks off goes on from where it stopped the next time it is asked for.
 */
@Singleton
class OfflineDictionaries internal constructor(
    private val folder: File,
    private val scope: CoroutineScope,
    private val editions: List<DictionaryEdition>,
    private val offerAnswer: DictionaryOfferAnswer,
    private val freeBytes: () -> Long,
    private val connect: (url: String, from: Long) -> DictionaryTransfer,
) {
    @Inject
    constructor(@ApplicationContext context: Context, @ApplicationScope scope: CoroutineScope) : this(
        folder = File(context.noBackupFilesDir, "dictionaries"),
        scope = scope,
        editions = DICTIONARY_EDITIONS,
        offerAnswer = StoredOfferAnswer(context),
        freeBytes = { context.noBackupFilesDir.usableSpace },
        connect = ::openConnection,
    )

    private val _dictionaries = MutableStateFlow(
        editions.map { OfflineDictionary(it, if (file(it).exists()) OfflineDictionaryState.Downloaded else OfflineDictionaryState.Available) },
    )
    val dictionaries: StateFlow<List<OfflineDictionary>> = _dictionaries.asStateFlow()

    private val _offering = MutableStateFlow(!offerAnswer.turnedAway)

    /** Whether the look-up card still offers downloads. */
    val offering: StateFlow<Boolean> = _offering.asStateFlow()

    private val lock = Any()
    private val jobs = mutableMapOf<String, Job>()
    private val open = mutableMapOf<String, DictionaryFile>()

    /** What [language]'s downloaded dictionary has for [word], by spelling; empty without one, or without the word. */
    suspend fun find(word: String, language: String): List<DictionaryResponse> = withContext(Dispatchers.IO) {
        runCatching { dictionary(language)?.find(word).orEmpty() }
            .onFailure { Log.w(TAG, "Couldn't read the $language dictionary", it) }
            .getOrDefault(emptyList())
    }

    fun availability(language: String): OfflineAvailability = when (state(language)) {
        null -> OfflineAvailability.None
        OfflineDictionaryState.Downloaded -> OfflineAvailability.Downloaded
        else -> OfflineAvailability.Offered
    }

    /** Stops the look-up card's offers for good; the Dictionaries page still has every download. */
    fun turnOfferAway() {
        offerAnswer.turnedAway = true
        _offering.value = false
    }

    /** Downloads [language]'s dictionary, going on from a part already here. */
    fun download(language: String) {
        val edition = editions.find { it.language == language } ?: return
        synchronized(lock) {
            when (state(language)) {
                is OfflineDictionaryState.Downloading, OfflineDictionaryState.Downloaded -> return
                else -> Unit
            }
            show(edition, OfflineDictionaryState.Downloading(part(edition).length()))
            // One that was just stopped may still be putting its part away.
            val previous = jobs[language]
            jobs[language] = scope.launch(Dispatchers.IO) {
                previous?.join()
                val end = try {
                    fetch(edition)
                } catch (stopped: CancellationException) {
                    part(edition).delete()
                    throw stopped
                } catch (failure: Exception) {
                    Log.w(TAG, "Couldn't download the $language dictionary", failure)
                    OfflineDictionaryState.Failed(OfflineDictionaryState.Reason.Connection)
                }
                showFromJob(edition, end)
            }
        }
    }

    /** Stops [language]'s download and drops what it had. */
    fun cancel(language: String) {
        val edition = editions.find { it.language == language } ?: return
        synchronized(lock) {
            if (state(language) !is OfflineDictionaryState.Downloading) return
            jobs[language]?.cancel()
            show(edition, OfflineDictionaryState.Available)
        }
    }

    /** Deletes [language]'s dictionary; look-ups go online again. */
    fun remove(language: String) {
        val edition = editions.find { it.language == language } ?: return
        synchronized(lock) {
            if (state(language) != OfflineDictionaryState.Downloaded) return
            open.remove(language)?.close()
            file(edition).delete()
            show(edition, OfflineDictionaryState.Available)
        }
    }

    private suspend fun fetch(edition: DictionaryEdition): OfflineDictionaryState {
        folder.mkdirs()
        val part = part(edition)
        // Parts of an edition no longer offered.
        folder.listFiles { file -> file.name.startsWith("${edition.language}.") && file.name.endsWith(PART) && file != part }?.forEach(File::delete)
        if (freeBytes() < edition.bytes - part.length() + SPARE_BYTES) return OfflineDictionaryState.Failed(OfflineDictionaryState.Reason.Space)
        if (part.length() < edition.bytes) receive(edition, part)
        if (part.length() != edition.bytes || sha256(part) != edition.sha256) {
            part.delete()
            error("The ${edition.language} dictionary arrived damaged")
        }
        currentCoroutineContext().ensureActive()
        check(part.renameTo(file(edition))) { "Couldn't keep the ${edition.language} dictionary" }
        return OfflineDictionaryState.Downloaded
    }

    private suspend fun receive(edition: DictionaryEdition, part: File) {
        val context = currentCoroutineContext()
        val from = part.length()
        connect(edition.url, from).use { transfer ->
            FileOutputStream(part, transfer.resumed).use { output ->
                var total = if (transfer.resumed) from else 0L
                var shown = total
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val read = transfer.body.read(buffer)
                    context.ensureActive()
                    if (read < 0) break
                    total += read
                    // More than was promised: whatever this is, it isn't the dictionary.
                    if (total > edition.bytes) break
                    output.write(buffer, 0, read)
                    if (total - shown >= edition.bytes / PROGRESS_STEPS) {
                        shown = total
                        showFromJob(edition, OfflineDictionaryState.Downloading(total))
                    }
                }
            }
        }
        check(part.length() == edition.bytes) { "The connection closed early" }
    }

    /** The open file, opened on the first look-up. One that can't be read is dropped, to be downloaded again. */
    private fun dictionary(language: String): DictionaryFile? = synchronized(lock) {
        val edition = editions.find { it.language == language } ?: return null
        if (state(language) != OfflineDictionaryState.Downloaded) return null
        open[language] ?: runCatching { DictionaryFile.open(file(edition)) }
            .onSuccess { open[language] = it }
            .onFailure {
                Log.w(TAG, "The $language dictionary can't be opened", it)
                file(edition).delete()
                show(edition, OfflineDictionaryState.Available)
            }
            .getOrNull()
    }

    private fun state(language: String): OfflineDictionaryState? = _dictionaries.value.find { it.edition.language == language }?.state

    private fun show(edition: DictionaryEdition, state: OfflineDictionaryState) {
        _dictionaries.update { all -> all.map { if (it.edition == edition) it.copy(state = state) else it } }
    }

    /** [show], unless the download was stopped meanwhile, or another took its place. */
    private suspend fun showFromJob(edition: DictionaryEdition, state: OfflineDictionaryState) {
        val context = currentCoroutineContext()
        synchronized(lock) {
            context.ensureActive()
            show(edition, state)
        }
    }

    private fun file(edition: DictionaryEdition) = File(folder, "${edition.language}.ordict")

    private fun part(edition: DictionaryEdition) = File(folder, "${edition.language}.${edition.sha256.take(8)}$PART")

    private companion object {
        const val TAG = "OfflineDictionaries"
        const val PART = ".part"
        const val BUFFER_BYTES = 64 * 1024
        const val PROGRESS_STEPS = 200
        const val SPARE_BYTES = 20L * 1024 * 1024
        const val TIMEOUT_MS = 20_000

        fun openConnection(url: String, from: Long): DictionaryTransfer {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "OpenReader/${BuildConfig.VERSION_NAME} (Android)")
                // The bytes as they are, so the sizes mean what they say.
                setRequestProperty("Accept-Encoding", "identity")
                if (from > 0) setRequestProperty("Range", "bytes=$from-")
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
            }
            try {
                val code = connection.responseCode
                check(code == HttpURLConnection.HTTP_OK || code == HttpURLConnection.HTTP_PARTIAL) { "The server answered $code" }
                return DictionaryTransfer(resumed = code == HttpURLConnection.HTTP_PARTIAL, body = connection.inputStream, onClose = connection::disconnect)
            } catch (failure: Exception) {
                connection.disconnect()
                throw failure
            }
        }

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}

private class StoredOfferAnswer(context: Context) : DictionaryOfferAnswer {
    private val prefs = context.getSharedPreferences("dictionary_offer", Context.MODE_PRIVATE)

    override var turnedAway: Boolean
        get() = prefs.getBoolean("turned_away", false)
        set(value) = prefs.edit().putBoolean("turned_away", value).apply()
}
