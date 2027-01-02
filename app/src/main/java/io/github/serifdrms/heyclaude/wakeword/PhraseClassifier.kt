package io.github.serifdrms.heyclaude.wakeword

import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.Random
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Knows one phrase also while music covers part of it: one weight for every number in the last
 * [frames] embeddings, learned from the user's recordings with made-up music laid over them.
 */
class PhraseClassifier(val frames: Int, private val weights: FloatArray, private val bias: Float) {

    init {
        require(frames in 1..PersonalModel.MAX_FRAMES && weights.size == frames * DIM)
    }

    /** On the scale of [PersonalModel.score], so that both can share one limit. */
    fun score(window: Array<FloatArray>, mean: FloatArray): Float {
        var sum = bias
        val offset = window.size - frames
        for (i in 0 until frames) {
            val row = PersonalModel.normalize(window[offset + i], mean)
            for (d in 0 until DIM) sum += weights[i * DIM + d] * row[d]
        }
        return toScore(sum)
    }

    fun write(out: DataOutputStream) {
        out.writeInt(frames)
        out.writeFloat(bias)
        weights.forEach(out::writeFloat)
    }

    companion object {
        private const val DIM = FeatureExtractor.EMBEDDING_SIZE

        fun read(input: DataInputStream): PhraseClassifier {
            val frames = input.readInt()
            require(frames in 1..PersonalModel.MAX_FRAMES)
            val bias = input.readFloat()
            return PhraseClassifier(frames, FloatArray(frames * DIM) { input.readFloat() }, bias)
        }

        // What the classifier says, and the score of a comparison that is wrong about as rarely. From
        // simulations; see "Hearing a phrase over music" in docs/DEVELOPMENT.md.
        private val SAID = floatArrayOf(0f, 2f, 2.5f, 3f, 6f)
        private val SCORE = floatArrayOf(0f, 0.38f, 0.45f, 0.6f, 1f)

        private fun toScore(said: Float): Float {
            if (said <= SAID.first()) return 0f
            val next = SAID.indexOfFirst { it > said }
            if (next < 0) return 1f
            val share = (said - SAID[next - 1]) / (SAID[next] - SAID[next - 1])
            return SCORE[next - 1] + share * (SCORE[next] - SCORE[next - 1])
        }
    }
}

/** Other voices, and music: what a phrase has to be told apart from. See docs/tools/make_background.py. */
class Background(val speech: List<Array<FloatArray>>, val music: List<Array<FloatArray>>) {
    companion object {
        fun read(input: DataInputStream): Background {
            val speech = mutableListOf<Array<FloatArray>>()
            val music = mutableListOf<Array<FloatArray>>()
            repeat(input.readInt()) {
                val isSpeech = input.readByte().toInt() == 1
                val count = input.readInt()
                val step = input.readFloat()
                val bytes = ByteArray(FeatureExtractor.EMBEDDING_SIZE)
                val rows = Array(count) {
                    input.readFully(bytes)
                    FloatArray(bytes.size) { bytes[it] * step }
                }
                (if (isSpeech) speech else music) += rows
            }
            return Background(speech, music)
        }
    }
}

/**
 * Trains a [PhraseClassifier] on the phone: the recordings a little faster and slower, and under
 * quieter and louder music, against ordinary speech and music. Pure Kotlin.
 *
 * It takes a few seconds. [onStep] is called with the share that is done; what it throws ends the work.
 */
class ClassifierTrainer(
    private val background: Background,
    private val embed: (ShortArray) -> Array<FloatArray>,
    private val onStep: (Float) -> Unit = {},
) {
    /** Embeddings one after another, centred and normalised, and where in them examples begin. */
    private class Piece(val values: FloatArray, val starts: List<Int>)

    private val random = Random(SEED)

    /** [reading] is the ordinary speech that [model] was trained with. Null if the recordings are too short. */
    fun train(model: PersonalModel, samples: List<PhraseSample>, reading: ShortArray): PhraseClassifier? {
        val frames = min(MAX_FRAMES, model.templates.maxOf { it.size })
        val music = MadeUpMusic.make(MUSIC_PIECES, random)
        val phrase = mutableListOf<Piece>()
        val other = mutableListOf<Piece>()
        fun ends(rows: Array<FloatArray>, step: Int = 1) = frames - 1 until rows.size step step
        fun piece(rows: Array<FloatArray>, ends: Iterable<Int>) =
            Piece(flatten(rows), ends.map { (it - frames + 1) * DIM })

        val steps = samples.size * SPEEDS.size * (MUSIC_DB.size + 1f)
        var done = 0
        for (sample in samples) for (speed in SPEEDS) {
            val clip = stretch(sample.clip, speed)
            val from = (sample.voiceMs.first * PER_MS * speed).toInt()
            val to = (sample.voiceMs.last * PER_MS * speed).toInt().coerceAtMost(clip.size)
            val loud = rms(clip, from, to)
            for (db in listOf(null) + MUSIC_DB) {
                onStep(EMBEDDING_SHARE * done++ / steps)
                val rows = centre(embed(if (db == null) toShorts(clip) else over(clip, loud, music, db)), model.mean)
                val end = min(rows.size, ceil((sample.voiceMs.last * speed + 80) / FeatureExtractor.CHUNK_MS).toInt()) - 1
                phrase += piece(rows, ends(rows).filter { abs(it - end) <= 1 })
                other += piece(rows, ends(rows).filter { abs(it - end) >= CLEARLY_APART })
            }
        }
        if (phrase.all { it.starts.isEmpty() }) return null

        val read = FloatArray(reading.size) { reading[it].toFloat() }
        for (clip in listOf(reading, over(read, rms(read, 0, read.size), music, READING_DB))) {
            val rows = centre(embed(clip), model.mean)
            // The first second still contains the extractor's padding.
            other += piece(rows, ends(rows).filter { it >= frames + PADDING })
        }
        background.speech.forEach { other += piece(it, ends(it, STRIDE)) }
        background.music.forEach { rows -> other += piece(centre(rows, model.mean), ends(rows, STRIDE)) }
        return fit(frames, phrase, other)
    }

    /** Logistic regression with Adam; both sides count the same, however many examples they have. */
    private fun fit(frames: Int, phrase: List<Piece>, other: List<Piece>): PhraseClassifier {
        val size = frames * DIM
        val scale = 1 / sqrt(frames.toFloat())
        val sides = listOf(phrase to 1f, other to 0f).map { (pieces, truth) ->
            Triple(pieces, truth, 0.5f / pieces.sumOf { it.starts.size })
        }
        val weights = FloatArray(size)
        val slope = FloatArray(size + 1)
        val drift = FloatArray(size + 1)
        val spread = FloatArray(size + 1)
        var bias = 0f
        var driftLeft = 1f
        var spreadLeft = 1f
        for (round in 0 until ROUNDS) {
            onStep(EMBEDDING_SHARE + (1 - EMBEDDING_SHARE) * round / ROUNDS)
            for (i in 0 until size) slope[i] = WEIGHT_DECAY * weights[i]
            slope[size] = 0f
            for ((pieces, truth, share) in sides) for (piece in pieces) for (start in piece.starts) {
                val values = piece.values
                var sum = 0f
                for (i in 0 until size) sum += weights[i] * values[start + i]
                val error = share * (1 / (1 + exp(-(sum * scale + bias).coerceIn(-30f, 30f))) - truth)
                slope[size] += error
                val push = error * scale
                // Most examples are soon so clear that they no longer change anything.
                if (abs(push) > NOTHING) for (i in 0 until size) slope[i] += push * values[start + i]
            }
            driftLeft *= 0.9f
            spreadLeft *= 0.999f
            val rate = RATE * sqrt(1 - spreadLeft) / (1 - driftLeft)
            for (i in 0..size) {
                drift[i] = 0.9f * drift[i] + 0.1f * slope[i]
                spread[i] = 0.999f * spread[i] + 0.001f * slope[i] * slope[i]
                val change = rate * drift[i] / (sqrt(spread[i]) + 1e-8f)
                if (i < size) weights[i] -= change else bias -= change
            }
        }
        for (i in 0 until size) weights[i] *= scale
        return PhraseClassifier(frames, weights, bias)
    }

    /** [clip] with a random stretch of [music] behind it, the voice [db] louder than that. */
    private fun over(clip: FloatArray, loud: Float, music: FloatArray, db: Int): ShortArray {
        val level = loud / Math.pow(10.0, db / 20.0).toFloat()
        val start = random.nextInt(music.size)
        return toShorts(FloatArray(clip.size) { clip[it] + level * music[(start + it) % music.size] })
    }

    /** Turned down where it would be too loud for 16 bits. */
    private fun toShorts(clip: FloatArray): ShortArray {
        val peak = clip.maxOf { abs(it) }
        val level = if (peak > LOUDEST) LOUDEST / peak else 1f
        return ShortArray(clip.size) { (clip[it] * level).toInt().toShort() }
    }

    /** Plays [clip] faster or slower, by [length] times its length. */
    private fun stretch(clip: ShortArray, length: Float) = FloatArray((clip.size * length).toInt()) {
        val at = it / length
        val i = at.toInt().coerceAtMost(clip.size - 2)
        clip[i] + (at - i) * (clip[i + 1] - clip[i])
    }

    private fun rms(clip: FloatArray, from: Int, to: Int): Float {
        var sum = 0.0
        for (i in from until to) sum += clip[i] * clip[i]
        return sqrt(sum / (to - from).coerceAtLeast(1)).toFloat()
    }

    private fun centre(rows: Array<FloatArray>, mean: FloatArray) = Array(rows.size) { PersonalModel.normalize(rows[it], mean) }

    private fun flatten(rows: Array<FloatArray>) =
        FloatArray(rows.size * DIM).also { flat -> rows.forEachIndexed { i, row -> row.copyInto(flat, i * DIM) } }

    private companion object {
        const val SEED = 7L
        const val DIM = FeatureExtractor.EMBEDDING_SIZE
        const val PER_MS = FeatureExtractor.SAMPLE_RATE / 1000
        const val MAX_FRAMES = 16
        const val MUSIC_PIECES = 10
        const val READING_DB = 5
        const val CLEARLY_APART = 5 // embeddings from the end of the phrase
        const val PADDING = 11 // embeddings
        const val STRIDE = 5
        const val LOUDEST = 30_000f

        const val ROUNDS = 200
        const val RATE = 0.05f
        const val WEIGHT_DECAY = 1e-3f
        const val NOTHING = 1e-9f

        /** Roughly how much of the time goes into embeddings. */
        const val EMBEDDING_SHARE = 0.7f
        val SPEEDS = floatArrayOf(1f, 0.9f, 1.1f)
        val MUSIC_DB = listOf(10, 4, 0, -3)
    }
}
