package io.github.ezio4518.questline.core.words

import kotlin.time.Duration
import kotlinx.datetime.LocalTime

private const val NOON = 12
private const val MINUTES_PER_HOUR = 60

/** How the device writes the times of a day. */
enum class ClockStyle { HOURS_12, HOURS_24 }

/** `7:00 pm` or `19:00`. */
fun LocalTime.text(style: ClockStyle): String = when (style) {
    ClockStyle.HOURS_12 -> "${clock()} ${half()}"
    ClockStyle.HOURS_24 -> "${hour.twoDigits()}:${minute.twoDigits()}"
}

/**
 * `2:00 – 2:45 pm`, and `11:30 am – 12:15 pm` when the halves of the day differ. An [end] before
 * [start] is on the next day, so it names both halves too. With 24 hours it is `14:00 – 14:45`.
 */
fun timeRangeText(start: LocalTime, end: LocalTime, style: ClockStyle): String {
    val saysHalfOnce =
        style == ClockStyle.HOURS_12 && start.half() == end.half() && start <= end
    val from = if (saysHalfOnce) start.clock() else start.text(style)
    return "$from – ${end.text(style)}"
}

private fun LocalTime.clock(): String {
    val shown = if (hour % NOON == 0) NOON else hour % NOON
    return "$shown:${minute.twoDigits()}"
}

private fun LocalTime.half(): String = if (hour < NOON) "am" else "pm"

private fun Int.twoDigits() = toString().padStart(2, '0')

/** `45m`, `1h` or `3h 25m`. */
fun minutesText(minutes: Int): String {
    val hours = minutes / MINUTES_PER_HOUR
    val rest = minutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> "${rest}m"
        rest == 0 -> "${hours}h"
        else -> "${hours}h ${rest}m"
    }
}

/** `30 minutes` or `1 hour`, for a sentence. */
internal fun Duration.text(): String {
    val minutes = inWholeMinutes.toInt()
    val isWhole = minutes % MINUTES_PER_HOUR == 0
    val count = if (isWhole) minutes / MINUTES_PER_HOUR else minutes
    val unit = if (isWhole) "hour" else "minute"
    return if (count == 1) "1 $unit" else "$count ${unit}s"
}

/** The free time of the whole day. */
fun freeTimeText(free: Duration): String = "${minutesText(free.inWholeMinutes.toInt())} free today"

/** The sum of all estimates. */
fun plannedTimeText(minutes: Int): String = "${minutesText(minutes)} planned"

/** The chip of the next event. Only the last hour before it counts down. */
fun countdownText(untilStart: Duration): String? {
    val minutes = untilStart.inWholeMinutes
    return when {
        minutes < 1 -> "Now"
        minutes < MINUTES_PER_HOUR -> "in $minutes min"
        else -> null
    }
}

internal fun daysText(days: Int): String = if (days == 1) "1 day" else "$days days"
