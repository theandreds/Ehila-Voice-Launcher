package io.github.serifdrms.heyclaude.wakeword

import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Something like the radio in a car: chords with overtones, a beat and the rumble of the road. It only
 * has to cover a voice the way music does, so nobody ever hears it and no real song is needed.
 * docs/tools/make_background.py makes the same. Pure Kotlin.
 */
object MadeUpMusic {

    private const val RATE = FeatureExtractor.SAMPLE_RATE
    private const val PIECE = 3 * RATE
    private const val OVERTONES = 8
    private val MAJOR = floatArrayOf(1f, 1.26f, 1.5f, 2f)
    private val MINOR = floatArrayOf(1f, 1.19f, 1.5f, 2f)

    /** [pieces] of three seconds, each with another tempo, sound and harmony. The loudness (RMS) is about 1. */
    fun make(pieces: Int, random: Random): FloatArray {
        val out = FloatArray(pieces * PIECE)
        repeat(pieces) { piece(random).copyInto(out, it * PIECE) }
        return out
    }

    private fun piece(random: Random): FloatArray {
        fun between(low: Double, high: Double) = low + random.nextDouble() * (high - low)
        val music = FloatArray(PIECE)
        val beat = (RATE * between(0.15, 0.6)).toInt()
        val dullness = between(0.5, 1.6)
        val drum = between(0.0, 12.0)
        val chord = if (random.nextBoolean()) MINOR else MAJOR
        for (start in 0 until PIECE step beat) {
            val length = min(beat, PIECE - start)
            val root = 55 * 2.0.pow(random.nextInt(24) / 12.0)
            val fade = between(0.0, 6.0)
            for (note in chord) for (overtone in 1..OVERTONES) {
                val step = 2 * PI * root * note * overtone / RATE
                val phase = between(0.0, 6.0)
                val strength = overtone.toDouble().pow(-dullness)
                for (i in 0 until length) music[start + i] += (strength * exp(-fade * i / RATE) * sin(step * i + phase)).toFloat()
            }
            val snap = between(10.0, 40.0)
            for (i in 0 until length) music[start + i] += (random.nextGaussian() * drum * exp(-snap * i / RATE)).toFloat()
        }
        val rumble = rumble(random)
        val share = between(0.1, 1.0).toFloat() / rms(rumble)
        val level = 1 / rms(music)
        return FloatArray(PIECE) { music[it] * level + rumble[it] * share }
    }

    /** A random walk without what lies below 80 Hz (second-order Butterworth high-pass). */
    private fun rumble(random: Random): FloatArray {
        val a1 = -1.9555782403
        val a2 = 0.9565436765
        val b = 0.9780304792
        var walk = 0.0
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        return FloatArray(PIECE) {
            walk += random.nextGaussian()
            val y = b * (walk - 2 * x1 + x2) - a1 * y1 - a2 * y2
            x2 = x1
            x1 = walk
            y2 = y1
            y1 = y
            y.toFloat()
        }
    }

    private fun rms(samples: FloatArray): Float {
        var sum = 0.0
        for (s in samples) sum += s * s
        return sqrt(sum / samples.size).toFloat()
    }
}
