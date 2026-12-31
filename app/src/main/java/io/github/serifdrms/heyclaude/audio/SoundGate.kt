package io.github.serifdrms.heyclaude.audio

import kotlin.math.max

/**
 * Saves battery by holding audio back while the room is quiet, so the neural networks only run
 * when there is something to hear. The last second is kept and handed over when sound starts,
 * so the beginning of the phrase is never lost.
 */
class SoundGate {

    private val held = ArrayDeque<ShortArray>(KEEP + 1)
    private var floor = Float.MAX_VALUE
    private var openFor = HOLD

    fun reset() {
        held.clear()
        floor = Float.MAX_VALUE
        openFor = HOLD
    }

    /** Returns the chunks to analyse now, oldest first; empty while it's quiet. */
    fun pass(chunk: ShortArray): List<ShortArray> {
        val level = rms(chunk)
        // Follows the background noise: quickly down, slowly up.
        floor = when {
            floor == Float.MAX_VALUE -> level
            level < floor -> floor * 0.7f + level * 0.3f
            else -> max(floor, 1f) * 1.005f
        }
        if (level > max(floor * 1.35f, MIN_LEVEL)) openFor = HOLD else if (openFor > 0) openFor--

        if (openFor == 0) {
            held.addLast(chunk.copyOf())
            while (held.size > KEEP) held.removeFirst()
            return emptyList()
        }
        if (held.isEmpty()) return listOf(chunk)
        val out = held.toList() + chunk
        held.clear()
        return out
    }

    private companion object {
        const val KEEP = 12 // about one second
        const val HOLD = 15 // 1.2 s of quiet before closing
        const val MIN_LEVEL = 20f
    }
}
