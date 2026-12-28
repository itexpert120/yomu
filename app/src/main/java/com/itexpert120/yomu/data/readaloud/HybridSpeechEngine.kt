package com.itexpert120.yomu.data.readaloud

import android.content.Context
import com.itexpert120.yomu.data.readaloud.natural.NaturalSpeech
import com.itexpert120.yomu.data.readaloud.natural.NaturalVoices
import com.itexpert120.yomu.data.readaloud.natural.PhononVoice
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.Locale
import javax.inject.Inject

/** The natural voices as one engine's worth of speech. */
internal interface NaturalSpeaker {
    fun setVoice(voice: PhononVoice)
    fun setTemperature(value: Float)
    fun setRate(value: Float)
    fun speak(id: String, text: String): Boolean
    fun stop()
    fun close()
}

/**
 * The device's own engine, and the natural voices where one of them is chosen and downloaded. The two
 * never speak at once: a sentence for the other one waits until what is queued before it is done.
 */
class HybridSpeechEngine internal constructor(
    private val listener: SpeechEngine.Listener,
    device: (SpeechEngine.Listener) -> SpeechEngine,
    private val folder: () -> File?,
    private val natural: (File, SpeechEngine.Listener) -> NaturalSpeaker,
) : SpeechEngine {
    private class Item(val id: String, val text: String, val natural: Boolean)

    private val queue = ArrayDeque<Item>()
    private val speaking = ArrayDeque<Item>()
    private var speaker: NaturalSpeaker? = null
    private var useNatural = false
    private var deviceWorks = false
    private var rate = 1f
    private var temperature = NaturalSpeech.DEFAULT_TEMPERATURE

    private val relay = object : SpeechEngine.Listener {
        override fun onStart(utteranceId: String) = listener.onStart(utteranceId)
        override fun onRange(utteranceId: String, start: Int, end: Int) = listener.onRange(utteranceId, start, end)
        override fun onDone(utteranceId: String) {
            ended(utteranceId)
            listener.onDone(utteranceId)
        }

        override fun onError(utteranceId: String) {
            ended(utteranceId)
            listener.onError(utteranceId)
        }
    }
    private val deviceEngine = device(relay)

    override suspend fun initialize(): Boolean {
        deviceWorks = deviceEngine.initialize()
        return deviceWorks || folder() != null
    }

    @Synchronized
    override fun setLanguage(languageTag: String?, voiceName: String?): SpeechLanguage {
        val voice = PhononVoice.of(voiceName)
        val folder = folder()
        useNatural = voice != null && folder != null && isEnglish(languageTag)
        if (useNatural) {
            val speaker = speaker ?: natural(folder!!, relay).also { speaker = it }
            speaker.setRate(rate)
            speaker.setTemperature(temperature)
            speaker.setVoice(voice!!)
            return SpeechLanguage.Available
        }
        if (!deviceWorks) return SpeechLanguage.NotSupported
        return deviceEngine.setLanguage(languageTag, voiceName.takeIf { voice == null })
    }

    override val rateIsLive: Boolean get() = useNatural

    @Synchronized
    override fun setRate(rate: Float) {
        this.rate = rate
        speaker?.setRate(rate)
        deviceEngine.setRate(rate)
    }

    override fun setPitch(pitch: Float) = deviceEngine.setPitch(pitch)

    @Synchronized
    override fun setTemperature(value: Float) {
        temperature = value
        speaker?.setTemperature(value)
    }

    override fun voices(languageTag: String?): List<ReadAloudVoice> = deviceEngine.voices(languageTag)

    @Synchronized
    override fun speak(utteranceId: String, text: String): Boolean {
        val item = Item(utteranceId, text, useNatural)
        if (queue.isNotEmpty() || speaking.any { it.natural != item.natural }) {
            queue.addLast(item)
            return true
        }
        return hand(item)
    }

    private fun hand(item: Item): Boolean {
        speaking.addLast(item)
        val taken = if (item.natural) speaker?.speak(item.id, item.text) == true else deviceEngine.speak(item.id, item.text)
        if (!taken) speaking.remove(item)
        return taken
    }

    private fun ended(id: String) {
        val refused = mutableListOf<Item>()
        synchronized(this) {
            speaking.removeAll { it.id == id }
            while (queue.isNotEmpty() && speaking.none { it.natural != queue.first().natural }) {
                val item = queue.removeFirst()
                if (!hand(item)) refused += item
            }
        }
        refused.forEach { listener.onError(it.id) }
    }

    @Synchronized
    override fun stop() {
        queue.clear()
        speaking.clear()
        speaker?.stop()
        deviceEngine.stop()
    }

    @Synchronized
    override fun shutdown() {
        queue.clear()
        speaking.clear()
        speaker?.close()
        speaker = null
        deviceEngine.shutdown()
    }

    class Factory @Inject constructor(
        @param:ApplicationContext private val context: Context,
        private val voices: NaturalVoices,
    ) : SpeechEngine.Factory {
        override fun create(listener: SpeechEngine.Listener): SpeechEngine = HybridSpeechEngine(listener, { AndroidSpeechEngine(context, it) }, { voices.folder }, ::NaturalSpeech)
    }
}

/** The natural voices speak English only. */
internal fun isEnglish(languageTag: String?): Boolean = (languageTag?.let(Locale::forLanguageTag)?.language?.takeIf { it.isNotEmpty() } ?: Locale.getDefault().language) == "en"
