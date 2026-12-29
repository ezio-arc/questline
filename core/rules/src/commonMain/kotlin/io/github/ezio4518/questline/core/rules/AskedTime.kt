package io.github.ezio4518.questline.core.rules

internal fun List<PlacedWord>.timesAsked(): List<Asked> = asked(::timeAt)

private fun List<PlacedWord>.timeAt(at: Int): Phrase? {
    val word = this[at].text
    val next = getOrNull(at + 1)?.text
    val isInHinglish = next == "baje"
    return when {
        next in HALVES && timeOf(word + next) != null -> Phrase(word + next, 2, LEADS_TO_TIME)
        isInHinglish || ':' in word && word.last().isDigit() -> {
            val count = if (isInHinglish) 2 else 1
            clockOf(word, partOfDay(at, at + count), isInHinglish)
                ?.let { Phrase(it, count + partOfDayAfter(at + count), LEADS_TO_TIME) }
        }

        timeOf(word) != null -> Phrase(word, 1, LEADS_TO_TIME)
        else -> null
    }
}

private fun List<PlacedWord>.partOfDay(from: Int, until: Int): String? {
    val before = take(from).map { it.text }.dropLastWhile { it == "ko" }.lastOrNull()
    return listOf(before, getOrNull(until)?.text).firstOrNull { it in PARTS_OF_DAY }
}

private fun List<PlacedWord>.partOfDayAfter(at: Int) =
    if (getOrNull(at)?.text in PARTS_OF_DAY) 1 else 0

private fun clockOf(word: String, partOfDay: String?, isInHinglish: Boolean): String? {
    val hour = word.substringBefore(':').toIntOrNull() ?: return null
    val half = when {
        hour !in 1..NOON -> ""
        partOfDay != null -> hour.halfIn(partOfDay)
        isInHinglish -> hour.halfWhenAwake()
        else -> ""
    }
    return (word + half).takeIf { timeOf(it) != null }
}

private fun Int.halfIn(partOfDay: String): String = when (partOfDay) {
    in MORNING -> if (this == NOON) "pm" else "am"
    in EVENING -> "pm"
    in NIGHT -> if (this == NOON || this <= LAST_HOUR_OF_NIGHT) "am" else "pm"
    else -> halfWhenAwake()
}

/** `5 baje` doesn't say which half of the day it means, so it is the one when people are awake. */
private fun Int.halfWhenAwake() = if (this in LAST_AFTERNOON_HOUR + 1..<NOON) "am" else "pm"

private const val NOON = 12
private const val LAST_AFTERNOON_HOUR = 7
private const val LAST_HOUR_OF_NIGHT = 4

private val MORNING = setOf("subah", "subha")
private val EVENING = setOf("shaam", "sham")
private val NIGHT = setOf("raat")
private val PARTS_OF_DAY = MORNING + EVENING + NIGHT + "dopahar"
private val LEADS_TO_TIME = DUE + setOf("at", "for", "around", "ko") + PARTS_OF_DAY
