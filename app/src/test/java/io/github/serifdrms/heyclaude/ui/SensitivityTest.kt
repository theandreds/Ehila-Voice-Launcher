package io.github.serifdrms.heyclaude.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitivityTest {
    private val last = 6

    @Test
    fun `rests exactly on every level`() {
        for (level in 0..last) assertEquals(level.toFloat(), give(level.toFloat(), last), 0f)
    }

    @Test
    fun `clings to a level until the finger is well on its way`() {
        assertTrue(give(3.2f, last) < 3.1f)
        assertTrue(give(3.8f, last) > 3.9f)
    }

    @Test
    fun `never runs against the finger and never jumps`() {
        var before = give(-1.5f, last)
        for (i in -149..(last * 100 + 150)) {
            val now = give(i / 100f, last)
            assertTrue("at $i", now >= before && now - before < 0.03f)
            before = now
        }
    }

    @Test
    fun `gives only a little past the ends`() {
        assertTrue(give(-1.5f, last) > -0.35f)
        assertTrue(give(last + 1.5f, last) < last + 0.35f)
    }
}
