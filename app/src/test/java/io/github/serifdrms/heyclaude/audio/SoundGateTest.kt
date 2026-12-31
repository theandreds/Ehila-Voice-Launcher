package io.github.serifdrms.heyclaude.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundGateTest {

    private fun chunk(level: Int) = ShortArray(1280) { if (it % 2 == 0) level.toShort() else (-level).toShort() }

    /** A gate that has heard enough quiet to have closed. */
    private fun closed() = SoundGate().apply { repeat(60) { pass(chunk(10)) } }

    @Test
    fun startsOpenSoNothingIsMissed() {
        assertEquals(1, SoundGate().pass(chunk(10)).size)
    }

    @Test
    fun holdsQuietBack() {
        assertTrue(closed().pass(chunk(10)).isEmpty())
    }

    @Test
    fun soundBringsBackTheSecondBeforeIt() {
        val gate = closed()
        val out = gate.pass(chunk(2000))
        assertEquals(13, out.size)
        assertEquals(2000, out.last()[0].toInt())
        assertEquals(10, out.first()[0].toInt())
        assertEquals(1, gate.pass(chunk(2000)).size)
    }

    @Test
    fun heldAudioIsCopiedBecauseTheBufferIsReused() {
        val gate = closed()
        val buffer = chunk(10)
        gate.pass(buffer)
        buffer.fill(0)
        assertTrue(gate.pass(chunk(2000)).all { it[0].toInt() != 0 })
    }
}
