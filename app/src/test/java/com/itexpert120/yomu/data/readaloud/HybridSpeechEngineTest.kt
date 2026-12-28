package com.itexpert120.yomu.data.readaloud

import com.itexpert120.yomu.data.readaloud.natural.PhononVoice
import com.itexpert120.yomu.data.readaloud.natural.PhononVoices
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HybridSpeechEngineTest {
    private class FakeNatural(val listener: SpeechEngine.Listener) : NaturalSpeaker {
        val queue = ArrayDeque<String>()
        var spokenVoice: PhononVoice? = null
        var spokenRate = 0f
        var closed = false
        override fun setVoice(voice: PhononVoice) {
            spokenVoice = voice
        }
        override fun setTemperature(value: Float) = Unit
        override fun setRate(value: Float) {
            spokenRate = value
        }
        override fun speak(id: String, text: String) = queue.add(id)
        override fun stop() = queue.clear()
        override fun close() {
            closed = true
        }
        fun finish() = listener.onDone(queue.removeFirst())
    }

    private val done = mutableListOf<String>()
    private val listener = object : SpeechEngine.Listener {
        override fun onStart(utteranceId: String) = Unit
        override fun onRange(utteranceId: String, start: Int, end: Int) = Unit
        override fun onDone(utteranceId: String) {
            done += utteranceId
        }
        override fun onError(utteranceId: String) = Unit
    }
    private val world = FakeSpeechWorld()
    private var folder: File? = File("model")
    private lateinit var natural: FakeNatural
    private val hugh = PhononVoices.first { it.name == "Hugh" }
    private val engine = HybridSpeechEngine(listener, world::create, { folder }) { _, relay -> FakeNatural(relay).also { natural = it } }

    @Test
    fun aNaturalVoiceSpeaksEnglishAndTheDeviceTheRest() = runTest {
        assertTrue(engine.initialize())
        engine.setRate(1.5f)
        assertEquals(SpeechLanguage.Available, engine.setLanguage("en-GB", hugh.key))
        assertEquals(hugh, natural.spokenVoice)
        assertEquals(1.5f, natural.spokenRate)
        assertTrue(engine.rateIsLive)
        engine.speak("1", "One.")
        assertEquals(listOf("1"), natural.queue.toList())

        // A French sentence waits for the English one before it, and the English after it for that.
        engine.setLanguage("fr", null)
        engine.speak("2", "Deux.")
        engine.setLanguage("en", hugh.key)
        engine.speak("3", "Three.")
        assertTrue(world.engine.queue.isEmpty())
        natural.finish()
        assertEquals("2", world.engine.queue.single().first)
        assertTrue(natural.queue.isEmpty())
        world.engine.finish()
        assertEquals(listOf("3"), natural.queue.toList())
        assertEquals(listOf("1", "2"), done)

        engine.shutdown()
        assertTrue(natural.closed)
    }

    @Test
    fun withoutTheDownloadTheDeviceSpeaks() = runTest {
        folder = null
        engine.initialize()
        engine.setLanguage("en", hugh.key)
        assertFalse(engine.rateIsLive)
        engine.speak("1", "One.")
        assertEquals("1", world.engine.queue.single().first)
    }

    @Test
    fun aDeviceWithoutAnEngineStillHasTheNaturalVoices() = runTest {
        world.initSucceeds = false
        assertTrue(engine.initialize())
        assertEquals(SpeechLanguage.NotSupported, engine.setLanguage("fr", null))
        assertEquals(SpeechLanguage.Available, engine.setLanguage("en", hugh.key))
    }
}
