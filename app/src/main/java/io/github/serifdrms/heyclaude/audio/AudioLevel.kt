package io.github.serifdrms.heyclaude.audio

import kotlin.math.log10
import kotlin.math.sqrt

/** Average strength of the samples, 0 to 32768. */
fun rms(samples: ShortArray): Float {
    if (samples.isEmpty()) return 0f
    var sum = 0.0
    for (s in samples) sum += s.toDouble() * s
    return sqrt(sum / samples.size).toFloat()
}

/** Loudness of a chunk on a 0..1 scale, for meters. 0 is about silence, 1 is loud speech. */
fun loudness(chunk: ShortArray): Float {
    val rms = rms(chunk)
    if (rms < 1f) return 0f
    val decibels = 20 * log10(rms / 32768f)
    return ((decibels + 65) / 50).coerceIn(0f, 1f)
}
