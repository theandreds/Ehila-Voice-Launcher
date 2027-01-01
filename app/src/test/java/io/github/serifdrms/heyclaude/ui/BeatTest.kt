package io.github.serifdrms.heyclaude.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BeatTest {

    /** The frames of one second, never quite evenly apart, in which something of this [tempo] moves. */
    private fun steps(beat: Beat, hertz: Int, tempo: Tempo): List<Int> = (1..hertz).filter { i ->
        beat.isDue(5_000_000_000L + i * 1_000_000_000L / hertz + (i % 3) * 50_000L, tempo)
    }

    @Test
    fun fastDisplaysGetPausesInBetween() {
        assertEquals(120, steps(Beat(), 120, Tempo.FULL).size)
        assertEquals(60, steps(Beat(), 120, Tempo.LIVELY).size)
        assertEquals(30, steps(Beat(), 120, Tempo.CALM).size)
        assertEquals(60, steps(Beat(), 60, Tempo.LIVELY).size)
        assertEquals(30, steps(Beat(), 60, Tempo.CALM).size)
    }

    @Test
    fun whatIsCalmMovesTogetherWithWhatIsLively() {
        val calm = steps(Beat(), 120, Tempo.CALM)
        assertTrue(steps(Beat(), 120, Tempo.LIVELY).containsAll(calm))
    }

    @Test
    fun everyoneAskingInTheSameFrameGetsTheSameAnswer() {
        val beat = Beat()
        for (i in 1..120) {
            val now = 1_000_000_000L + i * 8_333_333L
            assertEquals(beat.isDue(now, Tempo.CALM), beat.isDue(now, Tempo.CALM))
        }
    }
}
