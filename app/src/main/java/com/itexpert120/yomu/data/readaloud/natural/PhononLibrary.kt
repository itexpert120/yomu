package com.itexpert120.yomu.data.readaloud.natural

import android.os.Build
import android.system.Os
import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.io.File

/**
 * Phonon's C library (`libptts_ffi.so`, built by tools/phonon/build.sh), after its own Kotlin wrapper.
 * Loading is the slow part. Every call blocks, and only one thread at a time may make them.
 */
internal class PhononLibrary(modelDir: File) : AutoCloseable {
    private var handle: Pointer? = lib.ptts_new(modelDir.path, 0, "en") ?: error(lib.ptts_last_error(null).orEmpty())
    private var onAudio: (FloatArray) -> Boolean = { true }
    private var thrown: Throwable? = null

    // A field, so it outlives every call that hands it to native code.
    private val onFrame = Lib.FrameFn { pcm, n, _ ->
        try {
            onAudio(pcm.getFloatArray(0, n.toInt()))
        } catch (t: Throwable) {
            thrown = t
            false
        }
    }

    fun setVoice(name: String) = check(lib.ptts_set_voice(open(), name))

    fun setTemperature(temperature: Float) = check(lib.ptts_set_temperature(open(), temperature))

    /** Makes [text]'s speech, 24 kHz mono, handed over piece by piece; [onAudio] returns false to stop. */
    fun speak(text: String, onAudio: (FloatArray) -> Boolean) {
        this.onAudio = onAudio
        thrown = null
        val ok = lib.ptts_speak(open(), text, onFrame, null, Result())
        thrown?.let { throw it }
        check(ok)
    }

    override fun close() {
        handle?.let { lib.ptts_free(it) }
        handle = null
    }

    private fun open() = checkNotNull(handle) { "Closed" }

    private fun check(ok: Byte) = check(ok.toInt() != 0) { lib.ptts_last_error(handle).orEmpty() }

    @Structure.FieldOrder("frames", "samples", "ttfaMs", "totalMs")
    class Result : Structure() {
        @JvmField var frames: Int = 0

        @JvmField var samples: Long = 0

        @JvmField var ttfaMs: Double = 0.0

        @JvmField var totalMs: Double = 0.0
    }

    /** ptts.h. A C `bool` return is one byte, which JNA's `Boolean` (four) would misread. */
    private interface Lib : Library {
        fun ptts_new(dir: String, unit: Int, lang: String): Pointer?
        fun ptts_speak(h: Pointer, text: String, cb: FrameFn, user: Pointer?, out: Result): Byte
        fun ptts_set_voice(h: Pointer, name: String): Byte
        fun ptts_set_temperature(h: Pointer, temperature: Float): Byte
        fun ptts_last_error(h: Pointer?): String?
        fun ptts_free(h: Pointer)

        fun interface FrameFn : Callback {
            fun invoke(pcm: Pointer, n: Long, user: Pointer?): Boolean
        }
    }

    companion object {
        const val SAMPLE_RATE = 24_000

        private val lib: Lib by lazy {
            // One thread per core, its default, is slower where fast and slow cores mix.
            Os.setenv("RAYON_NUM_THREADS", "2", true)
            Native.load("ptts_ffi", Lib::class.java)
        }

        /** The library is built for 64-bit processors with dotprod and fp16, and crashes on others. */
        val supported: Boolean by lazy {
            when (Build.SUPPORTED_ABIS.firstOrNull()) {
                "x86_64" -> true

                "arm64-v8a" -> runCatching {
                    val features = File("/proc/cpuinfo").readLines().first { it.startsWith("Features") }.substringAfter(':').trim().split(' ')
                    "asimddp" in features && "asimdhp" in features
                }.getOrDefault(false)

                else -> false
            }
        }
    }
}
