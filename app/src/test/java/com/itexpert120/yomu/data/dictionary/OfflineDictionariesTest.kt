package com.itexpert120.yomu.data.dictionary

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch

class OfflineDictionariesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bytes = checkNotNull(javaClass.getResourceAsStream("/dictionary/sample.ordict")).use { it.readBytes() }
    private val edition = DictionaryEdition("de", bytes.size.toLong(), MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) })
    private val folder by lazy { File(temporary.root, "dictionaries") }

    private val answer = object : DictionaryOfferAnswer {
        override var turnedAway = false
    }

    @After
    fun stop() = scope.cancel()

    @Test
    fun aDownloadIsCheckedThenAnswersLookUpsUntilRemoved() = runBlocking {
        val offline = offline { _, _ -> DictionaryTransfer(resumed = false, body = bytes.inputStream()) }
        assertEquals(OfflineAvailability.Offered, offline.availability("de"))
        assertEquals(OfflineAvailability.None, offline.availability("xx"))
        assertTrue(offline.find("haus", "de").isEmpty())

        offline.download("de")
        offline.await { it == OfflineDictionaryState.Downloaded }
        assertTrue(offline.find("haus", "de").any { it.word == "Haus" })
        assertEquals(listOf("de.ordict"), folder.list()?.toList())

        // Another start of the app finds it there.
        assertEquals(OfflineAvailability.Downloaded, offline { _, _ -> error("offline") }.availability("de"))

        offline.remove("de")
        assertTrue(offline.find("haus", "de").isEmpty())
        assertEquals(OfflineAvailability.Offered, offline.availability("de"))
        assertTrue(folder.list().orEmpty().isEmpty())
    }

    @Test
    fun aBrokenDownloadGoesOnFromWhereItStopped() = runBlocking {
        val starts = mutableListOf<Long>()
        val half = bytes.size / 2
        val offline = offline { _, from ->
            starts += from
            if (from == 0L) {
                DictionaryTransfer(resumed = false, body = BreaksOff(bytes.copyOf(half)))
            } else {
                DictionaryTransfer(resumed = true, body = bytes.inputStream(from.toInt(), bytes.size - from.toInt()))
            }
        }
        offline.download("de")
        assertEquals(OfflineDictionaryState.Failed(OfflineDictionaryState.Reason.Connection), offline.await { it is OfflineDictionaryState.Failed })
        offline.download("de")
        offline.await { it == OfflineDictionaryState.Downloaded }
        assertEquals(listOf(0L, half.toLong()), starts)
        assertTrue(offline.find("haus", "de").any { it.word == "Haus" })
    }

    @Test
    fun aServerThatStartsOverIsStartedOverWith() = runBlocking {
        folder.mkdirs()
        File(folder, "de.${edition.sha256.take(8)}.part").writeBytes(ByteArray(100))
        val offline = offline { _, _ -> DictionaryTransfer(resumed = false, body = bytes.inputStream()) }
        offline.download("de")
        offline.await { it == OfflineDictionaryState.Downloaded }
        assertTrue(offline.find("haus", "de").any { it.word == "Haus" })
    }

    @Test
    fun aDamagedFileIsNeverUsed() = runBlocking {
        val damaged = bytes.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        val offline = offline { _, _ -> DictionaryTransfer(resumed = false, body = damaged.inputStream()) }
        offline.download("de")
        offline.await { it is OfflineDictionaryState.Failed }
        assertTrue(offline.find("haus", "de").isEmpty())
        assertTrue(folder.list().orEmpty().isEmpty())
    }

    @Test
    fun aFullDeviceIsSaidSoBeforeAnythingIsFetched() = runBlocking {
        var asked = false
        val offline = offline(free = 1_000) { _, _ ->
            asked = true
            error("not reached")
        }
        offline.download("de")
        assertEquals(OfflineDictionaryState.Failed(OfflineDictionaryState.Reason.Space), offline.await { it is OfflineDictionaryState.Failed })
        assertFalse(asked)
    }

    @Test
    fun aStoppedDownloadLeavesNothingAndCanBeAskedForAgain() = runBlocking {
        val held = CountDownLatch(1)
        var first = true
        val offline = offline { _, _ ->
            val waits = first
            first = false
            DictionaryTransfer(resumed = false, body = if (waits) Held(bytes, held) else bytes.inputStream())
        }
        offline.download("de")
        offline.cancel("de")
        assertEquals(OfflineDictionaryState.Available, offline.dictionaries.value.single().state)
        offline.download("de")
        held.countDown()
        offline.await { it == OfflineDictionaryState.Downloaded }
        assertEquals(listOf("de.ordict"), folder.list()?.toList())
    }

    @Test
    fun aFileThatCannotBeReadIsDroppedToBeDownloadedAgain() = runBlocking {
        folder.mkdirs()
        File(folder, "de.ordict").writeText("not a dictionary, but long enough to hold a header")
        val offline = offline { _, _ -> error("offline") }
        assertTrue(offline.find("haus", "de").isEmpty())
        assertEquals(OfflineAvailability.Offered, offline.availability("de"))
    }

    @Test
    fun anOfferTurnedAwayStaysAwayButTheDownloadIsStillThere() {
        val offline = offline { _, _ -> error("offline") }
        assertTrue(offline.offering.value)
        offline.turnOfferAway()
        assertFalse(offline.offering.value)
        assertFalse(offline { _, _ -> error("offline") }.offering.value)
        assertEquals(OfflineAvailability.Offered, offline.availability("de"))
    }

    private fun offline(free: Long = Long.MAX_VALUE, connect: (String, Long) -> DictionaryTransfer) = OfflineDictionaries(folder, scope, listOf(edition), answer, { free }, connect)

    private suspend fun OfflineDictionaries.await(done: (OfflineDictionaryState) -> Boolean): OfflineDictionaryState = withTimeout(5_000) { dictionaries.first { done(it.single().state) }.single().state }

    private class BreaksOff(private val bytes: ByteArray) : InputStream() {
        private var at = 0
        override fun read(): Int = if (at < bytes.size) bytes[at++].toInt() and 0xff else throw IOException("connection reset")
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (at >= bytes.size) throw IOException("connection reset")
            val count = minOf(len, bytes.size - at)
            bytes.copyInto(b, off, at, at + count)
            at += count
            return count
        }
    }

    private class Held(bytes: ByteArray, private val gate: CountDownLatch) : InputStream() {
        private val inner = bytes.inputStream()
        override fun read(): Int = inner.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            gate.await()
            return inner.read(b, off, len)
        }
    }
}
