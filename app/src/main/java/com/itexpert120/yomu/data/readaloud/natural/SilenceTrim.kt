package com.itexpert120.yomu.data.readaloud.natural

import kotlin.math.abs

/** Holds back quiet at the end of speech that comes in pieces, and lets no more than [most] samples of it through. */
internal class SilenceTrim(private val most: Int) {
    private var held = FloatArray(0)

    fun push(pcm: FloatArray): FloatArray {
        val loud = pcm.indexOfLast { abs(it) > QUIET }
        if (loud < 0) {
            held += pcm
            return FloatArray(0)
        }
        val out = held + pcm.copyOfRange(0, loud + 1)
        held = pcm.copyOfRange(loud + 1, pcm.size)
        return out
    }

    fun finish(): FloatArray = held.copyOf(minOf(held.size, most)).also { held = FloatArray(0) }

    private companion object {
        const val QUIET = 0.012f
    }
}

internal fun join(pieces: List<FloatArray>): FloatArray {
    val all = FloatArray(pieces.sumOf { it.size })
    var at = 0
    pieces.forEach { piece ->
        piece.copyInto(all, at)
        at += piece.size
    }
    return all
}
