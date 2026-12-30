package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.rules.AppDay
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

private val MIDNIGHT = LocalTime(0, 0)

/**
 * The time of an event as [date] sees it: `2:00 – 2:45 pm`, `10:00 pm – Sat 6:00 am` on its first
 * day of two, and `Until 6:00 am` on the last one. An evening goes on after midnight, so [date] can
 * be the day before the [start]: `Sat 1:00 – 2:00 am`.
 */
fun eventTimeText(
    start: LocalDateTime,
    end: LocalDateTime,
    date: LocalDate,
    style: ClockStyle
): String {
    if (start.date > date) {
        return "${start.date.shortAfter(date)} ${eventTimeText(start, end, start.date, style)}"
    }
    val endsAtMidnight = end.time == MIDNIGHT && end.date == date.plus(1, DateTimeUnit.DAY)
    val endsHere = end.date == date || endsAtMidnight
    val endText = if (endsHere) end.time.text(style) else end.textAfter(date, style)
    return when {
        start.date < date -> "Until $endText"
        endsHere -> timeRangeText(start.time, end.time, style)
        else -> "${start.time.text(style)} – $endText"
    }
}

/**
 * When a reminder rings on [day]: `7:00 pm`, or `Sat 3:00 am` in the night after a Friday.
 *
 * @param day null for a task without one, which never rings.
 */
fun LocalTime.textOn(day: AppDay?, style: ClockStyle): String {
    val date = day?.dateAt(this)
    if (date == null || date == day.date) return text(style)
    return date.atTime(this).textAfter(day.date, style)
}

private fun LocalDateTime.textAfter(day: LocalDate, style: ClockStyle) =
    "${date.shortAfter(day)} ${time.text(style)}"
