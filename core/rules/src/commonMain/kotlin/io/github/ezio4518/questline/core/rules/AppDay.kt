package io.github.ezio4518.questline.core.rules

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/** A day of the app. It begins at [startsAt] on [date], and ends at that time on the next one. */
data class AppDay(val date: LocalDate, val startsAt: LocalTime) {
    /**
     * The date in the calendar when it is [time] on this day. A time before the start belongs to
     * the night after the day, as in "at 01:00" on Thursday.
     */
    fun dateAt(time: LocalTime): LocalDate =
        if (time < startsAt) date.plus(1, DateTimeUnit.DAY) else date
}
