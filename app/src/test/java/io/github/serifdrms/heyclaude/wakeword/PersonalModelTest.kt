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
    private val trained = PersonalTrainer.train("Ciao", List(5) { PhraseSample(said.again(), 0..9) }, rows(60))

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
        assertEquals("Ciao", PersonalModel.readPhrase(DataInputStream(ByteArrayInputStream(bytes))))
    }
}
