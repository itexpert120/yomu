package com.itexpert120.yomu.data.readaloud.natural

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class NaturalVoicesTest {
    @get:Rule val temp = TemporaryFolder()

    private val asked = mutableListOf<Pair<String, Long>>()
    private val served = mutableMapOf("a" to ByteArray(1_000) { it.toByte() }, "b" to ByteArray(300) { 7 })
    private val files = served.map { (name, bytes) -> ModelFile("https://test/$name", "voices/$name", bytes.size.toLong(), sha(bytes)) }
    private val dir get() = File(temp.root, "natural")

    private val work = SupervisorJob()

    /** Nothing may still be at work in the folder when it is cleaned up. */
    @After
    fun finish() = runBlocking { work.cancelAndJoin() }

    private fun voices(supported: Boolean = true) = NaturalVoices(dir, files, CoroutineScope(work + Dispatchers.IO), { supported }) { url, from ->
        val name = url.substringAfterLast('/')
        asked += name to from
        val bytes = served.getValue(name)
        object : HttpURLConnection(URL(url)) {
            override fun getResponseCode() = if (from > 0) HTTP_PARTIAL else HTTP_OK
            override fun getInputStream(): InputStream = bytes.copyOfRange(from.toInt(), bytes.size).inputStream()
            override fun connect() = Unit
            override fun disconnect() = Unit
            override fun usingProxy() = false
        }
    }

    private fun NaturalVoices.await(state: NaturalVoicesState) = runBlocking { withTimeout(5_000) { this@await.state.first { it == state } } }

    @Test
    fun aDownloadGoesOnFromWhereItStoppedAndIsKept() {
        File(dir, "voices").mkdirs()
        File(dir, "voices/a.part").writeBytes(served.getValue("a").copyOf(400))
        val voices = voices()
        assertEquals(NaturalVoicesState.Absent, voices.state.value)
        assertNull(voices.folder)
        voices.download()
        voices.await(NaturalVoicesState.Ready)
        assertEquals(listOf("a" to 400L, "b" to 0L), asked)
        assertArrayEquals(served.getValue("a"), File(dir, "voices/a").readBytes())
        assertEquals(dir, voices.folder)
        assertEquals(NaturalVoicesState.Ready, voices().state.value)

        voices.remove()
        assertNull(voices.folder)
        assertEquals(NaturalVoicesState.Absent, voices.state.value)
        runBlocking { withTimeout(5_000) { work.children.forEach { it.join() } } }
        assertFalse(dir.exists())
    }

    @Test
    fun aFileThatIsntTheOneExpectedIsNotKept() {
        served["a"] = ByteArray(1_000) { 1 }
        val voices = voices()
        voices.download()
        voices.await(NaturalVoicesState.Failed)
        assertFalse(File(dir, "voices/a").exists())
        assertFalse(File(dir, "voices/a.part").exists())
    }

    @Test
    fun aDeviceThatCantRunThemNeverDownloads() {
        val voices = voices(supported = false)
        voices.download()
        assertEquals(NaturalVoicesState.Unsupported, voices.state.value)
        assertTrue(asked.isEmpty())
    }

    @Test
    fun theVoicesAreFoundByTheirKeys() {
        assertEquals(PhononVoices.size, PhononVoices.map { it.key }.toSet().size)
        assertEquals("Hugh", PhononVoice.of(PhononVoices.first { it.name == "Hugh" }.key)?.name)
        assertNull(PhononVoice.of("en-gb-x-rjs-local"))
        assertNull(PhononVoice.of(null))
    }

    @Test
    fun quietAtTheEndIsCutShort() {
        val trim = SilenceTrim(3)
        val made = trim.push(floatArrayOf(0f, 0.5f, 0f, 0f)) + trim.push(floatArrayOf(0f)) + trim.push(floatArrayOf(0.5f, 0f, 0f, 0f, 0f)) + trim.finish()
        // The quiet between words stays.
        assertArrayEquals(floatArrayOf(0f, 0.5f, 0f, 0f, 0f, 0.5f, 0f, 0f, 0f), made, 0f)
    }

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
