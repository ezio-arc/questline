package io.github.ezio4518.questline.core.words

import io.github.ezio4518.questline.core.model.RepeatRule
import kotlin.math.abs
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

private const val SHORT_NAME = 3
private const val HALF_A_YEAR = 183

/** `Thursday 24 Dec`. */
fun LocalDate.longText(): String = "${dayOfWeek.text()} $day ${shortMonth()}"

/** `Today`, `Tomorrow` or `Fri 25 Dec`, with the year when it could be another one. */
fun LocalDate.textSeenFrom(today: LocalDate): String = when (this) {
    today -> "Today"
    today.plus(1, DateTimeUnit.DAY) -> "Tomorrow"
    else -> "${dayOfWeek.text().take(SHORT_NAME)} ${shortText(today)}"
}

/** `Tomorrow` or `Friday`, for a heading with [shortText] beside it. */
fun LocalDate.dayNameSeenFrom(today: LocalDate): String =
    if (this == today.plus(1, DateTimeUnit.DAY)) "Tomorrow" else dayOfWeek.text()

/** `25 Dec`, or `25 Dec 2028` when it could be another year. */
fun LocalDate.shortText(today: LocalDate): String {
    val isFarAway = year != today.year && abs(today.daysUntil(this)) > HALF_A_YEAR
    return if (isFarAway) "$day ${shortMonth()} $year" else "$day ${shortMonth()}"
}

/** `today`, `tomorrow` or `Fri 25 Dec`. */
internal fun LocalDate.inSentence(today: LocalDate): String =
    textSeenFrom(today).let { if (' ' in it) it else it.lowercase() }

/** `Mon`, or `21 Dec` when that is a week ago or more. */
internal fun LocalDate.shortSeenFrom(today: LocalDate): String =
    if (daysUntil(today) < DayOfWeek.entries.size) {
        dayOfWeek.text().take(SHORT_NAME)
    } else {
        shortText(today)
    }

/** `Sat`, or `2 Jan` when that is a week after [date] or more. */
internal fun LocalDate.shortAfter(date: LocalDate): String =
    if (date.daysUntil(this) < DayOfWeek.entries.size) {
        dayOfWeek.text().take(SHORT_NAME)
    } else {
        shortText(date)
    }

private fun LocalDate.shortMonth(): String = month.name.take(SHORT_NAME).capitalized()

private fun DayOfWeek.text(): String = name.capitalized()

private fun String.capitalized(): String = lowercase().replaceFirstChar { it.uppercase() }

/** `Every day`, `Weekdays` or `Every Monday`. */
fun RepeatRule.text(): String = when {
    days.size == DayOfWeek.entries.size -> "Every day"
    days == RepeatRule.WEEKDAYS -> "Weekdays"
    else -> days.sorted().joinToString(prefix = "Every ") { it.text() }
}
