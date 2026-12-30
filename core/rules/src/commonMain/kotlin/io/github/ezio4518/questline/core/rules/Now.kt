package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Settings
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * One reading of the clock. The rules never look at a clock themselves, so a test can pick any
 * moment and every rule in one decision sees the same one.
 */
data class Now(val instant: Instant, val zone: TimeZone, val dayBoundary: LocalTime) {
    /**
     * The app's day. At 02:00 on Friday with a 04:00 boundary it is still Thursday.
     *
     * It compares instants and not clock times, so the day can't flip back when the clocks do.
     */
    val today: LocalDate = instant.toLocalDateTime(zone).date.let { date ->
        if (instant >= dayStart(date)) date else date.minus(1, DateTimeUnit.DAY)
    }

    /** [today], for those who need its start too. */
    val day: AppDay get() = AppDay(today, dayBoundary)

    val tomorrow: LocalDate
        get() = today.plus(1, DateTimeUnit.DAY)

    /** When [today] began. */
    val dayStart: Instant
        get() = dayStart(today)

    /** When the next rollover is due. */
    val nextDayStart: Instant
        get() = dayStart(tomorrow)

    /** The same moment with another start of the day. Null when it leaves the user in [today]. */
    fun inAnotherDayWith(dayBoundary: LocalTime): Now? =
        copy(dayBoundary = dayBoundary).takeIf { it.today != today }

    /** The app's day of [past]. It is [today] for null, and never later than that. */
    internal fun dayOf(past: Instant?): LocalDate =
        copy(instant = minOf(past ?: instant, instant)).today

    /** When [time] is on the app's day [date], which can be the night after it. */
    fun instantAt(date: LocalDate, time: LocalTime): Instant =
        AppDay(date, dayBoundary).dateAt(time).atTime(time).toInstant(zone)

    /**
     * When [today] ends for the user, going by [settings]. Somebody can go to bed after the day
     * boundary, but then the next day has already begun.
     */
    fun bedtime(settings: Settings): Instant {
        val date = if (settings.sleepsAfterMidnight) tomorrow else today
        return minOf(date.atTime(settings.sleep).toInstant(zone), nextDayStart)
    }

    /** Whether the user sleeps, going by [settings]. */
    fun isNight(settings: Settings): Boolean {
        val wake = instantAt(today, settings.wake)
        val sleep = instantAt(today, settings.sleep)
        return if (wake < sleep) instant !in wake..<sleep else instant in sleep..<wake
    }

    internal fun dayStart(date: LocalDate): Instant = date.atTime(dayBoundary).toInstant(zone)
}

/** A day of the user goes from wake to sleep, so an earlier clock time is on the next date. */
internal val Settings.sleepsAfterMidnight: Boolean get() = sleep <= wake
