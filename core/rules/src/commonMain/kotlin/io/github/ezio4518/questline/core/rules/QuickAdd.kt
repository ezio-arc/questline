package io.github.ezio4518.questline.core.rules

import io.github.ezio4518.questline.core.model.Area
import io.github.ezio4518.questline.core.model.RepeatRule
import io.github.ezio4518.questline.core.model.Tier
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/**
 * What the user typed, understood.
 *
 * @property title the text without the parts that were understood. It can be empty.
 * @property tokens the parts that were understood, for the live highlight.
 * @property notes have a field of their own. No word of them is understood.
 */
data class QuickAdd(
    val title: String,
    val tier: Tier,
    val plannedDate: LocalDate,
    val reminderTime: LocalTime?,
    val estimateMin: Int?,
    val repeatRule: RepeatRule?,
    val area: Area?,
    val tokens: List<Token>,
    val notes: String? = null
) {
    data class Token(val range: IntRange, val kind: Kind)

    enum class Kind { DATE, TIME, TIER, REPEAT, ESTIMATE, AREA }

    companion object {
        /** The tier that [marks] ask for, such as `!` or `??`. */
        fun tierOf(marks: String): Tier = if ('!' in marks) Tier.MAIN else Tier.BONUS
    }
}

/**
 * Reads a quick-add line, such as `pay rent tmrw 9am !`.
 *
 * The first word of each kind counts. A second one, a wrong time such as `25:00` and every word it
 * doesn't know stay in the title. Only marks never do: each `!` and `?` at an end of a word is
 * taken out, and `!` wins.
 *
 * @param ignored the highlights that the user tapped away. They stay in the title too.
 */
fun parseQuickAdd(text: String, today: LocalDate, ignored: Set<IntRange> = emptySet()): QuickAdd {
    val found = mutableListOf<LineMatch>()
    val words = Regex("\\S+").findAll(text).toList().flatMap { word ->
        val (marks, rest) = splitMarks(word.range, text)
        found += marks.filter { it.range !in ignored }
        listOfNotNull(rest)
    }

    var index = 0
    while (index < words.size) {
        val match = words.from(index, text).match(today)
        // Words that don't count are skipped as a whole, or `every mon` would still give a `mon`.
        found += listOfNotNull(match)
            .filter { it.range !in ignored && found.none { old -> old.kind == it.kind } }
        index += match?.wordCount ?: 1
    }

    val repeatRule = found.firstValue<RepeatRule>()
    return QuickAdd(
        title = text.without(found.map { it.range }),
        tier = found.mapNotNull { it.value as? Tier }.minOrNull() ?: Tier.SIDE,
        plannedDate = found.firstValue<LocalDate>() ?: repeatRule?.onOrAfter(today) ?: today,
        reminderTime = found.firstValue<LocalTime>(),
        estimateMin = found.firstValue<Int>(),
        repeatRule = repeatRule,
        area = found.firstValue<Area>(),
        tokens = found.map { QuickAdd.Token(it.range, it.kind) }.sortedBy { it.range.first }
    )
}

internal data class LineWord(val range: IntRange, val text: String) {
    /** Without the end of a sentence or a list. */
    val plain = text.trimEnd(',', '.')
}

internal data class LineMatch(
    val range: IntRange,
    val kind: QuickAdd.Kind,
    val value: Any,
    val wordCount: Int = 1
)

private inline fun <reified T> List<LineMatch>.firstValue(): T? =
    firstNotNullOfOrNull { it.value as? T }

/** Takes `!` and `?` off both ends of a word. Inside a word, as in a link, they mean nothing. */
private fun splitMarks(range: IntRange, text: String): Pair<List<LineMatch>, LineWord?> {
    val isMark = { index: Int -> text[index] == '!' || text[index] == '?' }
    val first = range.firstOrNull { !isMark(it) }
        ?: return listOf(tierMatch(range, text)) to null
    val last = range.last { !isMark(it) }

    val ends = listOf(range.first until first, last + 1..range.last).filterNot { it.isEmpty() }
    val word = LineWord(first..last, text.substring(first..last).lowercase())
    return ends.map { tierMatch(it, text) } to word
}

private fun tierMatch(range: IntRange, text: String): LineMatch =
    LineMatch(range, QuickAdd.Kind.TIER, QuickAdd.tierOf(text.substring(range)))

private fun String.without(ranges: List<IntRange>): String =
    filterIndexed { index, _ -> ranges.none { index in it } }
        .split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
