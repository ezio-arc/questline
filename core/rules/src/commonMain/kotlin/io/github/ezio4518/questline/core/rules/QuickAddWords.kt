package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.model.Task
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus

/** What the quick add takes for an area, such as `#work`. */
val AREA_WORDS: Map<String, Area> =
    Area.entries.associateBy { "#${it.name.lowercase()}" }

internal val HALVES = setOf("am", "pm")

internal val DAY_NAMES: Map<String, DayOfWeek> = DayOfWeek.entries.flatMap { day ->
    val name = day.name.lowercase()
    val short = when (day) {
        DayOfWeek.TUESDAY -> listOf("tue", "tues")
        DayOfWeek.THURSDAY -> listOf("thu", "thur", "thurs")
        else -> listOf(name.take("mon".length))
    }
    (short + name).map { it to day }
}.toMap()

internal const val DAY_AFTER_TOMORROW = "day after tomorrow"

/** A weekday means the next one, so `fri` on a Friday is a week away. Today has its own word. */
internal fun dateOf(word: String, today: LocalDate): LocalDate? = when (word) {
    "today", "tod" -> today
    "tomorrow", "tmrw" -> today.plus(1, DateTimeUnit.DAY)
    DAY_AFTER_TOMORROW, "day after tmrw" -> today.plus(2, DateTimeUnit.DAY)
    else -> DAY_NAMES[word]?.let { RepeatRule(setOf(it)).after(today) }
}

private val TIME = Regex("""(\d{1,2})(?::(\d{2}))?(am|pm)?""")
private const val NOON = 12
private const val LAST_HOUR = 23
private const val LAST_MINUTE = 59

/** `7am`, `7:30pm` and `19:30`. A bare `7` is only a number. */
internal fun timeOf(word: String): LocalTime? {
    val (hourText, minuteText, half) = TIME.matchEntire(word)?.destructured ?: return null
    val typed = hourText.toInt()
    val minute = if (minuteText.isEmpty()) 0 else minuteText.toInt()
    val hour = when {
        half.isEmpty() -> typed.takeIf { minuteText.isNotEmpty() && it <= LAST_HOUR }
        typed !in 1..NOON -> null
        half == "am" -> typed % NOON
        else -> typed % NOON + NOON
    }
    return hour?.takeIf { minute <= LAST_MINUTE }?.let { LocalTime(it, minute) }
}

internal const val HOURS = "h"
private val ESTIMATE = Regex("""(?:(\d{1,2})$HOURS)?(?:(\d{1,2})m|(\d{1,3})min)?""")
private const val MINUTES_PER_HOUR = 60

/**
 * `30m`, `1h` and `1h30m`. From 100 on it takes `min`, because `swim 100m` is a distance. Outside 5
 * minutes to 8 hours it is not an estimate.
 */
internal fun estimateOf(word: String): Int? {
    val (hours, short, long) = ESTIMATE.matchEntire(word)?.destructured ?: return null
    val minutes = (hours.toIntOrNull() ?: 0) * MINUTES_PER_HOUR +
        ((short + long).toIntOrNull() ?: 0)
    return minutes.takeIf { it in Task.MIN_ESTIMATE_MIN..Task.MAX_ESTIMATE_MIN }
}
