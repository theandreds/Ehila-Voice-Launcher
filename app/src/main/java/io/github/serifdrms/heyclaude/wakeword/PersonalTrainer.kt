package io.github.serifdrms.heyclaude.wakeword

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class TrainingQuality { GOOD, FAIR, POOR }

class TrainingResult(val model: PersonalModel, val quality: TrainingQuality)

/** One recording of the phrase: all its embeddings, which of them hold the phrase, and when it is said in [clip]. */
class PhraseSample(val features: Array<FloatArray>, val frames: IntRange, val clip: ShortArray, val voiceMs: IntRange)

sealed interface SampleCheck {
    class Ok(val sample: PhraseSample) : SampleCheck
    data object TooQuiet : SampleCheck
    data object TooShort : SampleCheck
    data object TooLong : SampleCheck
}

/** Turns recordings into a [PersonalModel]. Pure Kotlin, no Android types. */
object PersonalTrainer {

    private const val FRAME = 160 // 10 ms
    private const val CHUNK_MS = FeatureExtractor.CHUNK_MS
    private const val MAX_GAP = 25
    private const val MIN_MS = 200
    private const val MAX_MS = 1700

    /** [ignoreMs] skips the start of the clip, where the tap on the button can be heard. */
    fun check(clip: ShortArray, features: Array<FloatArray>, ignoreMs: Int): SampleCheck {
        val (startMs, endMs) = speech(clip, ignoreMs) ?: return SampleCheck.TooQuiet
        if (endMs - startMs < MIN_MS) return SampleCheck.TooShort
        if (endMs - startMs > MAX_MS) return SampleCheck.TooLong
        // An embedding looks back 760 ms, so skip those that have barely heard the phrase start.
        val first = ceil((startMs + 240) / CHUNK_MS.toDouble()).toInt() - 1
        val last = min(features.size, ceil((endMs + 80) / CHUNK_MS.toDouble()).toInt()) - 1
        if (first < 0 || last - first < 1) return SampleCheck.TooShort
        return SampleCheck.Ok(PhraseSample(features, max(first, last - PersonalModel.MAX_FRAMES + 1)..last, clip, startMs..endMs))
    }

    /** The loudest stretch of sound as (start, end) in ms, or null if nothing stands out. */
    private fun speech(clip: ShortArray, ignoreMs: Int): Pair<Int, Int>? {
        val offset = ignoreMs / 10
        val count = clip.size / FRAME - offset
        if (count < 20) return null
        val energy = FloatArray(count) { f ->
            var sum = 0.0
            for (i in 0 until FRAME) {
                val s = clip[(f + offset) * FRAME + i].toDouble()
                sum += s * s
            }
            sqrt(sum / FRAME).toFloat()
        }
        val sorted = energy.sortedArray()
        val floor = sorted[count / 5]
        val peak = sorted[count * 98 / 100]
        if (peak < 150f || peak < floor * 3) return null
        val limit = max(floor * 2f, floor + 0.12f * (peak - floor))

        val top = energy.indices.maxByOrNull { energy[it] } ?: return null
        var start = top
        var quiet = 0
        var i = top
        while (i >= 0 && quiet <= MAX_GAP) {
            if (energy[i] > limit) { start = i; quiet = 0 } else quiet++
            i--
        }
        var end = top
        quiet = 0
        i = top
        while (i < count && quiet <= MAX_GAP) {
            if (energy[i] > limit) { end = i; quiet = 0 } else quiet++
            i++
        }
        return (start + offset) * 10 to (end + 1 + offset) * 10
    }

    /**
     * [ordinary] is a stretch of the user's normal speech without the phrase. It centres the
     * embeddings and shows how close unrelated words get, which places the cutoff.
     */
    fun train(phrase: String, samples: List<PhraseSample>, ordinary: Array<FloatArray>): TrainingResult {
        require(samples.size >= 3 && ordinary.isNotEmpty())
        val mean = FloatArray(FeatureExtractor.EMBEDDING_SIZE) { d ->
            var sum = 0.0
            for (row in ordinary) sum += row[d]
            (sum / ordinary.size).toFloat()
        }
        val templates = samples.map { s ->
            Array(s.frames.count()) { PersonalModel.normalize(s.features[s.frames.first + it], mean) }
        }

        // How far each recording is from the others: what the user's own variation looks like.
        val own = samples.indices.maxOf { i ->
            closest(PersonalModel(phrase, mean, templates.filterIndexed { j, _ -> j != i }, 1f), samples[i].features)
        }
        val other = closest(PersonalModel(phrase, mean, templates, 1f), ordinary)

        val gap = other - own
        val quality = when {
            gap > 0.2f -> TrainingQuality.GOOD
            gap > 0.08f -> TrainingQuality.FAIR
            else -> TrainingQuality.POOR
        }
        val cutoff = (own + 0.4f * max(gap, 0f)).coerceIn(0.18f, 0.42f)
        return TrainingResult(PersonalModel(phrase, mean, templates, cutoff), quality)
    }

    private fun closest(model: PersonalModel, features: Array<FloatArray>): Float {
        val size = min(model.inputFrames, features.size)
        return (size..features.size).minOf { end ->
            model.distance(features.copyOfRange(end - size, end))
        }
    }
}
