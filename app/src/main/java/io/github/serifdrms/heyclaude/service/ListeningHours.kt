package io.github.serifdrms.heyclaude.service

import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * The part of each day in which the app listens. Both ends are minutes since midnight; it may run
 * past midnight, and two equal ends mean the whole day.
 */
data class ListeningHours(val from: Int, val until: Int) {

    fun contains(time: LocalTime): Boolean {
        val minute = time.hour * 60 + time.minute
        return when {
            from == until -> true
            from < until -> minute in from until until
            else -> minute >= from || minute < until
        }
    }

    /** When they next begin. */
    fun nextStart(now: ZonedDateTime): ZonedDateTime = next(from, now)

    /** When they next end, or null if they never do. */
    fun nextEnd(now: ZonedDateTime): ZonedDateTime? = if (from == until) null else next(until, now)

    private fun next(minute: Int, now: ZonedDateTime): ZonedDateTime {
        val time = LocalTime.of(minute / 60, minute % 60)
        val today = now.with(time)
        return if (today.isAfter(now)) today else now.plusDays(1).with(time)
    }
}
