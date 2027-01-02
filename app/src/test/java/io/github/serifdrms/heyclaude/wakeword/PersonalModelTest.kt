package io.github.serifdrms.heyclaude.wakeword

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalModelTest {

    private val random = Random(7)

    private fun rows(count: Int) =
        Array(count) { FloatArray(FeatureExtractor.EMBEDDING_SIZE) { random.nextFloat() * 2 - 1 } }

    /** The same rows with small differences, as when somebody repeats themselves. */
    private fun Array<FloatArray>.again() =
        Array(size) { row -> FloatArray(this[row].size) { this[row][it] + random.nextFloat() * 0.2f } }

    private val said = rows(10)
    private val trained = PersonalTrainer.train("Ciao", List(5) { PhraseSample(said.again(), 0..9, ShortArray(0), 0..0) }, rows(60))

    @Test
    fun knowsThePhraseFromOtherSpeech() {
        assertEquals(TrainingQuality.GOOD, trained.quality)
        assertTrue(trained.model.score(rows(6) + said.again()) > 0.6f)
        assertTrue(trained.model.score(rows(16)) < 0.4f)
    }

    @Test
    fun survivesSavingAndLoading() {
        val bytes = ByteArrayOutputStream().also { trained.model.write(DataOutputStream(it)) }.toByteArray()
        val loaded = PersonalModel.read(DataInputStream(ByteArrayInputStream(bytes)))
        val live = rows(6) + said.again()
        assertEquals("Ciao", loaded.phrase)
        assertEquals(trained.model.score(live), loaded.score(live), 0f)
        assertEquals("Ciao" to false, PersonalModel.readHead(DataInputStream(ByteArrayInputStream(bytes))))
    }

    @Test
    fun rememberingTheLastWindowChangesNoScore() {
        val speech = rows(20) + said.again() + rows(20)
        fun fresh() = with(trained.model) { PersonalModel(phrase, mean, templates, cutoff) }
        val size = trained.model.inputFrames
        // Chunk by chunk, then from the start again, as after a pause.
        for (end in (size..speech.size) + (size..speech.size step 3)) {
            val window = speech.copyOfRange(end - size, end)
            assertEquals(fresh().distance(window), trained.model.distance(window), 0f)
        }
    }
}
