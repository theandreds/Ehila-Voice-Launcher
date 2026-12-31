package io.github.serifdrms.heyclaude.wakeword

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A wake phrase learned from a few recordings of the user's own voice.
 *
 * Each recording is kept as a short sequence of speech embeddings (not audio). Live speech is
 * compared to them with dynamic time warping, which tolerates saying the phrase a bit faster
 * or slower. [cutoff] is the distance at which the score is exactly 0.5.
 */
class PersonalModel(
    val phrase: String,
    val mean: FloatArray,
    val templates: List<Array<FloatArray>>,
    val cutoff: Float,
) {
    init {
        require(templates.isNotEmpty() && templates.all { it.isNotEmpty() })
        require(cutoff > 0f)
    }

    // Recordings that vary a lot asked for a very generous limit; that let ordinary speech through.
    private val limit = min(cutoff * GENEROSITY, MAX_CUTOFF)

    val inputFrames: Int = templates.maxOf { windowFor(it.size) }

    fun score(window: Array<FloatArray>): Float =
        (1f - 0.5f * distance(window) / limit).coerceIn(0f, 1f)

    /** Average distance to the three closest recordings; lower means more alike. */
    fun distance(window: Array<FloatArray>): Float {
        val live = Array(window.size) { normalize(window[it], mean) }
        val all = FloatArray(templates.size) { t ->
            val template = templates[t]
            align(template, live, maxOf(0, live.size - windowFor(template.size)))
        }
        all.sort()
        val n = min(3, all.size)
        return (0 until n).map { all[it] }.average().toFloat()
    }

    fun write(out: DataOutputStream) {
        out.writeInt(FORMAT)
        out.writeUTF(phrase)
        out.writeFloat(cutoff)
        mean.forEach(out::writeFloat)
        out.writeInt(templates.size)
        for (t in templates) {
            out.writeInt(t.size)
            t.forEach { row -> row.forEach(out::writeFloat) }
        }
    }

    companion object {
        private const val FORMAT = 1
        private const val MAX_CUTOFF = 0.44f

        /** Raises or lowers the sensitivity of every slider position at once. */
        private const val GENEROSITY = 1.15f
        private const val DIM = FeatureExtractor.EMBEDDING_SIZE

        /** Longest template; keeps the live window inside the extractor's buffer of 32. */
        const val MAX_FRAMES = 20

        /** Reads only the name, which comes first, without the recordings that follow. */
        fun readPhrase(input: DataInputStream): String {
            require(input.readInt() == FORMAT) { "Unknown format" }
            return input.readUTF()
        }

        fun read(input: DataInputStream): PersonalModel {
            val phrase = readPhrase(input)
            val cutoff = input.readFloat()
            val mean = FloatArray(DIM) { input.readFloat() }
            val count = input.readInt()
            require(count in 1..20)
            val templates = List(count) {
                val frames = input.readInt()
                require(frames in 1..MAX_FRAMES)
                Array(frames) { FloatArray(DIM) { input.readFloat() } }
            }
            return PersonalModel(phrase, mean, templates, cutoff)
        }

        fun windowFor(frames: Int): Int = ceil(frames * 1.6).toInt()

        fun normalize(row: FloatArray, mean: FloatArray): FloatArray {
            val out = FloatArray(row.size) { row[it] - mean[it] }
            var sum = 0f
            for (v in out) sum += v * v
            val norm = sqrt(sum).coerceAtLeast(1e-6f)
            for (i in out.indices) out[i] /= norm
            return out
        }

        /** Warped cosine distance; may start anywhere from [from] but must end at the last frame. */
        private fun align(template: Array<FloatArray>, live: Array<FloatArray>, from: Int): Float {
            val m = live.size - from
            var previous = FloatArray(m) { 1f - dot(template[0], live[from + it]) }
            for (i in 1 until template.size) {
                val current = FloatArray(m)
                for (j in 0 until m) {
                    var best = previous[j]
                    if (j > 0) best = min(best, min(previous[j - 1], current[j - 1]))
                    current[j] = best + 1f - dot(template[i], live[from + j])
                }
                previous = current
            }
            return previous[m - 1] / template.size
        }

        private fun dot(a: FloatArray, b: FloatArray): Float {
            var sum = 0f
            for (i in a.indices) sum += a[i] * b[i]
            return sum
        }
    }
}
