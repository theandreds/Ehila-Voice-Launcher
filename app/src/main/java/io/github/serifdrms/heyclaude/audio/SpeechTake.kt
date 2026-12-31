package io.github.serifdrms.heyclaude.audio

import io.github.serifdrms.heyclaude.wakeword.FeatureExtractor
import kotlin.math.max

/**
 * Cuts what somebody says out of a stream of 80 ms chunks. It goes by the voice, not by a clock:
 * a take begins when the voice stands out from the room and ends with a pause.
 *
 * [leastVoiceMs] is how much voice a take needs before a pause of [pauseMs] can end it.
 * [longestMs] ends it in any case, for example if a fan was switched on. Pure Kotlin.
 */
class SpeechTake(private val leastVoiceMs: Int, private val pauseMs: Int, private val longestMs: Int) {

    private val held = ArrayDeque<ShortArray>()
    private var floor = Float.MAX_VALUE
    private var skip = TAP
    private var begun = false
    private var inARow = 0

    /** Voice heard in the current take, without the longer pauses. */
    var voiceMs = 0
        private set

    /** Time since there was last a voice. */
    var quietMs = 0
        private set

    /** Returns the whole take, with a moment of room before it, once it is complete. */
    fun add(chunk: ShortArray): ShortArray? {
        if (skip > 0) {
            skip-- // The tap on the button can be heard here.
            return null
        }
        held.addLast(chunk.copyOf())
        if (isVoice(rms(chunk))) {
            quietMs = 0
            if (++inARow >= 2) begun = true
        } else {
            quietMs += CHUNK_MS
            inARow = 0
        }
        // The gaps between syllables belong to the voice.
        if (quietMs <= GAP_MS) voiceMs += CHUNK_MS

        if (!begun) {
            while (held.size > BEFORE) held.removeFirst()
            if (quietMs > GAP_MS) voiceMs = 0
            return null
        }
        val tooLong = held.size * CHUNK_MS >= longestMs
        if (quietMs < pauseMs && !tooLong) return null
        if (voiceMs < CLICK_MS) {
            restart() // Something fell over.
            return null
        }
        if (voiceMs < leastVoiceMs && !tooLong) return null

        val take = ShortArray(held.sumOf { it.size })
        held.fold(0) { at, piece -> piece.copyInto(take, at); at + piece.size }
        restart()
        return take
    }

    /** What has just been heard also leads into the next take. */
    private fun restart() {
        begun = false
        voiceMs = 0
        while (held.size > quietMs / CHUNK_MS) held.removeFirst()
    }

    private fun isVoice(level: Float): Boolean {
        val voice = level > max(floor * 1.9f, MIN_LEVEL)
        // Follows the room: quickly down, slowly up, and hardly at all while somebody speaks.
        floor = when {
            floor == Float.MAX_VALUE -> level
            level < floor -> (floor + level) / 2
            else -> max(floor, 1f) * if (voice) 1.002f else 1.02f
        }
        return voice
    }

    private companion object {
        const val CHUNK_MS = FeatureExtractor.CHUNK_MS
        const val TAP = 4 // chunks
        const val BEFORE = 14 // chunks, a little over a second
        const val GAP_MS = 240
        const val CLICK_MS = 480
        const val MIN_LEVEL = 90f
    }
}
