package com.itexpert120.yomu.data.readaloud.natural

import android.media.AudioFormat
import android.media.AudioTrack
import android.media.PlaybackParams
import android.util.Log
import com.itexpert120.yomu.data.readaloud.NaturalSpeaker
import com.itexpert120.yomu.data.readaloud.SpeechEngine
import com.itexpert120.yomu.data.readaloud.readAloudAudioAttributes
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.min

/**
 * Speaks with the natural voices: one thread makes the speech, ahead of a second one that plays it.
 * Phonon doesn't say when each word comes, so only a sentence's start and end are reported, as they
 * are heard. A sentence stopped part-way goes on from there when it is asked for again.
 */
internal class NaturalSpeech(private val folder: File, private val listener: SpeechEngine.Listener) : NaturalSpeaker {
    private class Utterance(val id: String, val text: String, val voice: PhononVoice, val temperature: Float, val skip: Int, val ready: FloatArray?) {
        val pieces = ArrayDeque<FloatArray>()
        val all = ArrayList<FloatArray>()
        var complete = false
        var failed = false
        var startFrame = 0L
    }

    /** What a stop cut short: the whole sentence's sound, and how much of it was heard. */
    private class Cut(val text: String, val voice: PhononVoice, val temperature: Float, val sound: FloatArray, val heard: Int)

    /** Something to tell the player once the sound reaches [frame]. */
    private class Mark(val frame: Long, val tell: () -> Unit)

    private val lock = Object()
    private val toMake = ArrayDeque<Utterance>()
    private val toPlay = ArrayDeque<Utterance>()
    private val marks = ArrayDeque<Mark>()

    /** Written to the track, at least in part, and not heard to its end; the first is what is being heard. */
    private val live = ArrayDeque<Utterance>()
    private var writing: Utterance? = null
    private var epoch = 0
    private var closed = false
    private var cut: Cut? = null
    private var written = 0L

    @Volatile private var rate = 1f
    private var rateSet = 0f
    private var temperature = DEFAULT_TEMPERATURE
    private var voice: PhononVoice? = null

    private val maker = thread(name = "natural-speech-make", priority = Thread.NORM_PRIORITY + 1, block = ::make)
    private val player = thread(name = "natural-speech-play", priority = Thread.MAX_PRIORITY, block = ::play)

    override fun setVoice(voice: PhononVoice) = synchronized(lock) { this.voice = voice }

    override fun setTemperature(value: Float) = synchronized(lock) { temperature = value }

    /** Heard at once, whatever is already made. */
    override fun setRate(value: Float) {
        rate = value
    }

    override fun speak(id: String, text: String): Boolean = synchronized(lock) {
        val voice = voice ?: return false
        val again = cut?.takeIf { it.text == text && it.voice == voice && it.temperature == temperature }
        cut = null
        val item = Utterance(id, text, voice, temperature, again?.heard ?: 0, again?.sound)
        if (again == null) toMake.addLast(item) else item.complete = true
        toPlay.addLast(item)
        lock.notifyAll()
        true
    }

    override fun stop() = synchronized(lock) {
        epoch++
        val now = live.firstOrNull()
        if (now != null && now.complete && !now.failed) {
            val sound = now.ready ?: join(now.all)
            val heard = (now.skip + (headFrame() - now.startFrame)).toInt()
            // Back a little, so the word it stopped in is heard whole.
            if (heard < sound.size) cut = Cut(now.text, now.voice, now.temperature, sound, (heard - STEP_BACK).coerceAtLeast(0))
        }
        live.clear()
        writing = null
        toMake.clear()
        toPlay.clear()
        marks.clear()
        lock.notifyAll()
    }

    override fun close() {
        synchronized(lock) {
            stop()
            cut = null
            closed = true
            lock.notifyAll()
        }
    }

    private fun make() {
        var library: PhononLibrary? = null
        try {
            while (true) {
                val (item, at) = synchronized(lock) {
                    while (toMake.isEmpty() && !closed) lock.wait()
                    if (closed) return
                    toMake.removeFirst() to epoch
                }
                val made = runCatching {
                    val phonon = library ?: PhononLibrary(folder).also { library = it }
                    phonon.setVoice(item.voice.id)
                    phonon.setTemperature(item.temperature)
                    val ends = SilenceTrim(MAX_TAIL)
                    phonon.speak(item.text) { pcm -> add(item, ends.push(pcm), at) }
                    add(item, ends.finish(), at)
                }.onFailure { Log.w(TAG, "Couldn't make speech", it) }
                synchronized(lock) {
                    item.complete = true
                    item.failed = made.isFailure
                    lock.notifyAll()
                }
            }
        } finally {
            library?.close()
        }
    }

    private fun add(item: Utterance, pcm: FloatArray, at: Int): Boolean = synchronized(lock) {
        if (epoch != at || closed) return false
        if (pcm.isNotEmpty()) {
            item.pieces.addLast(pcm)
            item.all.add(pcm)
            lock.notifyAll()
        }
        true
    }

    private var track: AudioTrack? = null

    // The head counts in 32 bits, more than a day of speech; it starts again at 0 with each flush.
    private fun headFrame(): Long = track?.playbackHeadPosition?.toLong()?.and(0xFFFFFFFFL) ?: 0L

    private fun play() {
        val out = newTrack()
        synchronized(lock) { track = out }
        try {
            var at = 0
            while (true) {
                val piece = synchronized(lock) {
                    if (closed) return
                    if (at != epoch) {
                        at = epoch
                        out.pause()
                        out.flush()
                        written = 0
                    }
                    if (writing == null) toPlay.removeFirstOrNull()?.let(::begin)
                    if (live.isEmpty()) {
                        lock.wait()
                        return@synchronized null
                    }
                    // Between sentences, or while one is still being made, silence keeps the sound before it moving.
                    writing?.pieces?.removeFirstOrNull() ?: if (endWritten()) null else silence
                }
                if (piece != null) write(out, piece, at)
                tellHeard(at)
            }
        } finally {
            synchronized(lock) { track = null }
            out.release()
        }
    }

    private fun begin(next: Utterance) {
        writing = next
        live.addLast(next)
        next.startFrame = written
        next.ready?.let { next.pieces.addLast(it.copyOfRange(next.skip.coerceAtMost(it.size), it.size)) }
        marks.addLast(Mark(written) { listener.onStart(next.id) })
    }

    /** The one being written is all there: the next can follow at once. */
    private fun endWritten(): Boolean {
        val done = writing?.takeIf { it.complete } ?: return false
        writing = null
        marks.addLast(
            Mark(written) {
                synchronized(lock) { live.remove(done) }
                if (done.failed) listener.onError(done.id) else listener.onDone(done.id)
            },
        )
        return true
    }

    private fun write(out: AudioTrack, piece: FloatArray, at: Int) {
        var from = 0
        while (from < piece.size) {
            synchronized(lock) { if (closed || epoch != at) return }
            applyRate(out)
            if (out.playState != AudioTrack.PLAYSTATE_PLAYING) out.play()
            val count = out.write(piece, from, min(CHUNK, piece.size - from), AudioTrack.WRITE_BLOCKING)
            if (count <= 0) return
            from += count
            synchronized(lock) { if (epoch == at) written += count }
            tellHeard(at)
        }
    }

    private fun applyRate(out: AudioTrack) {
        val wanted = rate
        if (wanted == rateSet) return
        rateSet = wanted
        runCatching { out.playbackParams = PlaybackParams().setSpeed(wanted).setPitch(1f).setAudioFallbackMode(PlaybackParams.AUDIO_FALLBACK_MODE_DEFAULT) }
            .onFailure { Log.w(TAG, "Couldn't set the speed", it) }
    }

    private fun tellHeard(at: Int) {
        track?.let(::applyRate)
        while (true) {
            val mark = synchronized(lock) {
                if (epoch != at) return
                val head = headFrame()
                marks.firstOrNull()?.takeIf { it.frame <= head } ?: return
                marks.removeFirst()
            }
            mark.tell()
        }
    }

    private fun newTrack(): AudioTrack {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(PhononLibrary.SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val least = AudioTrack.getMinBufferSize(PhononLibrary.SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        return AudioTrack.Builder()
            .setAudioAttributes(readAloudAudioAttributes)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STREAM)
            // Room for the fastest speed, which empties it that much sooner.
            .setBufferSizeInBytes(maxOf(least * 4, PhononLibrary.SAMPLE_RATE * Float.SIZE_BYTES / 2))
            .build()
    }

    companion object {
        const val DEFAULT_TEMPERATURE = 0.3f
        private const val TAG = "NaturalSpeech"
        private val silence = FloatArray(PhononLibrary.SAMPLE_RATE / 50)
        private const val CHUNK = PhononLibrary.SAMPLE_RATE / 20
        private const val STEP_BACK = PhononLibrary.SAMPLE_RATE / 2
        private const val MAX_TAIL = PhononLibrary.SAMPLE_RATE * 3 / 10
    }
}
