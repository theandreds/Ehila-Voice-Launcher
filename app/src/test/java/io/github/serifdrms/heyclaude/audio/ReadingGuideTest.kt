package io.github.serifdrms.heyclaude.audio

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingGuideTest {

    private val sentences = listOf("This morning I had breakfast, then went out.", " The weather was nice.", " Tomorrow I would like to see a friend.")
    private val text = sentences.joinToString("")
    private val guide = ReadingGuide(text)
    private var voice = 0

    /** Says [sentence] at [pace] letters a second and then pauses, as [SpeechTake] reports it. */
    private fun ReadingGuide.hear(sentence: String, pace: Int, pauseMs: Int = 560) {
        repeat(sentence.length * 1000 / pace / 80) {
            voice += 80
            follow(voice, 0)
        }
        for (quiet in 80..pauseMs step 80) {
            if (quiet <= 240) voice += 80
            follow(voice, quiet)
        }
    }

    @Test
    fun isAtMostAWordOffWhereASentenceEnds() {
        for (pace in listOf(11, 14, 18)) {
            val guide = ReadingGuide(text)
            assertEquals(0f, guide.spot, 0f)
            voice = 0
            var at = 0
            for ((i, sentence) in sentences.withIndex()) {
                guide.hear(sentence, pace, pauseMs = if (i == sentences.lastIndex) 1200 else 560)
                at += sentence.length
                assertTrue("pace $pace, sentence $i: ${guide.spot}, not $at", abs(guide.spot - at) <= WORD)
            }
            assertEquals(1f, guide.progress, 0f)
            assertEquals(text.length.toFloat(), guide.spot, 0f)
        }
    }

    @Test
    fun neitherGoesBackNorIsFullBeforeTheEnd() {
        var before = 0f
        // Far too slow, and without any pause.
        repeat(300) {
            voice += 80
            guide.follow(voice, 0)
            assertTrue(guide.progress >= before && guide.progress < 1f)
            before = guide.progress
        }
    }

    @Test
    fun startsAgainAfterANoiseThatWasNoVoice() {
        guide.hear("Hm", 4)
        assertTrue(guide.spot > 0)
        guide.follow(0, 0)
        assertEquals(0f, guide.spot, 0f)
    }

    @Test
    fun takesChineseSignBySign() {
        val guide = ReadingGuide("今天早上我吃了早饭，然后出门买东西。")
        guide.follow(500, 0)
        assertTrue(guide.spot in 1f..4f)
    }

    private companion object {
        const val WORD = 6
    }
}
