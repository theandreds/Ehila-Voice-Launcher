package io.github.serifdrms.heyclaude.audio

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

/**
 * Guesses how far somebody has come in reading [text] aloud. It doesn't know what is said: it counts
 * the time there is a voice, and at every pause it looks again which full stops and commas all the
 * pauses so far fit best, and how fast this person reads. Pure Kotlin.
 */
class ReadingGuide(private val text: String) {

    /** Where a word is in the text, and how much is said before it, in letters. */
    private class Word(val start: Int, val end: Int, val begins: Float)

    private class Stop(val at: Float, val isSentence: Boolean)

    private val words = mutableListOf<Word>()
    private val stops = mutableListOf<Stop>()
    private val length: Float

    private var heardMs = 0
    private var pausing = false

    /** How much voice there was before each pause. */
    private val pauses = mutableListOf<Int>()

    // The last place that is known, and the speed from there on.
    private var place = 0f
    private var placeMs = 0
    private var pace = USUAL_PACE
    private var reached = 0f

    init {
        var sum = 0f
        var begin = 0f
        var start = 0
        text.forEachIndexed { i, letter ->
            if (letter.isLetterOrDigit()) sum += if (letter.isIdeographic()) SIGN else 1f
            val last = i == text.lastIndex
            val isStop = letter in SENTENCE || letter in COMMA
            if (letter.isIdeographic() || letter.isWhitespace() || isStop || last) {
                if (sum > begin) {
                    words += Word(start, i + 1, begin)
                    start = i + 1
                    if (!letter.isIdeographic()) sum += 1f
                    begin = sum
                } else if (words.isNotEmpty() && !letter.isWhitespace()) {
                    // A full stop belongs to the word before it.
                    words[words.lastIndex] = Word(words.last().start, i + 1, words.last().begins)
                    start = i + 1
                }
            }
            if ((isStop || last) && sum > (stops.lastOrNull()?.at ?: 0f)) stops += Stop(sum, letter in SENTENCE || last)
        }
        length = sum.coerceAtLeast(1f)
    }

    /** The share of the text that was read, from 0 to 1. Never goes back. */
    val progress: Float get() = reached / length

    /**
     * The place in the text that is being read, also in the middle of a word. A little ahead, since what
     * shows it runs after it, but not past a full stop that wasn't reached yet.
     */
    val spot: Float
        get() {
            if (heardMs == 0) return 0f
            val stop = stops.firstOrNull { it.isSentence && it.at >= reached }?.at ?: length
            val at = (reached + AHEAD).coerceAtMost(stop)
            val i = words.indexOfLast { it.begins < at }
            if (i < 0) return 0f
            val word = words[i]
            val next = words.getOrNull(i + 1)?.begins ?: length
            return word.start + (word.end - word.start) * ((at - word.begins) / (next - word.begins)).coerceAtMost(1f)
        }

    /** Takes in what a [SpeechTake] knows after each chunk. */
    fun follow(voiceMs: Int, quietMs: Int) {
        if (voiceMs < heardMs) restart() // It wasn't a voice after all.
        heardMs = voiceMs
        if (heardMs == 0) return
        if (quietMs < PAUSE_MS) {
            pausing = false
            reached = max(reached, guess())
        } else {
            if (!pausing) pauses += heardMs
            // The pause at the very end is the longest, so a pause is only taken for it after a while.
            if (!pausing || quietMs == END_PAUSE_MS) align(mayEnd = quietMs >= END_PAUSE_MS)
            pausing = true
            reached = max(reached, place)
        }
    }

    private fun restart() {
        pauses.clear()
        place = 0f
        placeMs = 0
        pace = USUAL_PACE
        reached = 0f
    }

    /** Going on at the same speed, but hardly past a full stop without a pause: most people make one there. */
    private fun guess(): Float {
        val straight = place + pace * (heardMs - placeMs)
        val stop = stops.firstOrNull { it.isSentence && it.at > place } ?: return place
        if (straight < stop.at) return straight
        val waiting = (straight - stop.at) / (stop.at - place)
        return if (waiting < PATIENCE || stop.at >= length) stop.at - LAST_LETTER else straight.coerceAtMost(length - LAST_LETTER)
    }

    /** Tries every speed and every way to lay the pauses on the stops, and keeps what fits best. */
    private fun align(mayEnd: Boolean) {
        val marks = listOf(Stop(0f, true)) + if (mayEnd) stops else stops.dropLast(1)
        val times = listOf(0) + pauses
        var best = Float.MAX_VALUE
        for (factor in PACES) {
            val speed = USUAL_PACE * factor
            // The cost of the best way so far in which a pause lies on a stop.
            val costs = Array(times.size) { FloatArray(marks.size) { Float.MAX_VALUE } }
            costs[0][0] = UNUSUAL * abs(ln(factor))
            for (t in times.indices) {
                for (m in marks.indices) {
                    if (t > 0 && m > 0) {
                        for (t0 in 0 until t) {
                            var passed = 0f
                            for (m0 in m - 1 downTo 0) {
                                if (costs[t0][m0] < Float.MAX_VALUE) {
                                    val told = speed * (times[t] - times[t0]) + SLACK
                                    val cost = costs[t0][m0] + (t - t0 - 1) * ODD_PAUSE + passed +
                                        abs(ln((marks[m].at - marks[m0].at + SLACK) / told))
                                    if (cost < costs[t][m]) costs[t][m] = cost
                                }
                                passed += if (marks[m0].isSentence) NO_PAUSE else NO_PAUSE_AT_COMMA
                            }
                        }
                    }
                    val total = costs[t][m] + (times.lastIndex - t) * ODD_PAUSE
                    if (costs[t][m] < Float.MAX_VALUE && total < best) {
                        best = total
                        place = marks[m].at
                        placeMs = times[t]
                        pace = speed
                    }
                }
            }
        }
    }

    private companion object {
        const val SENTENCE = ".!?…。！？"
        const val COMMA = ",;:，；：、"

        /** A Chinese character takes about as long as three letters. */
        const val SIGN = 3f

        /** Letters a millisecond. */
        const val USUAL_PACE = 0.014f
        val PACES = floatArrayOf(0.6f, 0.7f, 0.8f, 0.9f, 1f, 1.1f, 1.2f, 1.35f, 1.5f, 1.7f)
        const val PAUSE_MS = 240
        const val END_PAUSE_MS = 720
        const val PATIENCE = 0.5f
        const val LAST_LETTER = 1f
        const val AHEAD = 4f
        const val SLACK = 5f

        // What speaks against a way to lay the pauses on the stops.
        const val UNUSUAL = 0.6f
        const val ODD_PAUSE = 0.5f
        const val NO_PAUSE = 0.4f
        const val NO_PAUSE_AT_COMMA = 0.1f
    }
}

private fun Char.isIdeographic() = Character.isIdeographic(code)
