package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.RepeatRule
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/** Enough for seven days with a word between each. */
private const val LONGEST_PART = 14

/** The words from [index] on that belong together. A mark, as in `every ! day`, parts them. */
internal fun List<LineWord>.from(index: Int, text: String): List<LineWord> {
    val near = subList(index, minOf(index + LONGEST_PART, size))
    val joined = near.zipWithNext().takeWhile { (before, word) ->
        text.substring(before.range.last + 1, word.range.first).isBlank()
    }
    return near.take(joined.size + 1)
}

/** What these words start with. More words come first, so `every fri` isn't a date. */
internal fun List<LineWord>.match(today: LocalDate): LineMatch? = repeat()
    ?: dayAfterTomorrow(today)
    ?: twoWords()
    ?: afterPreposition(today)
    ?: matchOf(first().plain, first().range, today)

private fun List<LineWord>.matching(count: Int, kind: QuickAdd.Kind, value: Any): LineMatch =
    LineMatch(first().range.first..this[count - 1].range.last, kind, value, count)

private fun List<LineWord>.repeat(): LineMatch? {
    val second = getOrNull(1)?.takeIf { first().text == "every" } ?: return null
    return when (second.plain) {
        "day" -> matching(count = 2, QuickAdd.Kind.REPEAT, EVERY_DAY)
        "weekday" -> matching(count = 2, QuickAdd.Kind.REPEAT, WEEKDAYS)
        else -> daysAfter(second)
    }
}

/** `every mon`, `every mon, wed` and `every mon and thu`. */
private fun List<LineWord>.daysAfter(second: LineWord): LineMatch? {
    val days = second.days()?.toMutableSet() ?: return null
    var count = 2
    while (true) {
        val isJoined = getOrNull(count)?.text in JOINERS
        val next = if (isJoined) count + 1 else count
        days += getOrNull(next)?.days() ?: break
        count = next + 1
    }
    return matching(count, QuickAdd.Kind.REPEAT, RepeatRule(days))
}

private val JOINERS = setOf("and", "&")

/** Also `mon,wed`, which is one word. */
private fun LineWord.days(): List<DayOfWeek>? = plain.split(',').map {
    DAY_NAMES[it] ?: return null
}

private fun List<LineWord>.dayAfterTomorrow(today: LocalDate): LineMatch? {
    val words = take(DAY_AFTER_TOMORROW.split(' ').size)
    val phrase = words.joinToString(" ") { it.plain }.takeIf { it.startsWith("day after ") }
    return phrase?.let { dateOf(it, today) }?.let { matching(words.size, QuickAdd.Kind.DATE, it) }
}

/** `9 am` and `1h 30m`. */
private fun List<LineWord>.twoWords(): LineMatch? {
    val two = getOrNull(1)?.plain ?: return null
    val one = first().plain
    return if (two in HALVES) {
        timeOf(one + two)?.let { matching(count = 2, QuickAdd.Kind.TIME, it) }
    } else {
        estimateOf(one + two).takeIf { one.endsWith(HOURS) }
            ?.let { matching(count = 2, QuickAdd.Kind.ESTIMATE, it) }
    }
}

/** `at 7pm` and `on fri`. Alone, the first word would stay in the title and make no sense. */
private fun List<LineWord>.afterPreposition(today: LocalDate): LineMatch? {
    val kind = PREPOSITIONS[first().text] ?: return null
    val rest = drop(1)
    val match = rest.twoWords()
        ?: rest.firstOrNull()?.let { matchOf(it.plain, it.range, today) }
    return match?.takeIf { it.kind == kind }
        ?.let { matching(it.wordCount + 1, kind, it.value) }
}

private val PREPOSITIONS = mapOf("at" to QuickAdd.Kind.TIME, "on" to QuickAdd.Kind.DATE)

private fun matchOf(word: String, range: IntRange, today: LocalDate): LineMatch? =
    WEEKDAYS.takeIf { word == "weekdays" }?.let { LineMatch(range, QuickAdd.Kind.REPEAT, it) }
        ?: dateOf(word, today)?.let { LineMatch(range, QuickAdd.Kind.DATE, it) }
        ?: timeOf(word)?.let { LineMatch(range, QuickAdd.Kind.TIME, it) }
        ?: estimateOf(word)?.let { LineMatch(range, QuickAdd.Kind.ESTIMATE, it) }
        ?: AREA_WORDS[word]?.let { LineMatch(range, QuickAdd.Kind.AREA, it) }

private val EVERY_DAY = RepeatRule(DayOfWeek.entries.toSet())
private val WEEKDAYS = RepeatRule(RepeatRule.WEEKDAYS)
