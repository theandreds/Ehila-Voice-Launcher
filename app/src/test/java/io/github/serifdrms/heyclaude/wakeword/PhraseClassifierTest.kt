package io.github.serifdrms.heyclaude.wakeword

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PhraseClassifierTest {

    private val size = FeatureExtractor.EMBEDDING_SIZE
    private val random = Random(7)
    private val sounds = Array(4) { noise(size) }

    private fun noise(count: Int) = FloatArray(count) { random.nextFloat() * 2 - 1 }

    /** Stands in for the feature models: the loudness of a chunk picks one of the sounds, plus chance. */
    private fun embed(clip: ShortArray) = Array(clip.size / FeatureExtractor.CHUNK_SAMPLES) { i ->
        val level = clip[i * FeatureExtractor.CHUNK_SAMPLES + 40].toInt()
        val sound = sounds[(level / 1000).coerceIn(0, 3)]
        FloatArray(size) { sound[it] + random.nextFloat() * 0.6f }
    }

    /** One second of quiet, a phrase of three sounds, and quiet again. */
    private fun clip() = ShortArray(FeatureExtractor.CHUNK_SAMPLES * 34) {
        when (it / FeatureExtractor.CHUNK_SAMPLES) {
            in 13..15 -> 1500
            in 16..18 -> 2500
            in 19..21 -> 3500
            else -> 10
        }
    }

    private fun sample(): PhraseSample {
        val clip = clip()
        return PhraseSample(embed(clip), 13..21, clip, 1040..1700)
    }

    private val samples = List(5) { sample() }
    private val reading = ShortArray(FeatureExtractor.CHUNK_SAMPLES * 80) { ((it / 3840) * 1000 % 3900).toShort() }
    private val model = PersonalTrainer.train("Ciao", samples, embed(reading)).model
    private val background = Background(listOf(Array(40) { noise(size) }), listOf(Array(40) { noise(size) }))

    @Test
    fun learnsThePhrase() {
        val steps = mutableListOf<Float>()
        val classifier = ClassifierTrainer(background, ::embed, steps::add).train(model, samples, reading)!!
        fun score(rows: Array<FloatArray>) = classifier.score(rows, model.mean)
        assertTrue(score(embed(clip()).copyOfRange(0, 22)) > 0.45f)
        assertTrue(score(Array(20) { noise(size) }) < 0.38f)
        assertEquals(steps.sorted(), steps)
        assertTrue(steps.last() in 0.9f..1f)

        // The better of the two scores counts, and it stays the same once saved.
        val both = model.with(classifier)
        val bytes = ByteArrayOutputStream().also { both.write(DataOutputStream(it)) }.toByteArray()
        fun input() = DataInputStream(ByteArrayInputStream(bytes))
        val heard = embed(clip()).copyOfRange(0, 22)
        assertEquals(maxOf(model.score(heard), score(heard)), PersonalModel.read(input()).score(heard), 0f)
        assertEquals("Ciao" to true, PersonalModel.readHead(input()))
    }

    @Test
    fun whatTheStepThrowsEndsTheWork() {
        assertThrows(IllegalStateException::class.java) {
            ClassifierTrainer(background, ::embed) { error("Gone back") }.train(model, samples, reading)
        }
    }

    @Test
    fun theBundledBackgroundIsWhole() {
        val file = File("src/main/assets/${ModelCatalog.background.path}")
        val input = DataInputStream(file.inputStream().buffered())
        val background = Background.read(input)
        assertEquals(-1, input.read())
        assertEquals(16, background.speech.size)
        assertEquals(40, background.music.size)
    }
}
