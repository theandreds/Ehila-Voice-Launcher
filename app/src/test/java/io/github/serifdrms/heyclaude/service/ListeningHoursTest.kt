package io.github.serifdrms.heyclaude.service

import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningHoursTest {

    private val day = ListeningHours(7 * 60, 23 * 60)
    private val night = ListeningHours(22 * 60, 6 * 60 + 30)

    private fun at(text: String) = ZonedDateTime.parse("${text}[Europe/Rome]")

    @Test
    fun startsOnTheMinuteAndEndsBeforeIt() {
        assertFalse(day.contains(LocalTime.of(6, 59)))
        assertTrue(day.contains(LocalTime.of(7, 0)))
        assertTrue(day.contains(LocalTime.of(22, 59)))
        assertFalse(day.contains(LocalTime.of(23, 0)))
    }

    @Test
    fun mayRunPastMidnight() {
        assertTrue(night.contains(LocalTime.of(23, 0)))
        assertTrue(night.contains(LocalTime.of(0, 0)))
        assertFalse(night.contains(LocalTime.of(6, 30)))
        assertFalse(night.contains(LocalTime.of(12, 0)))
    }

    @Test
    fun equalEndsMeanTheWholeDay() {
        val always = ListeningHours(480, 480)
        assertTrue(always.contains(LocalTime.of(8, 0)))
        assertTrue(always.contains(LocalTime.of(7, 59)))
        assertNull(always.nextEnd(at("2027-01-01T12:00:00+01:00")))
    }

    @Test
    fun findsTheNextChange() {
        assertEquals(at("2027-01-01T23:00:00+01:00"), day.nextEnd(at("2027-01-01T12:00:00+01:00")))
        assertEquals(at("2027-01-02T07:00:00+01:00"), day.nextStart(at("2027-01-01T23:00:00+01:00")))
        assertEquals(at("2027-01-02T07:00:00+01:00"), day.nextStart(at("2027-01-02T00:30:00+01:00")))
    }

    @Test
    fun keepsTheTimeOnTheClockWhenSummerTimeBegins() {
        assertEquals(at("2027-03-28T07:00:00+02:00"), day.nextStart(at("2027-03-27T23:30:00+01:00")))
    }
}
