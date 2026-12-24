package com.toytao.dice.feedback

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Synthesizes the dice sound so the app ships without audio assets. */
object DiceSoundSynth {
    const val SAMPLE_RATE = 22_050

    private const val DURATION_SECONDS = 0.55
    private const val CLICK_COUNT = 7

    /**
     * A short clatter of dice on a table as 16-bit mono PCM at [sampleRate]: a handful of
     * decaying noise bursts with a woody knock, getting quieter and further apart.
     */
    fun clatter(sampleRate: Int = SAMPLE_RATE, seed: Long = 20L): ShortArray {
        val random = Random(seed)
        val total = (sampleRate * DURATION_SECONDS).toInt()
        val mix = DoubleArray(total)

        var start = 0.0
        var gap = 0.035
        for (click in 0 until CLICK_COUNT) {
            val offset = (start * sampleRate).toInt()
            if (offset >= total) break
            val gain = 0.9 * exp(-click * 0.32)
            val knockHz = 700.0 + random.nextDouble() * 1400.0
            val decay = 55.0 + random.nextDouble() * 35.0
            val length = minOf((sampleRate * 0.07).toInt(), total - offset)
            var lowPassed = 0.0
            for (i in 0 until length) {
                val t = i.toDouble() / sampleRate
                val envelope = exp(-decay * t)
                lowPassed += 0.45 * ((random.nextDouble() * 2.0 - 1.0) - lowPassed)
                val knock = sin(2.0 * PI * knockHz * t)
                mix[offset + i] += gain * envelope * (0.65 * lowPassed + 0.35 * knock)
            }
            start += gap * (0.8 + random.nextDouble() * 0.5)
            gap *= 1.28
        }

        val peak = mix.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-6)
        val scale = 0.8 * Short.MAX_VALUE / peak
        return ShortArray(total) { (mix[it] * scale).toInt().toShort() }
    }
}
