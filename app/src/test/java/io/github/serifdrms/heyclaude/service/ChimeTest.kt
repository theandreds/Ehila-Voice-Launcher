package io.github.serifdrms.heyclaude.service

import android.media.AudioManager
import io.github.serifdrms.heyclaude.settings.SoundMode
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChimeTest {

    private val normal = AudioManager.RINGER_MODE_NORMAL
    private val silent = AudioManager.RINGER_MODE_SILENT
    private val vibrate = AudioManager.RINGER_MODE_VIBRATE

    @Test
    fun `plays only where it was chosen`() {
        for (inCar in listOf(true, false)) assertFalse(Chime.isWanted(SoundMode.OFF, inCar, normal))
        assertTrue(Chime.isWanted(SoundMode.CAR, inCar = true, normal))
        assertFalse(Chime.isWanted(SoundMode.CAR, inCar = false, normal))
        assertTrue(Chime.isWanted(SoundMode.ALWAYS, inCar = false, normal))
    }

    @Test
    fun `a silent phone stays silent except in the car`() {
        for (ringer in listOf(silent, vibrate)) {
            assertFalse(Chime.isWanted(SoundMode.ALWAYS, inCar = false, ringer))
            assertTrue(Chime.isWanted(SoundMode.ALWAYS, inCar = true, ringer))
            assertTrue(Chime.isWanted(SoundMode.CAR, inCar = true, ringer))
        }
    }

    @Test
    fun `is short, loud enough and doesn't click`() {
        val samples = Chime.samples()
        assertEquals(44_100 * Chime.lengthMs / 1000, samples.size)
        assertTrue(Chime.lengthMs <= 200)
        assertEquals(0, samples.first().toInt())
        assertEquals(0, samples.last().toInt())
        assertTrue(samples.maxOf { abs(it.toInt()) } > Short.MAX_VALUE / 2)
        // A jump between neighbours is what clicks; this is the steepest the higher note gets.
        assertTrue(samples.toList().zipWithNext { a, b -> abs(a - b) }.max() < 3_500)
    }
}
