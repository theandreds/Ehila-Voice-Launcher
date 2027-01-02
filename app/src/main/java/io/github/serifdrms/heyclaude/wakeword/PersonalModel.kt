package io.github.serifdrms.heyclaude.wakeword

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A wake phrase learned from a few recordings of the user's own voice.
 *
 * Each recording is kept as a short sequence of speech embeddings (not audio). Live speech is
 * compared to them with dynamic time warping, which tolerates saying the phrase a bit faster
 * or slower. [cutoff] is the distance at which the score is exactly 0.5. Music changes the
 * embeddings so much that this alone misses the phrase, so [classifier] listens too, and the one
 * that is more certain counts. Phrases recorded before version 0.9.0 don't have it.
 *
 * It remembers the comparisons of the last window, because the next one shares all but one of its
 * embeddings. So use each instance on one thread at a time.
 */
class PersonalModel(
    val phrase: String,
    val mean: FloatArray,
    val templates: List<Array<FloatArray>>,
    val cutoff: Float,
    val classifier: PhraseClassifier? = null,
) {
    init {
        require(templates.isNotEmpty() && templates.all { it.isNotEmpty() })
        require(cutoff > 0f)
    }

    // Recordings that vary a lot asked for a very generous limit; that let ordinary speech through.
    private val limit = min(cutoff * GENEROSITY, MAX_CUTOFF)

    val inputFrames: Int = maxOf(templates.maxOf { windowFor(it.size) }, classifier?.frames ?: 0)

    // The last window by identity, and how alike each of its embeddings is to every row of every recording.
    private var seen: Array<FloatArray> = emptyArray()
    private var likeness: Array<FloatArray> = emptyArray()
    private val rows: List<FloatArray> = templates.flatMap { it.asList() }

    fun score(window: Array<FloatArray>): Float {
        val alike = (1f - 0.5f * distance(window) / limit).coerceIn(0f, 1f)
        return max(alike, classifier?.score(window, mean) ?: 0f)
    }

    fun with(classifier: PhraseClassifier?) = PersonalModel(phrase, mean, templates, cutoff, classifier)

    /** Average distance to the three closest recordings; lower means more alike. */
    fun distance(window: Array<FloatArray>): Float {
        val live = compare(window)
        var first = 0
        val all = FloatArray(templates.size) { t ->
            val frames = templates[t].size
            align(live, first, frames, maxOf(0, live.size - windowFor(frames))).also { first += frames }
        }
        all.sort()
        val n = min(3, all.size)
        return (0 until n).map { all[it] }.average().toFloat()
    }

    /** For each embedding of [window], its likeness to all [rows]. Only works out what is new since last time. */
    private fun compare(window: Array<FloatArray>): Array<FloatArray> {
        val shift = if (window.isEmpty()) -1 else seen.indexOfFirst { it === window[0] }
        val fresh = Array(window.size) { j ->
            val before = if (shift < 0) -1 else shift + j
            if (before in seen.indices && seen[before] === window[j]) {
                likeness[before]
            } else {
                val live = normalize(window[j], mean)
                FloatArray(rows.size) { dot(rows[it], live) }
            }
        }
        seen = window
        likeness = fresh
        return fresh
    }

    fun write(out: DataOutputStream) {
        out.writeInt(if (classifier == null) FORMAT else FORMAT_WITH_CLASSIFIER)
        out.writeUTF(phrase)
        out.writeFloat(cutoff)
        mean.forEach(out::writeFloat)
        out.writeInt(templates.size)
        for (t in templates) {
            out.writeInt(t.size)
            t.forEach { row -> row.forEach(out::writeFloat) }
        }
        classifier?.write(out)
    }

    companion object {
        private const val FORMAT = 1
        private const val FORMAT_WITH_CLASSIFIER = 2
        private const val MAX_CUTOFF = 0.44f

        /** Raises or lowers the sensitivity of every slider position at once. */
        private const val GENEROSITY = 1.15f
        private const val DIM = FeatureExtractor.EMBEDDING_SIZE

        /** Longest template; keeps the live window inside the extractor's buffer of 32. */
        const val MAX_FRAMES = 20

        /** Reads only the name and whether there is a classifier, without the recordings that follow. */
        fun readHead(input: DataInputStream): Pair<String, Boolean> {
            val format = input.readInt()
            require(format == FORMAT || format == FORMAT_WITH_CLASSIFIER) { "Unknown format" }
            return input.readUTF() to (format == FORMAT_WITH_CLASSIFIER)
        }

        fun read(input: DataInputStream): PersonalModel {
            val (phrase, hasClassifier) = readHead(input)
            val cutoff = input.readFloat()
            val mean = FloatArray(DIM) { input.readFloat() }
            val count = input.readInt()
            require(count in 1..20)
            val templates = List(count) {
                val frames = input.readInt()
                require(frames in 1..MAX_FRAMES)
                Array(frames) { FloatArray(DIM) { input.readFloat() } }
            }
            return PersonalModel(phrase, mean, templates, cutoff, if (hasClassifier) PhraseClassifier.read(input) else null)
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

        /**
         * Warped cosine distance between the recording whose [frames] rows begin at [first] and the live
         * speech in [live]; may start anywhere from [from] but must end at the last frame.
         */
        private fun align(live: Array<FloatArray>, first: Int, frames: Int, from: Int): Float {
            val m = live.size - from
            var previous = FloatArray(m) { 1f - live[from + it][first] }
            var current = FloatArray(m)
            for (i in first + 1 until first + frames) {
                for (j in 0 until m) {
                    var best = previous[j]
                    if (j > 0) best = min(best, min(previous[j - 1], current[j - 1]))
                    current[j] = best + 1f - live[from + j][i]
                }
                val done = previous
                previous = current
                current = done
            }
            return previous[m - 1] / frames
        }

        private fun dot(a: FloatArray, b: FloatArray): Float {
            var sum = 0f
            for (i in a.indices) sum += a[i] * b[i]
            return sum
        }
    }
}
