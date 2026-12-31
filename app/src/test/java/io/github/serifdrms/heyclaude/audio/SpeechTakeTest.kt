package io.github.serifdrms.heyclaude.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTakeTest {

    private val quiet = 20
    private val voice = 1500

    private fun chunk(level: Int) = ShortArray(1280) { if (it % 2 == 0) level.toShort() else (-level).toShort() }

    /** Plays (level, chunks) after each other and returns the takes. */
    private fun SpeechTake.play(vararg parts: Pair<Int, Int>): List<ShortArray> =
        parts.flatMap { (level, count) -> (0 until count).mapNotNull { add(chunk(level)) } }

    private fun phrase() = SpeechTake(leastVoiceMs = 480, pauseMs = 640, longestMs = 4_000)

    @Test
    fun aPauseEndsATakeHoweverLongItTakesToBegin() {
        val takes = phrase().play(quiet to 60, voice to 8, quiet to 12)
        assertEquals(1, takes.size)
        // A second before, the phrase itself, and the pause that ended it.
        assertTrue(takes[0].size / 1280 in 8 + 8 + 8..8 + 8 + 15)
    }

    @Test
    fun severalTakesInOneGo() {
        val said = arrayOf(quiet to 15, voice to 8)
        assertEquals(5, phrase().play(*said, *said, *said, *said, *said, quiet to 10).size)
    }

    @Test
    fun aBumpIsNotATake() {
        assertEquals(0, phrase().play(quiet to 20, voice to 1, quiet to 20, voice to 2, quiet to 20).size)
    }

    @Test
    fun aShortPauseBelongsToTheTake() {
        assertEquals(1, phrase().play(quiet to 20, voice to 4, quiet to 5, voice to 4, quiet to 10).size)
    }

    @Test
    fun aReadingWaitsForEnoughVoice() {
        val reading = SpeechTake(leastVoiceMs = 6_000, pauseMs = 1_200, longestMs = 40_000)
        assertEquals(0, reading.play(quiet to 20, voice to 40, quiet to 20).size)
        assertEquals(1, reading.play(voice to 40, quiet to 16).size)
    }

    @Test
    fun endlessNoiseEndsToo() {
        assertTrue(phrase().play(quiet to 20, voice to 60).isNotEmpty())
    }
}
